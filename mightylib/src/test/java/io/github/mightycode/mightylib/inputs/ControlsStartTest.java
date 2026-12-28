package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.TestControls.plugin;
import static io.github.mightycode.mightylib.inputs.TestControls.texts;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.parse;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The choices of the last run against the next version of the game: one of its actions may want an input the player took
@ExtendWith(BareEngineExtension.class)
class ControlsStartTest {
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction STRIKE = InputAction.of("game:strike");
    // Added by the next version
    private static final InputAction DASH = InputAction.of("game:dash");

    private static final IPlugin FIRST = plugin("game", ControlsStartTest::first);

    @TempDir
    Path folder;

    private final ManualExecutor workers = new ManualExecutor();
    private EngineOptions options;
    private Controls controls;

    private static void first(InputsSection inputs) {
        inputs.action(JUMP, any(key(GLFW_KEY_SPACE), key(GLFW_KEY_W))).remappable(JUMP, "Jump")
                .action(STRIKE, key(GLFW_KEY_X)).remappable(STRIKE, "Strike");
    }

    // The player jumps with J instead of Space
    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        start(FIRST);
        assertTrue(controls.choose(JUMP, KEYBOARD, 0, parse("key:J")).isDone());
    }

    private void start(IPlugin game) {
        Registrations registrations = TestControls.collect(game);
        options = TestControls.options(registrations, folder, workers);
        controls = InputsAccess.controls().create(registrations.inputs(), options);
    }

    private void update(Consumer<InputsSection> changes) {
        start(plugin("game", inputs -> {
            first(inputs);
            changes.accept(inputs);
        }));
    }

    private void assertKeys(InputAction action, String... entries) {
        assertEquals(List.of(entries), texts(controls.entries(action, KEYBOARD)), action.toString());
    }

    // The result is written: the next run has nothing to settle
    private void assertWritten(Consumer<InputsSection> changes) {
        List<String> before = texts(controls.entries(JUMP, KEYBOARD));
        List<String> messages = TestControls.logged(ELogLevel.INFO, () -> update(changes));
        assertEquals(before, texts(controls.entries(JUMP, KEYBOARD)));
        assertTrue(messages.stream().noneMatch(message -> message.contains("game:")), messages.toString());
    }

    @Test
    void theSameGameFindsTheChoice() {
        update(inputs -> {});
        assertKeys(JUMP, "key:J", "key:W");
        assertKeys(STRIKE, "key:X");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void aNewActionGetsTheInputThePlayerLeft() {
        Consumer<InputsSection> next = inputs -> inputs.action(DASH, key(GLFW_KEY_J)).remappable(DASH, "Dash");
        List<String> messages = TestControls.logged(ELogLevel.INFO, () -> update(next));
        assertKeys(JUMP, "key:J", "key:W");
        assertKeys(DASH, "key:SPACE");
        assertTrue(controls.conflicts().isEmpty());
        assertTrue(messages.stream().anyMatch(message -> message.contains("game:dash")), messages.toString());
        assertWritten(next);
        assertKeys(DASH, "key:SPACE");
    }

    // Space is that of another new action: nothing left to give
    @Test
    void withoutAnInputToGiveBothKeepIt() {
        List<String> warnings = TestControls.logged(ELogLevel.WARNING, () -> update(inputs -> inputs
                .action(DASH, key(GLFW_KEY_J)).remappable(DASH, "Dash")
                .action(InputAction.of("game:map"), key(GLFW_KEY_SPACE))));
        assertKeys(JUMP, "key:J", "key:W");
        assertKeys(DASH, "key:J");
        assertEquals(1, controls.conflicts().size());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("game:dash") && warnings.get(0).contains("game:jump"), warnings.get(0));
    }

    @Test
    void aSharedInputStaysThatOfBoth() {
        update(inputs -> inputs.action(DASH, key(GLFW_KEY_J)).remappable(DASH, "Dash")
                .onConflict(EConflictRule.SHARE, DASH));
        assertKeys(JUMP, "key:J", "key:W");
        assertKeys(DASH, "key:J");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void aRefusedInputGoesBackToTheDefaults() {
        Consumer<InputsSection> next = inputs -> inputs.action(DASH, key(GLFW_KEY_J)).remappable(DASH, "Dash")
                .onConflict(EConflictRule.REFUSE);
        update(next);
        assertTrue(controls.isDefault(JUMP));
        assertKeys(JUMP, "key:SPACE", "key:W");
        assertKeys(DASH, "key:J");
        assertWritten(next);
    }

    @Test
    void anActionThePlayerCannotChangeKeepsItsInput() {
        update(inputs -> inputs.action(DASH, key(GLFW_KEY_J)));
        assertTrue(controls.isDefault(JUMP));
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void theSetsAreFollowed() {
        update(inputs -> inputs.action(DASH, key(GLFW_KEY_J)).set(ActionSet.MENUS, DASH));
        assertKeys(JUMP, "key:J", "key:W");
        assertTrue(controls.conflicts().isEmpty());
    }

    @Test
    void anInputForbiddenNowGoesBackToTheDefaults() {
        Consumer<InputsSection> next = inputs -> inputs.forbid(JUMP, key(GLFW_KEY_J));
        update(next);
        assertTrue(controls.isDefault(JUMP));
        assertWritten(next);
    }

    @Test
    void anInputImposedToAnotherActionGoesBackToTheDefaults() {
        update(inputs -> inputs.action(DASH, any(key(GLFW_KEY_J), key(GLFW_KEY_L))).remappable(DASH, "Dash")
                .impose(DASH, key(GLFW_KEY_J)));
        assertTrue(controls.isDefault(JUMP));
        assertKeys(DASH, "key:L");
    }

    @Test
    void anInputImposedToTheSameActionIsNotTwice() {
        assertTrue(controls.choose(JUMP, KEYBOARD, 1, parse("key:SPACE")).isDone());
        assertKeys(JUMP, "key:J", "key:SPACE");
        update(inputs -> inputs.impose(JUMP, key(GLFW_KEY_SPACE)));
        assertKeys(JUMP, "key:J");
        assertEquals(List.of("key:SPACE"), texts(controls.imposed(JUMP, KEYBOARD)));
        assertEquals(List.of("key:J", "key:SPACE"), texts(controls.bindings(JUMP).entries(KEYBOARD)));
    }

    // ---- A file changed by hand ----

    private void write(String controlsOfTheGame) throws IOException {
        workers.runAll();
        Path file;
        try (Stream<Path> files = Files.walk(folder)) {
            file = files.filter(path -> path.getFileName().toString().equals("game.json")).findFirst().orElseThrow();
        }
        Files.writeString(file, controlsOfTheGame);
    }

    @Test
    void twoChoicesOfTheFileThatMeetAreKept() throws IOException {
        write("{\"controls/jump\": {\"mightylib:keyboard_mouse\": [\"key:U\"]},"
                + " \"controls/strike\": {\"mightylib:keyboard_mouse\": [\"key:U\"]}}");
        List<String> warnings = TestControls.logged(ELogLevel.WARNING, () -> start(FIRST));
        assertKeys(JUMP, "key:U");
        assertKeys(STRIKE, "key:U");
        assertEquals(1, controls.conflicts().size());
        assertEquals(1, warnings.size(), warnings.toString());
    }

    @Test
    void anActionWithoutInputInTheFileGetsItsDefaults() throws IOException {
        write("{\"controls/jump\": {\"mightylib:keyboard_mouse\": []}}");
        start(FIRST);
        assertTrue(controls.isDefault(JUMP));
        assertKeys(JUMP, "key:SPACE", "key:W");
    }

    // Given with EngineOptions.set, without the rules: the next run settles it
    @Test
    void anOptionSetWithoutTheRulesIsSettledAtTheNextRun() {
        options.set(controls.option(JUMP), ActionInputs.NONE.with(KEYBOARD, List.of(parse("key:X"))));
        assertEquals(1, controls.conflicts().size());
        update(inputs -> {});
        assertKeys(JUMP, "key:X");
        assertKeys(STRIKE, "key:SPACE");
        assertTrue(controls.conflicts().isEmpty());
    }
}
