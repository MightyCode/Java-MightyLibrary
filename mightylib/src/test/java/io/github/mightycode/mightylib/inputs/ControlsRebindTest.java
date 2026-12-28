package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.ManualExecutor;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.Registrations;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import static io.github.mightycode.mightylib.inputs.TestControls.GAMEPADS;
import static io.github.mightycode.mightylib.inputs.TestControls.KEYBOARD;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The windows follow the inputs the player chooses
@ExtendWith(BareEngineExtension.class)
class ControlsRebindTest {
    private static final InputAction JUMP = InputAction.of("game:jump");
    private static final InputAction STRIKE = InputAction.of("game:strike");
    private static final InputAction MAP = InputAction.of("game:map");

    @TempDir
    Path folder;

    private final List<InputManager> windows = new ArrayList<>();
    private InputRegistry registry;
    private EngineOptions options;
    private Controls controls;
    private int rebinds;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Registrations registrations = TestControls.collect(TestControls.plugin("game", inputs -> inputs
                .action(JUMP, any(key(GLFW_KEY_SPACE), button(Gamepad.BUTTON_SOUTH))).remappable(JUMP, "Jump")
                .action(STRIKE, any(key(GLFW_KEY_X), button(Gamepad.BUTTON_WEST))).remappable(STRIKE, "Strike")
                .action(MAP, key(GLFW_KEY_M))));
        registry = registrations.inputs();
        options = TestControls.options(registrations, folder, new ManualExecutor());
        controls = InputsAccess.controls().create(registry, options);
        InputsAccess.controls().setWindows(controls, this::rebind);
    }

    // What the engine does (ContextManager)
    private void rebind(Collection<InputAction> actions) {
        ++rebinds;
        for (InputManager window : windows)
            window.rebind(actions);
    }

    private InputManager window(boolean pluginInputs) {
        InputManager window = new InputManager(new KeyboardManager(), null, new InputPlayers(registry, null), registry,
                controls);
        window.bindDefaults(pluginInputs);
        windows.add(window);
        return window;
    }

    // The effect of the options, that a started engine calls
    private void choose(InputAction action, InputGroup group, int index, String entry) {
        assertTrue(controls.choose(action, group, index, parse(entry)).isDone());
        InputsAccess.controls().apply(controls);
    }

    private static void hold(InputManager window, int key) {
        window.getKeyboardManager().simulateKey(key, Simulation.UNTIL_RELEASE);
    }

    private static void release(InputManager window, int key) { window.getKeyboardManager().simulateKeyRelease(key); }

    private static void assertStartedBy(InputManager window, InputAction action, int key) {
        hold(window, key);
        window.updateInputs();
        assertTrue(window.inputPressed(action), action.toString());
        release(window, key);
        window.updateInputs();
        assertFalse(window.getState(action), action.toString());
    }

    private static void assertNotStartedBy(InputManager window, InputAction action, int key) {
        hold(window, key);
        window.updateInputs();
        assertFalse(window.getState(action), action.toString());
        release(window, key);
        window.updateInputs();
    }

    @Test
    void everyWindowFollowsAChoice() {
        InputManager first = window(true);
        InputManager second = window(true);
        choose(JUMP, KEYBOARD, 0, "key:X");

        // One change for the exchange of two actions
        assertEquals(1, rebinds);
        InputsAccess.controls().apply(controls);
        assertEquals(1, rebinds);
        for (InputManager window : windows) {
            assertStartedBy(window, JUMP, GLFW_KEY_X);
            assertStartedBy(window, STRIKE, GLFW_KEY_SPACE);
            assertNotStartedBy(window, JUMP, GLFW_KEY_SPACE);
            assertStartedBy(window, MAP, GLFW_KEY_M);
        }
        assertSame(controls.bindings(JUMP).binding(), first.bindings(JUMP).binding());
        assertSame(first.bindings(JUMP), second.bindings(JUMP));
    }

    @Test
    void aWindowOpenedAfterTheChoiceHasIt() {
        choose(JUMP, KEYBOARD, 0, "key:J");
        InputManager window = window(true);
        assertStartedBy(window, JUMP, GLFW_KEY_J);
        assertNotStartedBy(window, JUMP, GLFW_KEY_SPACE);
    }

    @Test
    void aManagerWithoutControlsHasTheDefaults() {
        choose(JUMP, KEYBOARD, 0, "key:J");
        InputManager window = new InputManager(new KeyboardManager(), null, new InputPlayers(registry, null), registry);
        window.bindDefaults(true);
        window.rebind(List.of(JUMP));
        assertStartedBy(window, JUMP, GLFW_KEY_SPACE);
    }

    // The detached console has none of the actions of the game: a choice does not give it one
    @Test
    void aWindowWithoutTheInputsOfTheGameIsLeftAlone() {
        InputManager console = window(false);
        choose(JUMP, KEYBOARD, 0, "key:J");
        assertNull(console.findAction("jump"));
        assertNotStartedBy(console, JUMP, GLFW_KEY_J);
    }

    @Test
    void whatTheCodeBindsStays() {
        InputManager window = window(true);
        window.init(new ActionInput[]{new ActionInput(JUMP, key(GLFW_KEY_U))});
        choose(JUMP, KEYBOARD, 0, "key:J");
        assertStartedBy(window, JUMP, GLFW_KEY_U);
        assertNotStartedBy(window, JUMP, GLFW_KEY_J);

        // Until the bindings of the registry are asked again
        window.bindDefaults(true);
        assertStartedBy(window, JUMP, GLFW_KEY_J);
        choose(JUMP, KEYBOARD, 0, "key:L");
        assertStartedBy(window, JUMP, GLFW_KEY_L);
    }

    @Test
    void theKeyJustChosenDoesNothingUntilItsRelease() {
        InputManager window = window(true);
        hold(window, GLFW_KEY_J);
        window.updateInputs();
        choose(JUMP, KEYBOARD, 0, "key:J");
        for (int i = 0; i < 3; ++i) {
            assertFalse(window.getState(JUMP));
            assertFalse(window.inputPressed(JUMP));
            assertFalse(window.pressedWithin(JUMP, 10));
            assertEquals(0, window.heldTime(JUMP));
            window.updateInputs();
        }
        release(window, GLFW_KEY_J);
        window.updateInputs();
        assertFalse(window.inputReleased(JUMP));
        assertStartedBy(window, JUMP, GLFW_KEY_J);
    }

    // The key that jumped is no more one of the action, which is released without a sound
    @Test
    void theHeldActionThatChangesIsReleased() {
        InputManager window = window(true);
        hold(window, GLFW_KEY_SPACE);
        window.updateInputs();
        assertTrue(window.getState(JUMP));
        choose(JUMP, KEYBOARD, 0, "key:J");
        assertFalse(window.getState(JUMP));
        assertEquals(0, window.heldTime(JUMP));
        assertFalse(window.pressedWithin(JUMP, 10));
        window.updateInputs();
        assertFalse(window.getState(JUMP));
        assertStartedBy(window, JUMP, GLFW_KEY_J);
    }

    // A key held for an action that keeps its inputs goes on
    @Test
    void theOtherActionsStayHeld() {
        InputManager window = window(true);
        hold(window, GLFW_KEY_M);
        window.updateInputs();
        choose(JUMP, KEYBOARD, 0, "key:J");
        assertTrue(window.getState(MAP));
        window.updateInputs();
        assertTrue(window.getState(MAP));
        assertFalse(window.inputPressed(MAP));
    }

    @Test
    void theTextsAndTheDevicesFollow() {
        InputManager window = window(true);
        window.updateInputs();
        String before = window.text(JUMP);
        int version = window.textsVersion();
        window.rebind(controls.actions());
        assertEquals(version, window.textsVersion(), "nothing changed");

        choose(JUMP, KEYBOARD, 0, "key:F5");
        assertNotEquals(version, window.textsVersion());
        assertNotEquals(before, window.text(JUMP));
        assertEquals("F5", window.text(JUMP));

        // The key of an action counts as a use of its device
        assertStartedBy(window, JUMP, GLFW_KEY_F5);
        assertEquals(InputScheme.KEYBOARD_MOUSE, window.lastDevice());
    }

    @Test
    void aGamepadFollowsToo() {
        GamepadManager gamepads = TestInputs.Gamepads();
        InputManager window = new InputManager(new KeyboardManager(), null, new InputPlayers(registry, gamepads),
                registry, controls);
        window.bindDefaults(true);
        windows.add(window);
        choose(JUMP, GAMEPADS, 0, "button:NORTH");
        assertEquals(List.of("key:SPACE"), TestControls.texts(window.bindings(JUMP).entries(KEYBOARD)));
        assertEquals(List.of("button:NORTH"), TestControls.texts(window.bindings(JUMP).entries(GAMEPADS)));

        Gamepad gamepad = gamepads.connectVirtual();
        gamepad.simulateButton(Gamepad.BUTTON_NORTH, Simulation.UNTIL_RELEASE);
        gamepads.updateInputs();
        window.updateInputs();
        assertTrue(window.inputPressed(JUMP));
    }

    @Test
    void aResetGivesTheDefaultsBackToTheWindows() {
        InputManager window = window(true);
        choose(JUMP, KEYBOARD, 0, "key:X");
        controls.resetAll();
        InputsAccess.controls().apply(controls);
        assertStartedBy(window, JUMP, GLFW_KEY_SPACE);
        assertStartedBy(window, STRIKE, GLFW_KEY_X);
    }
}
