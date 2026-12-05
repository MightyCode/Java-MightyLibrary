package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.lwjgl.glfw.GLFWGamepadState;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Gamepads read through GLFW (XInput / DirectInput on Windows, mappings of SDL_GameControllerDB included in GLFW).
 * The connections come from the one joystick callback of the process, with the engine of the creator activated.
 */
class GlfwGamepadSource implements IGamepadSource {
    private final GLFWGamepadState state = GLFWGamepadState.malloc();
    // The engine that created the source (the one of its context manager), told of the connections
    private final Engine engine = Engine.currentOrNull();
    // Stops the connections to this source, null without callback
    private Runnable unsubscribe;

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

        ByteBuffer stateButtons = state.buttons();
        for (int button = 0; button < buttons.length; ++button)
            buttons[button] = stateButtons.get(button) == GLFW_PRESS;

        FloatBuffer stateAxes = state.axes();
        for (int axis = 0; axis < axes.length; ++axis)
            axes[axis] = stateAxes.get(axis);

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
