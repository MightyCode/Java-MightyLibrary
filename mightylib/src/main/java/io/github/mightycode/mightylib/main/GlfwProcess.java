package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.WindowPlatform;
import org.lwjgl.glfw.GLFWErrorCallback;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

import static org.lwjgl.glfw.GLFW.*;

/*
 * GLFW is a library of the process: initialized by the first engine with windows, terminated by the last one, with one
 * error callback set before the first glfwInit and freed after the last glfwTerminate. The thread of the first glfwInit
 * is the GLFW thread: GLFW creates the windows and receives their events there only, so an engine with windows started
 * on another thread meanwhile is refused. The platform hint (WindowPlatform) is applied before each glfwInit.
 */
final class GlfwProcess {
    // What GLFW does for the process: replaced by a fake in the tests without GLFW
    interface ILibrary {
        // Before glfwInit: the error callback of the process
        void setErrorCallback();

        // After the last glfwTerminate, or after a glfwInit that failed
        void freeErrorCallback();

        // Hints of the platform (WindowPlatform.applyInitHint), then glfwInit; false when it failed
        boolean init();

        // After a glfwInit that succeeded (WindowPlatform.readPlatform)
        void initialized();

        void terminate();
    }

    static final GlfwProcess PROCESS = new GlfwProcess(new Library());

    private final ILibrary library;
    // The connections of the gamepads, given to each engine that listens to them
    private final GamepadConnections gamepads = new GamepadConnections(GamepadConnections.GLFW);
    // The same for the screens
    private final MonitorConnections monitors = new MonitorConnections(MonitorConnections.GLFW);
    // Guarded by this: the engines with windows of the process and the thread of the glfwInit, null without them
    private final Set<Engine> engines = Collections.newSetFromMap(new IdentityHashMap<>());
    private Thread thread;
    // Inside the reading of the events, on the GLFW thread only (see readEvents)
    private boolean readingEvents;

    GlfwProcess(ILibrary library) {
        this.library = library;
    }

    /*
     * The engine uses GLFW from the current thread until release: the first one initializes it. False when glfwInit
     * failed (the error is reported by the callback and by the caller), nothing is counted then.
     * IllegalStateException: GLFW runs on another thread, the engine can't create windows here.
     */
    synchronized boolean acquire(Engine engine) {
        if (engines.contains(engine))
            return true;

        Thread current = Thread.currentThread();
        if (thread != null && thread != current)
            throw new IllegalStateException("GLFW runs on the thread \"" + thread.getName() + "\" of the engines with "
                    + "windows: an engine with windows cannot start on the thread \"" + current.getName() + "\" (GLFW "
                    + "creates the windows and receives their events on one thread only)");

        if (engines.isEmpty()) {
            library.setErrorCallback();
            if (!library.init()) {
                library.freeErrorCallback();
                return false;
            }
            library.initialized();
            thread = current;
        }
        engines.add(engine);
        return true;
    }

    // The engine stops using GLFW: the last one terminates it. Nothing for an engine that did not acquire it
    synchronized void release(Engine engine) {
        if (!engines.remove(engine) || !engines.isEmpty())
            return;

        library.terminate();
        library.freeErrorCallback();
        thread = null;
    }

    /*
     * Reads the events (glfwPollEvents), on the GLFW thread. They are those of every window of the process, whichever
     * engine asks: while they are read, the refresh callback of any window may draw it again (Context.redrawWindow),
     * under the engine of that window. Nested readings keep the state of the outer one.
     */
    void readEvents(Runnable poll) {
        boolean previous = readingEvents;
        readingEvents = true;
        try {
            poll.run();
        } finally {
            readingEvents = previous;
        }
    }

    // Inside readEvents: a window asked to be drawn again can be, whatever its engine
    boolean isReadingEvents() {
        return readingEvents;
    }

    GamepadConnections gamepads() {
        return gamepads;
    }

    MonitorConnections monitors() {
        return monitors;
    }

    // The thread of GLFW, null when no engine uses it
    synchronized Thread thread() {
        return thread;
    }

    synchronized int engines() {
        return engines.size();
    }

    private static final class Library implements ILibrary {
        private GLFWErrorCallback callback;

        @Override
        public void setErrorCallback() {
            // GLFW errors (window or context creation, misuse...) go to the Logger channel
            callback = GLFWErrors.callback();
            // None set before: the process sets only this one
            //noinspection resource
            glfwSetErrorCallback(callback);
        }

        @Override
        public void freeErrorCallback() {
            if (callback == null)
                return;
            // Returns the callback, freed just below
            //noinspection resource
            glfwSetErrorCallback(null);
            callback.free();
            callback = null;
        }

        @Override
        public boolean init() {
            WindowPlatform.applyInitHint();
            return glfwInit();
        }

        @Override
        public void initialized() {
            WindowPlatform.readPlatform();
        }

        @Override
        public void terminate() {
            glfwTerminate();
        }
    }
}
