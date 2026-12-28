package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.TestInputs;
import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.format;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.parse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.*;

// The keys and the buttons the plugin of the engine gives to the actions of the menus, read with simulated devices
class MenuActionsTest {
    private static final List<InputAction> ACTIONS = List.of(MenuActions.UP, MenuActions.DOWN, MenuActions.LEFT,
            MenuActions.RIGHT, MenuActions.VALIDATE, MenuActions.BACK, MenuActions.NEXT, MenuActions.PREVIOUS,
            MenuActions.CLICK, MenuActions.PAUSE, MenuActions.PREVIOUS_PAGE, MenuActions.NEXT_PAGE, MenuActions.CLEAR);

    private static InputRegistry registry(List<IPlugin> plugins) {
        EngineConfig config = new EngineConfig();
        return EngineRegistry.Collect(new EnginePlugin(config, () -> null, () -> null,
                new PlayerData(Path.of(config.getPlayerDataFolder())), false), plugins).inputs();
    }

    private static InputManager inputs(List<IPlugin> plugins) {
        InputManager inputs = TestInputs.KeyboardManager(null, registry(plugins));
        // As the window of the console: the actions of the engine alone
        inputs.bindDefaults(false);
        return inputs;
    }

    // The actions pressed at the tick these keys go down
    private static void assertPressed(InputManager inputs, List<InputAction> expected, int... keys) {
        inputs.simulateReleaseAll();
        inputs.updateInputs();
        for (int key : keys)
            inputs.getKeyboardManager().simulateKey(key, 1);
        inputs.updateInputs();
        for (InputAction action : ACTIONS)
            assertEquals(expected.contains(action), inputs.inputPressed(action), action.toString());
    }

    @Test
    void eachKeyPressesItsAction() {
        InputManager inputs = inputs(List.of());
        assertPressed(inputs, List.of(MenuActions.UP), GLFW_KEY_UP);
        assertPressed(inputs, List.of(MenuActions.DOWN), GLFW_KEY_DOWN);
        assertPressed(inputs, List.of(MenuActions.LEFT), GLFW_KEY_LEFT);
        assertPressed(inputs, List.of(MenuActions.RIGHT), GLFW_KEY_RIGHT);
        for (int key : new int[]{GLFW_KEY_ENTER, GLFW_KEY_KP_ENTER, GLFW_KEY_SPACE})
            assertPressed(inputs, List.of(MenuActions.VALIDATE), key);
        assertPressed(inputs, List.of(MenuActions.BACK, MenuActions.PAUSE), GLFW_KEY_ESCAPE);
        assertPressed(inputs, List.of(MenuActions.PREVIOUS_PAGE), GLFW_KEY_PAGE_UP);
        assertPressed(inputs, List.of(MenuActions.NEXT_PAGE), GLFW_KEY_PAGE_DOWN);
        assertPressed(inputs, List.of(MenuActions.CLEAR), GLFW_KEY_DELETE);
        assertPressed(inputs, List.of(MenuActions.CLEAR), GLFW_KEY_BACKSPACE);
    }

    // A text field or the console that is typed in keeps Backspace and Delete
    @Test
    void aTextBeingTypedKeepsTheKeysThatClear() {
        InputManager inputs = inputs(List.of());
        inputs.focus().request("field");
        for (int key : new int[]{GLFW_KEY_DELETE, GLFW_KEY_BACKSPACE}) {
            assertPressed(inputs, List.of(), key);
            assertEquals(key, inputs.getKeyboardManager().getRawKeyEvents().get(0).key());
        }
    }

    // The cross, the left stick and the buttons of a gamepad (GLFW: y of a stick downwards)
    @Test
    void aGamepadPressesTheActions() {
        GamepadManager gamepads = TestInputs.Gamepads();
        InputManager inputs = TestInputs.KeyboardManager(gamepads, registry(List.of()));
        inputs.bindDefaults(false);
        Gamepad gamepad = gamepads.connectVirtual();
        gamepads.updateInputs();

        Map<InputAction, Runnable> presses = new LinkedHashMap<>();
        presses.put(MenuActions.UP, () -> gamepad.simulateButton(Gamepad.BUTTON_DPAD_UP, 1));
        presses.put(MenuActions.DOWN, () -> gamepad.simulateButton(Gamepad.BUTTON_DPAD_DOWN, 1));
        presses.put(MenuActions.LEFT, () -> gamepad.simulateButton(Gamepad.BUTTON_DPAD_LEFT, 1));
        presses.put(MenuActions.RIGHT, () -> gamepad.simulateButton(Gamepad.BUTTON_DPAD_RIGHT, 1));
        presses.put(MenuActions.VALIDATE, () -> gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1));
        presses.put(MenuActions.BACK, () -> gamepad.simulateButton(Gamepad.BUTTON_EAST, 1));
        presses.put(MenuActions.PAUSE, () -> gamepad.simulateButton(Gamepad.BUTTON_START, 1));
        presses.put(MenuActions.PREVIOUS_PAGE, () -> gamepad.simulateButton(Gamepad.BUTTON_LEFT_SHOULDER, 1));
        presses.put(MenuActions.NEXT_PAGE, () -> gamepad.simulateButton(Gamepad.BUTTON_RIGHT_SHOULDER, 1));
        presses.put(MenuActions.CLEAR, () -> gamepad.simulateButton(Gamepad.BUTTON_WEST, 1));
        presses.forEach((action, press) -> assertPressedByGamepad(inputs, gamepads, action, press));

        Map<InputAction, Runnable> pushes = Map.of(
                MenuActions.UP, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_Y, -1, 1),
                MenuActions.DOWN, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_Y, 1, 1),
                MenuActions.LEFT, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, -1, 1),
                MenuActions.RIGHT, () -> gamepad.simulateAxis(Gamepad.AXIS_LEFT_X, 1, 1));
        pushes.forEach((action, push) -> assertPressedByGamepad(inputs, gamepads, action, push));
    }

    private static void assertPressedByGamepad(InputManager inputs, GamepadManager gamepads, InputAction expected,
                                               Runnable press) {
        gamepads.updateInputs();
        inputs.updateInputs();
        press.run();
        gamepads.updateInputs();
        inputs.updateInputs();
        for (InputAction action : ACTIONS)
            assertEquals(action == expected, inputs.inputPressed(action), expected + ": " + action);
    }

    @Test
    void shiftAndTabIsPreviousAndNextTogether() {
        InputManager inputs = inputs(List.of());
        assertPressed(inputs, List.of(MenuActions.NEXT), GLFW_KEY_TAB);
        assertPressed(inputs, List.of(MenuActions.NEXT, MenuActions.PREVIOUS), GLFW_KEY_LEFT_SHIFT, GLFW_KEY_TAB);
        assertPressed(inputs, List.of(MenuActions.NEXT, MenuActions.PREVIOUS), GLFW_KEY_RIGHT_SHIFT, GLFW_KEY_TAB);
        assertPressed(inputs, List.of(), GLFW_KEY_LEFT_SHIFT);
    }

    @Test
    void aPluginChangesAKey() {
        InputManager inputs = inputs(List.of(new IPlugin() {
            @Override
            public String namespace() {
                return "test_menu_actions";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.inputs().replace(MenuActions.UP, key(GLFW_KEY_W));
            }
        }));
        assertPressed(inputs, List.of(MenuActions.UP), GLFW_KEY_W);
        assertPressed(inputs, List.of(), GLFW_KEY_UP);
    }

    @Test
    void anActionIsSimulatedWithoutDevice() {
        InputManager inputs = TestInputs.Manager(registry(List.of()));
        inputs.bindDefaults(true);
        inputs.simulatePress(MenuActions.VALIDATE, 1);
        inputs.updateInputs();
        assertTrue(inputs.inputPressed(MenuActions.VALIDATE));
    }

    // What a file of the player writes: no default of the engine is out of its reach
    @Test
    void everyDefaultEntryIsWrittenThenReadBack() {
        InputManager inputs = inputs(List.of());
        int entries = 0;
        for (ActionInput action : inputs.getActions()) {
            ActionBindings bindings = inputs.bindings(action.action());
            assertTrue(bindings.others().isEmpty(), action.action().toString());
            List<IAction> all = new ArrayList<>(bindings.gamepads());
            for (InputScheme scheme : bindings.schemes())
                all.addAll(bindings.entries(scheme));
            for (IAction entry : all)
                assertEquals(format(entry), format(parse(format(entry))));
            entries += all.size();
        }
        assertTrue(entries > ACTIONS.size(), String.valueOf(entries));
        assertEquals("(key:LEFT_SHIFT|key:RIGHT_SHIFT)+key:TAB",
                format(inputs.bindings(MenuActions.PREVIOUS).entries(InputScheme.KEYBOARD_MOUSE).get(0)));
    }
}
