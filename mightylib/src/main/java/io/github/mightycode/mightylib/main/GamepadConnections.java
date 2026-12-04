package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.glfw.GLFWJoystickCallback;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.glfw.GLFW.*;

/*
 * GLFW has one joystick callback for the process: it is set with the first listener and removed with the last one, and
 * tells every listener, each with its own engine activated. A listener that throws is an ERROR of the channel, the
 * others are still told. The gamepad mappings stay of the process too (glfwUpdateGamepadMappings adds them: the last
 * engine that gives a GUID wins).
 */
final class GamepadConnections {
    // The GLFW callback: replaced by a fake in the tests without GLFW
    interface IHook {
        void install(MainAccess.IGamepadConnectionListener dispatcher);

        void uninstall();
    }

    static final IHook GLFW = new IHook() {
        private GLFWJoystickCallback callback;

        @Override
        public void install(MainAccess.IGamepadConnectionListener dispatcher) {
            callback = GLFWJoystickCallback.create((jid, event) -> dispatcher.changed(jid, event == GLFW_CONNECTED));
            // None set before: the process sets only this one
            //noinspection resource
            glfwSetJoystickCallback(callback);
        }

        @Override
        public void uninstall() {
            // Detach from GLFW before freeing: glfwSetJoystickCallback looks up the previous closure by its address
            //noinspection resource
            glfwSetJoystickCallback(null);
            callback.free();
            callback = null;
        }
    };

    private static final class Listener {
        final Engine engine;
        final MainAccess.IGamepadConnectionListener listener;

        Listener(Engine engine, MainAccess.IGamepadConnectionListener listener) {
            this.engine = engine;
            this.listener = listener;
        }
    }

    private final IHook hook;
    // Read by the GLFW callback, changed under the lock
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    GamepadConnections(IHook hook) {
        this.hook = hook;
    }

    // Until the returned Runnable is run (once is enough, more does nothing)
    synchronized Runnable subscribe(Engine engine, MainAccess.IGamepadConnectionListener listener) {
        Listener added = new Listener(engine, listener);
        if (listeners.isEmpty())
            hook.install(this::dispatch);
        listeners.add(added);
        return () -> unsubscribe(added);
    }

    private synchronized void unsubscribe(Listener listener) {
        if (listeners.remove(listener) && listeners.isEmpty())
            hook.uninstall();
    }

    int listeners() {
        return listeners.size();
    }

    void dispatch(int joystickId, boolean connected) {
        for (Listener listener : listeners) {
            try {
                Engine.RunActivated(listener.engine, () -> listener.listener.changed(joystickId, connected));
            } catch (RuntimeException e) {
                // Thrown into a GLFW callback, it would stop the reading of the events
                Logger.Error(Logger.CATEGORY_INPUT, "A listener of the gamepad connections failed (joystick "
                        + joystickId + ")", e);
            }
        }
    }
}
