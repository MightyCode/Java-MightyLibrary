package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.inputs.inputType.ActionBindings;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.IAction;
import io.github.mightycode.mightylib.inputs.inputType.InputAnd;
import io.github.mightycode.mightylib.inputs.inputType.InputGamepadAxis;
import io.github.mightycode.mightylib.inputs.inputType.InputOr;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;

import java.util.Arrays;
import java.util.List;

/*
 * When each scheme and each gamepad was last used in a window, for the labels of the actions (IInputs.lastDevice): the
 * tick of the last key or click pressed, button pressed, or stick or trigger pushed beyond the half. From the raw
 * devices, whatever the focus and the screens: a help text follows the device even under a text field. The movement of
 * the mouse, its wheel, the sensors, the touchpads and the simulated actions are no use.
 *
 * A key is a use of the schemes that have it in an entry, and of the one of the engine only when no other has: the Enter
 * of the second player of a shared keyboard, which also validates the menus of player 0, does not take the help of
 * player 0 away from their gamepad. A key of no entry is no use of a player, only of the readings without player.
 */
final class DeviceUses {
    static final long NEVER = -1;

    // By InputRegistry.index of the scheme
    private final long[] schemes;
    // The keys and the mouse buttons of the entries of each scheme
    private final boolean[][] keys;
    private final boolean[][] mouseButtons;
    private final int engineScheme;
    // The last key or click of no entry
    private long unbound = NEVER;
    // By slot
    private final long[] gamepads = new long[GamepadManager.SLOTS];

    private final InputRegistry registry;

    DeviceUses(InputRegistry registry) {
        this.registry = registry;
        int count = registry.getSchemes().size();
        schemes = new long[count];
        keys = new boolean[count][KeyboardManager.KEYS];
        mouseButtons = new boolean[count][MouseManager.MOUSE_BUTTONS];
        engineScheme = registry.index(InputScheme.KEYBOARD_MOUSE);
        Arrays.fill(schemes, NEVER);
        Arrays.fill(gamepads, NEVER);
    }

    // ---- The keys of each scheme, made again with the bindings ----

    void setBindings(Iterable<ActionBindings> bindings) {
        for (int scheme = 0; scheme < schemes.length; ++scheme) {
            Arrays.fill(keys[scheme], false);
            Arrays.fill(mouseButtons[scheme], false);
        }
        for (ActionBindings action : bindings) {
            for (InputScheme scheme : action.schemes()) {
                // Not declared: reading the action is the error
                if (!registry.isDeclared(scheme))
                    continue;
                int index = registry.index(scheme);
                for (IAction entry : action.entries(scheme))
                    addKeys(entry, index);
            }
        }
    }

    // Each input of a combination: an entry of a scheme has no other kind of input
    private void addKeys(IAction input, int scheme) {
        if (input instanceof InputAnd) {
            addKeys(((InputAnd) input).first(), scheme);
            addKeys(((InputAnd) input).second(), scheme);
        } else if (input instanceof InputOr) {
            addKeys(((InputOr) input).first(), scheme);
            addKeys(((InputOr) input).second(), scheme);
        } else if (input instanceof InputSimple) {
            InputSimple simple = (InputSimple) input;
            boolean[] codes = simple.type() == EInputType.Mouse ? mouseButtons[scheme] : keys[scheme];
            // A code no device has is never pressed
            if (simple.id() >= 0 && simple.id() < codes.length)
                codes[simple.id()] = true;
        }
    }

    // ---- The uses ----

    // The presses of the tick that starts. Null: absent devices
    void update(long tick, KeyboardManager keyboard, MouseManager mouse, GamepadManager manager) {
        if (keyboard != null) {
            for (int key = KeyboardManager.BEGIN_KEYS; key < KeyboardManager.KEYS; ++key) {
                if (keyboard.rawKeyPressed(key))
                    use(keys, key, tick);
            }
        }
        if (mouse != null) {
            for (int button = 0; button < MouseManager.MOUSE_BUTTONS; ++button) {
                if (mouse.rawButtonPressed(button))
                    use(mouseButtons, button, tick);
            }
        }
        if (manager == null)
            return;
        // By index: no iterator per tick
        List<Gamepad> connected = manager.getConnectedGamepads();
        for (int i = 0; i < connected.size(); ++i) {
            Gamepad gamepad = connected.get(i);
            if (isUsed(gamepad))
                gamepads[gamepad.getId()] = tick;
        }
    }

    // A gamepad that left, or came back meanwhile, was not used since. Even while the window sees no input
    void forgetLeft(GamepadManager manager) {
        for (int slot = 0; slot < gamepads.length; ++slot) {
            if (gamepads[slot] == NEVER)
                continue;
            Gamepad gamepad = manager.getGamepad(slot);
            if (gamepad == null || !gamepad.isConnected() || gamepad.connectedThisTick())
                gamepads[slot] = NEVER;
        }
    }

    private void use(boolean[][] codes, int code, long tick) {
        boolean found = false;
        for (int scheme = 0; scheme < schemes.length; ++scheme) {
            if (scheme != engineScheme && codes[scheme][code]) {
                schemes[scheme] = tick;
                found = true;
            }
        }
        if (found)
            return;
        if (codes[engineScheme][code])
            schemes[engineScheme] = tick;
        else
            unbound = tick;
    }

    private static boolean isUsed(Gamepad gamepad) {
        for (int button = 0; button < Gamepad.BUTTONS; ++button) {
            if (gamepad.buttonPressed(button))
                return true;
        }
        // Pushed at this tick: a stick that drifts, or that stays pushed on a table, takes nothing
        for (int axis = 0; axis < Gamepad.AXES; ++axis) {
            if (Math.abs(gamepad.getAxis(axis)) >= InputGamepadAxis.DEFAULT_THRESHOLD
                    && Math.abs(gamepad.getOldAxis(axis)) < InputGamepadAxis.DEFAULT_THRESHOLD)
                return true;
        }
        return false;
    }

    // The tick of the last use, NEVER without any
    long ofScheme(int scheme) { return schemes[scheme]; }

    // For the readings without player: a key of no entry is one of the scheme of the engine
    long ofSchemeForEveryone(int scheme) {
        return scheme == engineScheme ? Math.max(schemes[scheme], unbound) : schemes[scheme];
    }

    long ofGamepad(Gamepad gamepad) { return gamepads[gamepad.getId()]; }
}
