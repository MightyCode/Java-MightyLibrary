package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.Arrays;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Gamepads read through GLFW (XInput / DirectInput on Windows, mappings of SDL_GameControllerDB included in GLFW).
 * The connections come from the one joystick callback of the process, with the engine of the creator activated.
 */
class GlfwGamepadSource implements IGamepadSource {
    // Engine button of each GLFW button (GLFW_GAMEPAD_BUTTON_A...), the one at the same place on the pad
    static final int[] BUTTONS_OF_GLFW = new int[GLFW_GAMEPAD_BUTTON_LAST + 1];

    static {
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_A] = Gamepad.BUTTON_SOUTH;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_B] = Gamepad.BUTTON_EAST;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_X] = Gamepad.BUTTON_WEST;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_Y] = Gamepad.BUTTON_NORTH;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_LEFT_BUMPER] = Gamepad.BUTTON_LEFT_SHOULDER;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_RIGHT_BUMPER] = Gamepad.BUTTON_RIGHT_SHOULDER;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_BACK] = Gamepad.BUTTON_BACK;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_START] = Gamepad.BUTTON_START;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_GUIDE] = Gamepad.BUTTON_GUIDE;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_LEFT_THUMB] = Gamepad.BUTTON_LEFT_STICK;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_RIGHT_THUMB] = Gamepad.BUTTON_RIGHT_STICK;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_DPAD_UP] = Gamepad.BUTTON_DPAD_UP;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_DPAD_RIGHT] = Gamepad.BUTTON_DPAD_RIGHT;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_DPAD_DOWN] = Gamepad.BUTTON_DPAD_DOWN;
        BUTTONS_OF_GLFW[GLFW_GAMEPAD_BUTTON_DPAD_LEFT] = Gamepad.BUTTON_DPAD_LEFT;
    }

    // Engine axis of each GLFW axis: the same order (left x, left y, right x, right y, left trigger, right trigger)
    static final int[] AXES_OF_GLFW = {
            Gamepad.AXIS_LEFT_X, Gamepad.AXIS_LEFT_Y, Gamepad.AXIS_RIGHT_X, Gamepad.AXIS_RIGHT_Y,
            Gamepad.AXIS_LEFT_TRIGGER, Gamepad.AXIS_RIGHT_TRIGGER
    };

    private final GLFWGamepadState state = GLFWGamepadState.malloc();
    // The engine that created the source (the one of its context manager), told of the connections
    private final Engine engine = Engine.currentOrNull();
    // Stops the connections to this source, null without callback
    private Runnable unsubscribe;

    @Override
    public EGamepadBackend backend() {
        return EGamepadBackend.GLFW;
    }

    @Override
    public void setConnectionCallback(IConnectionCallback connectionCallback) {
        if (unsubscribe != null) {
            unsubscribe.run();
            unsubscribe = null;
        }
        if (connectionCallback == null)
            return;

        // Run with the engine of this source activated: the real devices it ignores are its own
        unsubscribe = MainAccess.engine().subscribeGamepadConnections(engine, (jid, connected) -> {
            if (!RealDevices.isIgnored())
                connectionCallback.changed(jid, connected);
        });
    }

    @Override
    public boolean isPresent(int joystickId) {
        // Ignored real devices: no gamepad is ever connected
        return !RealDevices.isIgnored() && glfwJoystickPresent(joystickId);
    }

    @Override
    public boolean isGamepad(int joystickId) {
        return glfwJoystickIsGamepad(joystickId);
    }

    @Override
    public String getName(int joystickId) {
        String name = glfwJoystickIsGamepad(joystickId) ? glfwGetGamepadName(joystickId) : null;
        return name != null ? name : glfwGetJoystickName(joystickId);
    }

    @Override
    public String getGuid(int joystickId) {
        return glfwGetJoystickGUID(joystickId);
    }

    @Override
    public boolean read(int joystickId, boolean[] buttons, float[] axes) {
        if (RealDevices.isIgnored() || !glfwGetGamepadState(joystickId, state))
            return false;

        // GLFW has no misc, paddle or touchpad button: released
        Arrays.fill(buttons, false);
        ByteBuffer stateButtons = state.buttons();
        for (int button = 0; button < BUTTONS_OF_GLFW.length; ++button)
            buttons[BUTTONS_OF_GLFW[button]] = stateButtons.get(button) == GLFW_PRESS;

        FloatBuffer stateAxes = state.axes();
        for (int axis = 0; axis < AXES_OF_GLFW.length; ++axis) {
            int engineAxis = AXES_OF_GLFW[axis];
            float value = stateAxes.get(axis);
            // GLFW triggers go from -1 (released) to 1
            axes[engineAxis] = Gamepad.isTrigger(engineAxis) ? (value + 1) / 2 : value;
        }

        return true;
    }

    @Override
    public boolean addMappings(String mappings) {
        ByteBuffer text = MemoryUtil.memASCII(mappings);
        try {
            return glfwUpdateGamepadMappings(text);
        } finally {
            MemoryUtil.memFree(text);
        }
    }

    @Override
    public void free() {
        setConnectionCallback(null);
        state.free();
    }
}
