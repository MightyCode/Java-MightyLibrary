package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputByPlayer;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.InputsSection;
import io.github.mightycode.mightylib.registry.Registrations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.TestControls.texts;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// A game that gives the gamepad of each player a group of its own: the same defaults, a choice by player
@ExtendWith(BareEngineExtension.class)
class GamepadsByPlayerTest {
    private static final InputAction JUMP = InputAction.of("game:jump"), STRIKE = InputAction.of("game:strike");
    private static final InputAction MAP = InputAction.of("game:map"), DASH = InputAction.of("game:dash");
    private static final InputGroup LEFT = InputGroup.gamepad(0), RIGHT = InputGroup.gamepad(1);
    private static final int SOUTH = Gamepad.BUTTON_SOUTH, WEST = Gamepad.BUTTON_WEST, NORTH = Gamepad.BUTTON_NORTH;

    @TempDir
    Path folder;

    private final ManualExecutor workers = new ManualExecutor();
    private InputRegistry registry;
    private EngineOptions options;
    private Controls controls;
    private GamepadManager gamepads;
    private InputManager inputs;
    // Of the player 0, of the player 1, of nobody
    private Gamepad first, second, free;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        start(inputs -> inputs.gamepad(1, "Right player").gamepad(0, "Left player"));
    }

    // A new run on the same files
    private void start(Consumer<InputsSection> settings) {
        Registrations registrations = TestControls.collect(TestControls.plugin("game", inputs -> {
            inputs.action(JUMP, any(key(GLFW_KEY_SPACE), button(SOUTH))).remappable(JUMP, "Jump")
                    .action(STRIKE, any(key(GLFW_KEY_X), button(WEST))).remappable(STRIKE, "Strike")
                    .action(MAP, button(Gamepad.BUTTON_BACK))
                    .action(DASH, any(button(Gamepad.BUTTON_RIGHT_SHOULDER), button(Gamepad.BUTTON_LEFT_SHOULDER)))
                    .remappable(DASH, "Dash").impose(DASH, button(Gamepad.BUTTON_LEFT_SHOULDER));
            settings.accept(inputs);
        }));
        registry = registrations.inputs();
        options = TestControls.options(registrations, folder, workers);
        controls = InputsAccess.controls().create(registry, options);

        gamepads = TestInputs.Gamepads();
        first = gamepads.connectVirtual();
        second = gamepads.connectVirtual();
        free = gamepads.connectVirtual();
        gamepads.updateInputs();
        gamepads.assignPlayer(first, 0);
        gamepads.assignPlayer(second, 1);
        gamepads.unassignPlayer(free);
        inputs = new InputManager(new KeyboardManager(), null, new InputPlayers(registry, gamepads), registry, controls);
        inputs.bindDefaults(true);
        InputsAccess.controls().setWindows(controls, inputs::rebind);
        tick();
    }

    private void tick() {
        gamepads.updateInputs();
        inputs.updateInputs();
    }

    private ControlChange choose(InputAction action, InputGroup group, int button) {
        ControlChange change = controls.choose(action, group, 0, button(button));
        InputsAccess.controls().apply(controls);
        return change;
    }

    private void assertInputs(InputAction action, InputGroup group, String... expected) {
        assertEquals(List.of(expected), texts(controls.entries(action, group)), action + " in " + group);
    }

    private static void hold(Gamepad gamepad, int button) { gamepad.simulateButton(button, Simulation.UNTIL_RELEASE); }

    // ---- The groups ----

    @Test
    void aGroupOfAPlayer() {
        assertEquals(LEFT, InputGroup.Labelled(0, "Another label"));
        assertEquals(LEFT.hashCode(), InputGroup.Labelled(0, "Another label").hashCode());
        assertNotEquals(LEFT, RIGHT);
        assertNotEquals(LEFT, GAMEPADS);
        assertNull(LEFT.scheme());
        assertEquals(1, RIGHT.player());
        assertEquals(InputPlayers.NO_PLAYER, GAMEPADS.player());
        assertEquals(InputPlayers.NO_PLAYER, KEYBOARD.player());
        assertEquals("gamepads/1", RIGHT.toString());
        assertEquals("Gamepad 2", RIGHT.label());
        assertTrue(LEFT.accepts(button(SOUTH)));
        assertFalse(LEFT.accepts(key(GLFW_KEY_A)));
        assertThrows(IllegalArgumentException.class, () -> InputGroup.gamepad(-1));
    }

    @Test
    void theActionsHaveTheGroupsDeclaredInTheOrderOfThePlayers() {
        assertEquals(List.of(KEYBOARD, LEFT, RIGHT), controls.groups(JUMP));
        assertEquals("Left player", controls.groups(JUMP).get(1).label());
        assertInputs(JUMP, LEFT, "button:SOUTH");
        assertInputs(JUMP, RIGHT, "button:SOUTH");
        assertEquals(List.of("button:BACK"), texts(controls.imposed(MAP, RIGHT)));
        assertInputs(DASH, LEFT, "button:RIGHT_SHOULDER");
        assertEquals(List.of("button:LEFT_SHOULDER"), texts(controls.imposed(DASH, LEFT)));
        assertThrows(IllegalArgumentException.class, () -> controls.entries(JUMP, GAMEPADS));
        assertEquals(List.of(), controls.conflicts());
    }

    @Test
    void withoutDeclarationTheGamepadsShareOneGroup() {
        start(inputs -> {});
        assertEquals(List.of(KEYBOARD, GAMEPADS), controls.groups(JUMP));
        assertEquals(List.of(GAMEPADS), registry.gamepadGroups());
        choose(JUMP, GAMEPADS, NORTH);
        hold(second, NORTH);
        tick();
        assertTrue(inputs.player(1).getState(JUMP));
    }

    @Test
    void aWrongDeclarationIsAnError() {
        assertThrows(IllegalArgumentException.class, () -> start(inputs -> inputs.gamepad(-1, "Nobody")));
        assertThrows(IllegalArgumentException.class, () -> start(inputs -> inputs.gamepad(0, " ")));
        start(inputs -> inputs.gamepad(0, "First").gamepad(0, "Last"));
        assertEquals("Last", registry.gamepadGroups().get(0).label());
    }

    // ---- The choices ----

    @Test
    void aChoiceIsThatOfOnePlayer() {
        assertTrue(choose(JUMP, LEFT, NORTH).isDone());
        assertInputs(JUMP, LEFT, "button:NORTH");
        assertInputs(JUMP, RIGHT, "button:SOUTH");
        assertTrue(controls.isDefault(JUMP, RIGHT));

        hold(first, NORTH);
        hold(second, NORTH);
        hold(free, NORTH);
        tick();
        assertTrue(inputs.player(0).inputPressed(JUMP));
        assertFalse(inputs.player(1).getState(JUMP));
        gamepads.simulateReleaseAll();
        tick();
        assertTrue(inputs.player(0).inputReleased(JUMP));

        hold(first, SOUTH);
        hold(second, SOUTH);
        tick();
        assertFalse(inputs.player(0).getState(JUMP));
        assertTrue(inputs.player(1).inputPressed(JUMP));
    }

    // Two gamepads never meet: the same button may do two things, and an exchange stays with its player
    @Test
    void anInputIsExchangedForItsPlayerOnly() {
        ControlChange change = choose(JUMP, LEFT, WEST);
        assertEquals(1, change.others().size());
        assertEquals(LEFT, change.others().get(0).group());
        assertInputs(STRIKE, LEFT, "button:SOUTH");
        assertInputs(JUMP, RIGHT, "button:SOUTH");
        assertInputs(STRIKE, RIGHT, "button:WEST");
        assertEquals(List.of(), controls.conflicts());
    }

    @Test
    void theInputsOfTheGameAreFixedForEachPlayer() {
        for (InputGroup group : List.of(LEFT, RIGHT)) {
            assertEquals(EControlStatus.FIXED, choose(JUMP, group, Gamepad.BUTTON_BACK).status());
            assertEquals(EControlStatus.FIXED, choose(JUMP, group, Gamepad.BUTTON_LEFT_SHOULDER).status());
        }
        choose(DASH, LEFT, NORTH);
        hold(first, Gamepad.BUTTON_LEFT_SHOULDER);
        tick();
        assertTrue(inputs.player(0).getState(DASH));
    }

    // The button one player gains is one the other already has: it is asked for all the same
    @Test
    void theDefaultsComeBackForEachPlayer() {
        choose(JUMP, LEFT, NORTH);
        choose(STRIKE, LEFT, SOUTH);
        choose(JUMP, RIGHT, WEST);
        assertInputs(STRIKE, RIGHT, "button:SOUTH");

        assertTrue(controls.reset(JUMP, RIGHT).isDone());
        assertInputs(STRIKE, RIGHT, "button:WEST");
        assertInputs(JUMP, LEFT, "button:NORTH");

        choose(JUMP, RIGHT, NORTH);
        ControlChange change = controls.reset(JUMP);
        assertTrue(change.isDone());
        assertInputs(JUMP, LEFT, "button:SOUTH");
        assertInputs(JUMP, RIGHT, "button:SOUTH");
        assertInputs(STRIKE, LEFT, "button:NORTH");
        assertTrue(controls.reset(List.of(JUMP, STRIKE)).isDone());
        assertTrue(controls.isDefault(STRIKE));
    }

    @Test
    void aConflictIsThatOfOneGamepad() {
        for (InputGroup group : List.of(LEFT, RIGHT)) {
            options.set(controls.option(STRIKE),
                    options.get(controls.option(STRIKE)).with(group, List.of(button(SOUTH))));
        }
        List<ControlConflict> conflicts = controls.conflicts();
        assertEquals(2, conflicts.size());
        for (int player = 0; player < 2; ++player) {
            assertEquals(2, conflicts.get(player).uses().size());
            for (ControlUse use : conflicts.get(player).uses())
                assertEquals(conflicts.get(player).uses().get(0).group(), use.group());
        }
        options.set(controls.option(STRIKE), ActionInputs.NONE.with(RIGHT, List.of(button(SOUTH))));
        assertEquals(1, controls.conflicts().size());
    }

    @Test
    void theChoicesOfEachPlayerAreKept() {
        choose(JUMP, LEFT, NORTH);
        choose(JUMP, RIGHT, Gamepad.BUTTON_LEFT_STICK);
        String written = ControlType.option(JUMP).type().write(options.get(controls.option(JUMP))).toString();
        assertTrue(written.contains("\"gamepads/0\":[\"button:NORTH\"]"), written);

        start(inputs -> inputs.gamepad(0, "Left player").gamepad(1, "Right player"));
        assertInputs(JUMP, LEFT, "button:NORTH");
        assertInputs(JUMP, RIGHT, "button:LEFT_STICK");
        hold(second, Gamepad.BUTTON_LEFT_STICK);
        tick();
        assertTrue(inputs.player(1).getState(JUMP));
        assertFalse(inputs.player(0).getState(JUMP));
    }

    // ---- The readings ----

    @Test
    void theGamepadOfNobodyHasTheDefaults() {
        choose(JUMP, LEFT, NORTH);
        choose(JUMP, RIGHT, NORTH);
        hold(free, SOUTH);
        tick();
        assertSame(free, inputs.joining(JUMP));
        assertTrue(inputs.inputPressed(JUMP));
        assertEquals("A", inputs.text(JUMP, free));
        assertEquals("Y", inputs.text(JUMP, first));
    }

    // Without player: each gamepad by the inputs of who has it, all of them as one action
    @Test
    void withoutPlayerEveryGamepadCountsOnce() {
        choose(JUMP, LEFT, NORTH);
        hold(first, SOUTH);
        hold(second, NORTH);
        tick();
        assertFalse(inputs.getState(JUMP));

        gamepads.simulateReleaseAll();
        hold(first, NORTH);
        tick();
        assertTrue(inputs.inputPressed(JUMP));
        assertEquals(1, inputs.getValue(JUMP));
        hold(second, SOUTH);
        tick();
        assertFalse(inputs.inputPressed(JUMP));
        first.simulateButtonRelease(NORTH);
        tick();
        assertFalse(inputs.inputReleased(JUMP));
        assertTrue(inputs.getState(JUMP));
        second.simulateButtonRelease(SOUTH);
        tick();
        assertTrue(inputs.inputReleased(JUMP));
    }

    // The buttons go with the player, not with the gamepad
    @Test
    void anotherPlayerOfAGamepadHasTheirOwnInputs() {
        choose(JUMP, LEFT, NORTH);
        hold(second, NORTH);
        tick();
        int texts = inputs.player(1).textsVersion();
        assertEquals("A", inputs.player(1).text(JUMP));
        assertEquals("Y", inputs.player(0).text(JUMP, first));
        int everyone = inputs.textsVersion();
        assertEquals("A", inputs.text(JUMP));

        gamepads.assignPlayer(second, 0);
        assertTrue(inputs.player(0).getState(JUMP));
        assertNotEquals(texts, inputs.player(1).textsVersion());
        assertNotEquals(everyone, inputs.textsVersion());
        assertEquals("Y", inputs.text(JUMP));
    }

    // The name of their button stays without gamepad
    @Test
    void aPlayerWithoutGamepadReadsTheNameOfTheirInput() {
        choose(DASH, LEFT, NORTH);
        assertEquals("Y", inputs.player(0).text(DASH));
        gamepads.disconnectVirtual(first);
        tick();
        assertEquals("Y", inputs.player(0).text(DASH));
    }

    @Test
    void theActionThatCancelsIsReadByPlayer() {
        choose(JUMP, LEFT, NORTH);
        InputPicker picker = new InputPicker(inputs, RIGHT).setCancelAction(JUMP).start();
        hold(second, NORTH);
        tick();
        picker.update(0.1f);
        assertEquals("button:NORTH", Bindings.format(picker.entry()));

        gamepads.simulateReleaseAll();
        tick();
        picker.start();
        hold(first, NORTH);
        tick();
        picker.update(0.1f);
        assertFalse(picker.isWaiting());
        assertNull(picker.entry());
        // The button that cancelled is hidden, for this gamepad
        assertFalse(inputs.player(0).getState(JUMP));
    }

    // ---- The bindings ----

    @Test
    void theEntriesOfAPlayerReplaceTheCommonOnes() {
        ActionBindings common = ActionBindings.Of(any(key(GLFW_KEY_A), button(SOUTH)));
        ActionBindings bindings = common.with(LEFT, List.of(button(NORTH), button(WEST)));
        assertEquals(List.of(KEYBOARD, GAMEPADS, LEFT), bindings.groups());
        assertEquals(List.of("button:NORTH", "button:WEST"), texts(bindings.entries(LEFT)));
        assertEquals(List.of("button:SOUTH"), texts(bindings.entries(RIGHT)));
        assertEquals(List.of("button:SOUTH"), texts(bindings.gamepads()));
        assertEquals(List.of("button:NORTH", "button:WEST"), texts(bindings.entries(first)));
        assertSame(bindings, bindings.with(LEFT, bindings.entries(LEFT)));

        // The same as the common ones: they no longer follow them
        ActionBindings same = common.with(RIGHT, List.of(button(SOUTH))).with(GAMEPADS, List.of(button(WEST)));
        assertEquals(List.of("button:SOUTH"), texts(same.entries(RIGHT)));

        ActionBindings none = common.with(LEFT, List.of());
        assertEquals(List.of(), none.entries(LEFT));
        assertEquals(List.of(KEYBOARD, GAMEPADS), none.groups());
        assertSame(ActionBindings.NONE, none.with(KEYBOARD, List.of()).with(GAMEPADS, List.of()));
    }

    @Test
    void aBindingByPlayerIsReadBack() {
        ActionBindings bindings = ActionBindings.Of(any(key(GLFW_KEY_A), button(SOUTH)))
                .with(LEFT, List.of(button(NORTH))).with(RIGHT, List.of());
        ActionBindings read = ActionBindings.Of(bindings.binding());
        assertEquals(bindings.groups(), read.groups());
        for (InputGroup group : List.of(KEYBOARD, GAMEPADS, LEFT, RIGHT))
            assertEquals(texts(bindings.entries(group)), texts(read.entries(group)));

        // What a plugin adds is for everyone
        ActionBindings extended = ActionBindings.Of(any(bindings.binding(), button(WEST)));
        assertEquals(List.of("button:NORTH", "button:WEST"), texts(extended.entries(LEFT)));
        assertEquals(List.of("button:WEST"), texts(extended.entries(RIGHT)));
        assertEquals(List.of("button:SOUTH", "button:WEST"), texts(extended.gamepads()));
    }

    @Test
    void onlyTheGamepadsDependOnAPlayer() {
        InputByPlayer input = new InputByPlayer(null, Map.of(1, button(SOUTH)));
        assertNull(input.of(0));
        assertThrows(IllegalArgumentException.class, () -> new InputByPlayer(key(GLFW_KEY_A), Map.of()));
        assertThrows(IllegalArgumentException.class, () -> new InputByPlayer(null, Map.of(-1, button(SOUTH))));
        assertThrows(IllegalArgumentException.class, () -> new InputByPlayer(null, Map.of(0, input)));
        assertThrows(IllegalArgumentException.class, () -> Bindings.format(input));
        IAction own = input.of(1);
        assertEquals("button:SOUTH", Bindings.format(own));
    }

    // Declared by the game itself: its defaults differ from one player to the other
    @Test
    void theDefaultsMayDependOnThePlayer() {
        InputAction aim = InputAction.of("game:aim");
        start(inputs -> inputs.gamepad(0, "Left player").gamepad(1, "Right player")
                .action(aim, new InputByPlayer(button(NORTH), Map.of(1, button(Gamepad.BUTTON_LEFT_STICK))))
                .remappable(aim, "Aim"));
        assertInputs(aim, LEFT, "button:NORTH");
        assertInputs(aim, RIGHT, "button:LEFT_STICK");
        assertTrue(choose(aim, RIGHT, Gamepad.BUTTON_RIGHT_STICK).isDone());
        hold(second, Gamepad.BUTTON_RIGHT_STICK);
        hold(first, NORTH);
        tick();
        assertTrue(inputs.player(0).getState(aim) && inputs.player(1).getState(aim));
    }
}
