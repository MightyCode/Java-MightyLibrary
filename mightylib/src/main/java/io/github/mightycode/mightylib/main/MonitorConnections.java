package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.glfw.GLFWMonitorCallback;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.glfw.GLFW.*;

/*
 * GLFW has one monitor callback for the process: it is set with the first listener and removed with the last one, and
 * tells every listener on the GLFW thread, each with its own engine activated (as GamepadConnections). A listener that
 * throws is an ERROR of the channel, the others are still told.
 */
final class MonitorConnections {
    interface IListener {
        // The handle of a monitor unplugged is no more valid for GLFW: only to compare
        void changed(long monitor, boolean connected);
    }

    // The GLFW callback: replaced by a fake in the tests without GLFW
    interface IHook {
        void install(IListener dispatcher);

        void uninstall();
    }

    static final IHook GLFW = new IHook() {
        private GLFWMonitorCallback callback;

        @Override
        public void install(IListener dispatcher) {
            callback = GLFWMonitorCallback.create((monitor, event) -> dispatcher.changed(monitor,
                    event == GLFW_CONNECTED));
            // None set before: the process sets only this one
            //noinspection resource
            glfwSetMonitorCallback(callback);
        }

        @Override
        public void uninstall() {
            // Detach from GLFW before freeing, as the callback of the gamepads
            //noinspection resource
            glfwSetMonitorCallback(null);
            callback.free();
            callback = null;
        }
    };

    private static final class Listener {
        final Engine engine;
        final IListener listener;

        Listener(Engine engine, IListener listener) {
            this.engine = engine;
            this.listener = listener;
        }
    }

    private final IHook hook;
    // Read by the GLFW callback, changed under the lock
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();

    MonitorConnections(IHook hook) {
        this.hook = hook;
    }

    // Until the returned Runnable is run (once is enough, more does nothing). GLFW thread, GLFW initialized
    synchronized Runnable subscribe(Engine engine, IListener listener) {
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

    void dispatch(long monitor, boolean connected) {
        for (Listener listener : listeners) {
            try {
                Engine.RunActivated(listener.engine, () -> listener.listener.changed(monitor, connected));
            } catch (RuntimeException e) {
                // Thrown into a GLFW callback, it would stop the reading of the events
                Logger.Error(Logger.CATEGORY_ENGINE, "A listener of the monitor connections failed", e);
            }
        }
    }
}
