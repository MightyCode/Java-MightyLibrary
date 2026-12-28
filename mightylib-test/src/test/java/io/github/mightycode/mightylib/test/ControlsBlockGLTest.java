package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.CheckBox;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.ActionInputs;
import io.github.mightycode.mightylib.inputs.ControlType;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.EConflictRule;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/** The inputs of the actions in the ready-made screen of the options: by each device alone, from one end to the other. */
@MightySceneTest(config = ControlsBlockGLTest.Config.class)
class ControlsBlockGLTest {
    private static final InputAction JUMP = InputAction.of("keys:jump"), RUN = InputAction.of("keys:run");
    private static final InputAction WALK = InputAction.of("keys:walk"), SAVE = InputAction.of("keys:save");
    private static final InputAction MAP = InputAction.of("keys:map"), ZOOM = InputAction.of("keys:zoom");
    private static final InputAction HIT = InputAction.of("keys:hit"), DODGE = InputAction.of("keys:dodge");
    private static final InputAction CROUCH = InputAction.of("keys:crouch"), LEAN = InputAction.of("keys:lean");
    private static final InputScheme LEFT = InputScheme.of("keys:left"), RIGHT = InputScheme.of("keys:right");
    private static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);
    private static final InputGroup GAMEPADS = InputGroup.GAMEPADS;
    private static final Option<Boolean> RUMBLE = Option.toggle("keys:rumble", true).label("Rumble").page("Controls");
    private static final InputAction GLIDE = InputAction.of("keys:glide");
    private static final Option<Boolean> GLIDER = Option.toggle("keys:glider", true).label("Glider").page("Gliding")
            .toConfirm();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "keys"; }

                        @Override
                        public void register(EngineRegistry registry) {
                            registry.inputs().scheme(LEFT, 0, "Left side").scheme(RIGHT, 1, "Right side")
                                    .action(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH)))
                                    .action(RUN, any(key(GLFW_KEY_R), button(Gamepad.BUTTON_NORTH)))
                                    .action(WALK, any(key(GLFW_KEY_F1), key(GLFW_KEY_F2)))
                                    .action(SAVE, all(key(GLFW_KEY_LEFT_CONTROL), key(GLFW_KEY_F3)))
                                    .action(MAP, key(GLFW_KEY_F4)).action(ZOOM, key(GLFW_KEY_F7))
                                    .action(HIT, any(on(LEFT, key(GLFW_KEY_KP_1)), on(RIGHT, key(GLFW_KEY_KP_2))))
                                    .action(DODGE, any(on(LEFT, key(GLFW_KEY_KP_4)), on(RIGHT, key(GLFW_KEY_KP_5))))
                                    .action(CROUCH, key(GLFW_KEY_F10)).action(LEAN, on(LEFT, key(GLFW_KEY_KP_7)))
                                    .remappable(CROUCH, "Crouch", "Mixed").remappable(LEAN, "Lean", "Mixed")
                                    .remappable(JUMP, "Jump").remappable(RUN, "Run").remappable(WALK, "Walk")
                                    .remappable(SAVE, "Save").remappable(MAP, "Map", "Others")
                                    .remappable(ZOOM, "Zoom", "Others")
                                    .remappable(HIT, "Hit", "Duel").remappable(DODGE, "Dodge", "Duel")
                                    .heading("Moves", WALK, SAVE)
                                    .impose(WALK, key(GLFW_KEY_F1))
                                    .onConflict(EConflictRule.REFUSE, ZOOM)
                                    .forbid(key(GLFW_KEY_F12));
                            registry.inputs().action(GLIDE, key(GLFW_KEY_F11)).remappable(GLIDE, "Glide", "Gliding");
                            registry.options().register(RUMBLE).register(GLIDER)
                                    .replace(ControlType.option(GLIDE).label("Glide").page("Gliding")
                                            .description("Slower than a fall")
                                            .enabledWhen(values -> values.get(GLIDER)));
                        }
                    });
        }
    }

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    private SceneRunner runner;
    private EngineOptions options;
    private Controls controls;
    private OptionsScreen screen;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        options = runner.engine().engine().options();
        controls = runner.engine().engine().controls();
        runner.start(Stage::new).untilLoaded();
        runner.mouse(2, 2).frames(2);
        // The last device used
        press(GLFW_KEY_F9);
    }

    @AfterEach
    void tearDown() { options.resetAll(); }

    private void open(String page) {
        screen = runner.scene().screens().open(new OptionsScreen().setFirstPage(page));
        runner.frames(2);
        assertEquals(page, screen.page());
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).frames(2);
    }

    private GUI selected() { return screen.group().selected(); }

    // The one of an input, by its name for this keyboard
    private Button cell(String text) {
        for (GUI element : screen.group().elements()) {
            if (element instanceof Button && ((Button) element).label().equals(text))
                return (Button) element;
        }
        return fail("No cell " + text + " in " + texts());
    }

    private String name(int key) { return runner.inputs().names().key(key); }

    private void select(String text) {
        assertTrue(screen.group().select(cell(text)), text);
        runner.frames(1);
    }

    private ValueSelector<?> selector() {
        for (GUI element : screen.group().elements()) {
            if (element instanceof ValueSelector)
                return (ValueSelector<?>) element;
        }
        return null;
    }

    private List<String> texts() {
        runner.frames(2);
        List<String> texts = new ArrayList<>();
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last())
            texts.add(entry.text().replace('\n', ' '));
        return texts;
    }

    private void assertRead(String part) {
        List<String> texts = texts();
        assertTrue(texts.stream().anyMatch(text -> text.contains(part)), part + " not in " + texts);
    }

    private void assertNotRead(String part) {
        List<String> texts = texts();
        assertTrue(texts.stream().noneMatch(text -> text.contains(part)), part + " in " + texts);
    }

    private void assertInputs(InputAction action, InputGroup group, String... expected) {
        assertEquals(List.of(expected),
                controls.entries(action, group).stream().map(Bindings::format).collect(Collectors.toList()));
    }

    private boolean isWaiting() { return runner.inputs().focus().isHeld(); }

    // ---- The keyboard ----

    @Test
    void theKeyboardAlone() {
        open("Controls");
        assertEquals("Keyboard and mouse", selector().getSelectedName());
        // After the options of the page that are not actions
        for (int i = 0; i < 5 && selected() != selector(); ++i)
            press(GLFW_KEY_DOWN);
        assertSame(selector(), selected());
        press(GLFW_KEY_DOWN, GLFW_KEY_LEFT);
        assertSame(cell(name(GLFW_KEY_SPACE)), selected());
        assertRead("change");

        press(GLFW_KEY_ENTER);
        assertTrue(isWaiting());
        assertRead("Press a key or a mouse button (5)");
        assertTrue(texts().contains("..."));
        press(GLFW_KEY_K);
        assertFalse(isWaiting());
        assertInputs(JUMP, KEYBOARD, "key:K");
        assertSame(cell(name(GLFW_KEY_K)), selected());
        assertRead("Jump now has " + name(GLFW_KEY_K));

        // The message is of this cell: gone with the selection
        press(GLFW_KEY_DOWN, GLFW_KEY_UP);
        assertNotRead("Jump now has");
        assertInputs(JUMP, InputGroup.GAMEPADS, "button:SOUTH");
        press(GLFW_KEY_ESCAPE);
        assertTrue(runner.scene().screens().isEmpty());
    }

    // The key that validates and the one that empties are inputs like the others, once: held, they do nothing more
    @Test
    void theKeysOfTheMenuAreTakenToo() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER);
        runner.key(GLFW_KEY_ENTER, 5).frames(8);
        assertInputs(JUMP, KEYBOARD, "key:ENTER");
        assertFalse(isWaiting());
        press(GLFW_KEY_ENTER);
        runner.key(GLFW_KEY_DELETE, 5).frames(8);
        assertInputs(JUMP, KEYBOARD, "key:DELETE");
    }

    @Test
    void escapeEndsTheWaitAndNotTheScreen() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER, GLFW_KEY_ESCAPE);
        assertFalse(isWaiting());
        assertFalse(runner.scene().screens().isEmpty());
        assertInputs(JUMP, KEYBOARD, "key:SPACE");
        assertNotRead("Press a key");
        assertFalse(texts().contains("..."));
    }

    @Test
    void anInputIsAddedThenCleared() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_RIGHT, GLFW_KEY_ENTER, GLFW_KEY_F5);
        assertInputs(JUMP, KEYBOARD, "key:SPACE", "key:F5");
        assertSame(cell("F5"), selected());
        assertTrue(texts().contains("F5"));

        // The second one takes the place of the first
        press(GLFW_KEY_LEFT, GLFW_KEY_DELETE);
        assertInputs(JUMP, KEYBOARD, "key:F5");
        assertRead("Jump no longer has " + name(GLFW_KEY_SPACE));
        press(GLFW_KEY_BACKSPACE);
        assertInputs(JUMP, KEYBOARD, "key:F5");
        assertRead("F5 is the only input of Jump");
        press(GLFW_KEY_RIGHT, GLFW_KEY_DELETE);
        assertInputs(JUMP, KEYBOARD, "key:F5");
    }

    @Test
    void anotherActionGivesItsInputAndTheMessageSaysIt() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER, GLFW_KEY_R);
        assertInputs(JUMP, KEYBOARD, "key:R");
        assertInputs(RUN, KEYBOARD, "key:SPACE");
        assertRead(name(GLFW_KEY_R) + " was Run, which now has " + name(GLFW_KEY_SPACE));
    }

    @Test
    void aRefusalIsSaid() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER, GLFW_KEY_F12);
        assertInputs(JUMP, KEYBOARD, "key:SPACE");
        assertRead("F12 can't be chosen for Jump");
        press(GLFW_KEY_ENTER, GLFW_KEY_F7);
        assertInputs(JUMP, KEYBOARD, "key:SPACE");
        assertRead("F7 is already Zoom");
    }

    // An input more than the slots of the page: a column more, and the selection stays
    @Test
    void everyInputHasACell() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        controls.choose(JUMP, KEYBOARD, 1, Bindings.key(GLFW_KEY_F5));
        controls.choose(JUMP, KEYBOARD, 2, Bindings.key(GLFW_KEY_F6));
        runner.frames(3);
        assertSame(cell(name(GLFW_KEY_SPACE)), selected());
        press(GLFW_KEY_RIGHT, GLFW_KEY_RIGHT);
        assertSame(cell("F6"), selected());
        press(GLFW_KEY_DELETE);
        runner.frames(2);
        assertInputs(JUMP, KEYBOARD, "key:SPACE", "key:F5");
        assertSame(cell("F5"), selected(), "the nearest column");
        assertRead("Jump no longer has F6");
    }

    // A column more, by a command, while a cell waits: the wait goes on in the new rows
    @Test
    void otherRowsDoNotEndTheWait() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER);
        controls.choose(RUN, KEYBOARD, 1, Bindings.key(GLFW_KEY_F5));
        controls.choose(RUN, KEYBOARD, 2, Bindings.key(GLFW_KEY_F6));
        runner.frames(3);
        assertTrue(isWaiting());
        assertSame(cell("..."), selected());
        press(GLFW_KEY_K);
        assertInputs(JUMP, KEYBOARD, "key:K");
        assertSame(cell(name(GLFW_KEY_K)), selected());
    }

    // As the other options of the screen: by the values being chosen, before they are applied
    @Test
    void anActionFollowsTheOptionThatEnablesIt() {
        open("Gliding");
        assertTrue(cell("F11").isEnabled());
        assertRead("Slower than a fall");
        screen.group().select(screen.group().elements().stream().filter(CheckBox.class::isInstance).findFirst()
                .orElseThrow());
        press(GLFW_KEY_ENTER);
        assertTrue(options.get(GLIDER), "not applied yet");
        assertFalse(cell("F11").isEnabled());
    }

    @Test
    void anImposedInputIsShownAndNeverSelected() {
        open("Controls");
        assertRead("Moves");
        assertFalse(cell("F1").isEnabled());
        select("F2");
        press(GLFW_KEY_LEFT);
        assertSame(cell("F2"), selected());
        press(GLFW_KEY_ENTER, GLFW_KEY_F5);
        assertInputs(WALK, KEYBOARD, "key:F5");
        assertTrue(texts().contains("F1"));
        // Its name leads to the input to change
        Vector4f bounds = new Vector4f();
        cell("F5").bounds(bounds);
        select(name(GLFW_KEY_SPACE));
        runner.mouse(100, (bounds.y + bounds.w) / 2).frames(2);
        assertSame(cell("F5"), selected());
    }

    @Test
    void severalKeysHeldTogetherAreReplacedByOne() {
        open("Controls");
        select(name(GLFW_KEY_LEFT_CONTROL) + " + F3");
        press(GLFW_KEY_ENTER, GLFW_KEY_F5);
        assertInputs(SAVE, KEYBOARD, "key:F5");
    }

    // ---- The groups ----

    @Test
    void aSingleGroupIsNotToBeChosen() {
        open("Others");
        assertNull(selector(), "no gamepad for these actions");
        assertSame(cell("F4"), selected());
        assertFalse(texts().contains("Device"));
    }

    @Test
    void eachSchemeHasItsInputs() {
        open("Duel");
        assertEquals(List.of("Left side", "Right side"), selector().getValues().stream()
                .map(group -> ((InputGroup) group).label()).collect(Collectors.toList()));
        assertEquals("Left side", selector().getSelectedName());
        press(GLFW_KEY_RIGHT);
        assertEquals("Right side", selector().getSelectedName());
        assertSame(selector(), selected());
        select(name(GLFW_KEY_KP_2));
        press(GLFW_KEY_ENTER, GLFW_KEY_F5);
        assertInputs(HIT, InputGroup.of(RIGHT), "key:F5");
        assertInputs(HIT, InputGroup.of(LEFT), "key:KP_1");
        // From one player to the other
        press(GLFW_KEY_ENTER, GLFW_KEY_KP_4);
        assertInputs(HIT, InputGroup.of(RIGHT), "key:KP_4");
        assertInputs(DODGE, InputGroup.of(LEFT), "key:F5");
    }

    // ---- The gamepads ----

    private void buttons(Gamepad gamepad, int... pressed) {
        for (int button : pressed) {
            gamepad.simulateButton(button, 1);
            runner.frames(2);
        }
    }

    @Test
    void aGamepadAlone() {
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            buttons(gamepad, Gamepad.BUTTON_DPAD_UP);
            open("Controls");
            assertEquals("Gamepads", selector().getSelectedName(), "the device used last");
            for (int i = 0; i < 5 && selected() != selector(); ++i)
                buttons(gamepad, Gamepad.BUTTON_DPAD_DOWN);
            buttons(gamepad, Gamepad.BUTTON_DPAD_DOWN, Gamepad.BUTTON_DPAD_LEFT, Gamepad.BUTTON_SOUTH);
            assertTrue(isWaiting());
            assertRead("Press a button (5)");
            // The button that empties a cell, held
            gamepad.simulateButton(Gamepad.BUTTON_WEST, 5);
            runner.frames(8);
            assertInputs(JUMP, GAMEPADS, "button:WEST");
            assertFalse(isWaiting());

            buttons(gamepad, Gamepad.BUTTON_SOUTH, Gamepad.BUTTON_START);
            assertFalse(isWaiting());
            assertFalse(runner.scene().screens().isEmpty());
            buttons(gamepad, Gamepad.BUTTON_DPAD_RIGHT, Gamepad.BUTTON_SOUTH, Gamepad.BUTTON_LEFT_STICK);
            assertInputs(JUMP, GAMEPADS, "button:WEST", "button:LEFT_STICK");
            buttons(gamepad, Gamepad.BUTTON_WEST);
            assertInputs(JUMP, GAMEPADS, "button:WEST");
            buttons(gamepad, Gamepad.BUTTON_EAST);
            assertTrue(runner.scene().screens().isEmpty());
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    // The first button of the gamepad changes the names and the group at the same tick: Crouch is not in the new one
    @Test
    void theFirstButtonOfAnotherDeviceMayChangeTheGroup() {
        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            open("Mixed");
            assertTrue(texts().contains("Crouch"));
            screen.group().select(selector());
            buttons(gamepad, Gamepad.BUTTON_DPAD_RIGHT);
            assertEquals("Left side", selector().getSelectedName());
            assertFalse(texts().contains("Crouch"));
            assertTrue(texts().contains("Lean"));
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    @Test
    void withoutGamepadNothingIsWaitedFor() {
        open("Controls");
        screen.group().select(selector());
        press(GLFW_KEY_RIGHT);
        assertEquals("Gamepads", selector().getSelectedName());
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertFalse(isWaiting());
        assertRead("No gamepad connected");

        GamepadManager gamepads = runner.engine().engine().contexts().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        runner.frames(2);
        press(GLFW_KEY_ENTER);
        assertTrue(isWaiting());
        gamepads.disconnectVirtual(gamepad);
        runner.frames(2);
        assertFalse(isWaiting());
        assertRead("No gamepad connected");
    }

    // ---- The mouse ----

    private void click(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).frames(2);
    }

    @Test
    void theMouseAlone() {
        open("Controls");
        click(cell(name(GLFW_KEY_SPACE)));
        assertTrue(isWaiting());
        click(selected());
        assertFalse(isWaiting());
        assertInputs(JUMP, KEYBOARD, "mouse:LEFT");
        runner.frames(3);
        assertFalse(isWaiting(), "the click taken does not validate the cell again");
        click(selected());
        assertTrue(isWaiting());
        runner.click(GLFW_MOUSE_BUTTON_RIGHT, 5, 5).frames(2);
        assertInputs(JUMP, KEYBOARD, "mouse:RIGHT");
    }

    // ---- The page ----

    @Test
    void theDefaultsOfThePageAreThoseOfItsActions() {
        options.set(RUMBLE, false);
        controls.choose(JUMP, KEYBOARD, 0, Bindings.key(GLFW_KEY_F5));
        controls.choose(JUMP, GAMEPADS, 0, button(Gamepad.BUTTON_LEFT_STICK));
        controls.choose(MAP, KEYBOARD, 0, Bindings.key(GLFW_KEY_F6));
        open("Controls");
        assertTrue(texts().contains("Rumble"));
        select("Defaults");
        press(GLFW_KEY_ENTER, GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertInputs(JUMP, KEYBOARD, "key:SPACE");
        assertInputs(JUMP, GAMEPADS, "button:SOUTH");
        assertTrue(options.get(RUMBLE));
        assertInputs(MAP, KEYBOARD, "key:F6");
        assertTrue(texts().contains(name(GLFW_KEY_SPACE)));
    }

    // An action of another page keeps the default of one of this page: said on the button, until a cell is selected
    @Test
    void aDefaultThatIsRefusedIsSaid() {
        controls.choose(JUMP, KEYBOARD, 0, Bindings.key(GLFW_KEY_F5));
        controls.choose(ZOOM, KEYBOARD, 0, Bindings.key(GLFW_KEY_SPACE));
        open("Controls");
        select("Defaults");
        assertNotRead("Zoom");
        press(GLFW_KEY_ENTER, GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertInputs(JUMP, KEYBOARD, "key:F5");
        assertRead(name(GLFW_KEY_SPACE) + " is already Zoom");
        select("F5");
        assertNotRead("Zoom");
    }

    // By a file changed by hand: no rule was followed
    @Test
    void anInputOfTwoActionsIsSaid() {
        open("Controls");
        options.set(controls.option(RUN), ActionInputs.NONE.with(KEYBOARD, List.of(Bindings.key(GLFW_KEY_SPACE))));
        runner.frames(2);
        screen.group().select(selector());
        press(GLFW_KEY_DOWN, GLFW_KEY_LEFT);
        assertRead(name(GLFW_KEY_SPACE) + ": also Run");
        press(GLFW_KEY_DOWN);
        assertRead(name(GLFW_KEY_SPACE) + ": also Jump");
    }

    @Test
    void theScreenThatClosesGivesTheInputsBack() {
        open("Controls");
        select(name(GLFW_KEY_SPACE));
        press(GLFW_KEY_ENTER);
        assertTrue(isWaiting());
        screen.close();
        runner.frames(2);
        assertFalse(isWaiting());
        assertInputs(JUMP, KEYBOARD, "key:SPACE");
    }

    @Test
    void nothingIsLeftOnceClosed() {
        open("Controls");
        press(GLFW_KEY_ESCAPE);
        runner.frames(2);
        Map<String, Integer> before = runner.leakSnapshot();
        open("Controls");
        press(GLFW_KEY_RIGHT, GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_UP, GLFW_KEY_ESCAPE);
        runner.frames(2);
        runner.assertNoLeak(before);
    }
}
