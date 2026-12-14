package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.sdl.SDL_Event;
import org.lwjgl.sdl.SDL_GamepadDeviceEvent;
import org.lwjgl.sdl.SDL_GamepadSensorEvent;
import org.lwjgl.sdl.SDL_JoyDeviceEvent;
import org.lwjgl.sdl.SDL_LogOutputFunction;
import org.lwjgl.system.MemoryUtil;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.sdl.SDLError.SDL_GetError;
import static org.lwjgl.sdl.SDLEvents.*;
import static org.lwjgl.sdl.SDLHints.*;
import static org.lwjgl.sdl.SDLInit.*;
import static org.lwjgl.sdl.SDLLog.*;

/*
 * SDL is a library of the process used for the gamepads only (GLFW keeps the windows, GL, keyboard and mouse):
 * initialized without video by the first engine whose gamepads are read through it, quit after the last one. Like
 * GLFW it runs on one thread, the one of its SDL_Init (the GLFW thread of the engines with windows): another one is
 * refused. Its events (gamepads and joysticks connected or removed, sensor samples) are read when an engine reads its
 * gamepads and given to the listener of every engine, each with its engine activated; the other events are dropped.
 * The gamepad mappings, rumble and LEDs belong to the process too: the last engine that writes wins.
 */
final class SdlProcess {
    // What SDL does for the process: replaced by a fake in the tests without SDL
    interface ILibrary {
        // Hints, log output, SDL_Init(SDL_INIT_GAMEPAD); false when it failed (the reason is logged)
        boolean init();

        void quit();

        // Reads the queued gamepad events and gives each one to the dispatcher
        void pump(MainAccess.ISdlGamepadListener dispatcher);
    }

    static final SdlProcess PROCESS = new SdlProcess(new Library());

    private static final class Listener {
        final Engine engine;
        final MainAccess.ISdlGamepadListener listener;

        Listener(Engine engine, MainAccess.ISdlGamepadListener listener) {
            this.engine = engine;
            this.listener = listener;
        }
    }

    private final ILibrary library;
    // Read while the events are given, changed under the lock
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    // Guarded by this: the thread of SDL_Init, null while SDL is not started
    private Thread thread;
    private final MainAccess.ISdlGamepadListener dispatcher = new Dispatcher();

    SdlProcess(ILibrary library) {
        this.library = library;
    }

    /*
     * The listener is given the events with its engine activated until the returned Runnable is run (once is enough);
     * the first one starts SDL, the last one quits it. Null when SDL could not start: nothing is counted then.
     * IllegalStateException: SDL runs on another thread.
     */
    synchronized Runnable subscribe(Engine engine, MainAccess.ISdlGamepadListener listener) {
        Thread current = Thread.currentThread();
        if (thread != null && thread != current)
            throw new IllegalStateException("SDL runs on the thread \"" + thread.getName() + "\": the gamepads of an "
                    + "engine cannot be read through it from the thread \"" + current.getName() + "\"");

        if (listeners.isEmpty()) {
            if (!library.init())
                return null;
            thread = current;
        }

        Listener added = new Listener(engine, listener);
        listeners.add(added);
        return () -> unsubscribe(added);
    }

    private synchronized void unsubscribe(Listener listener) {
        if (!listeners.remove(listener) || !listeners.isEmpty())
            return;

        library.quit();
        thread = null;
    }

    // Reads the events of SDL and gives them to every listener: nothing when SDL is not started or on another thread
    void pump() {
        synchronized (this) {
            if (thread != Thread.currentThread())
                return;
        }
        library.pump(dispatcher);
    }

    int listeners() {
        return listeners.size();
    }

    synchronized Thread thread() {
        return thread;
    }

    private interface IDelivery {
        void deliver(MainAccess.ISdlGamepadListener listener);
    }

    // Gives an event to every listener, each with its engine activated; one that throws is an ERROR, the others are
    // still told
    private final class Dispatcher implements MainAccess.ISdlGamepadListener {
        private void deliver(String what, IDelivery delivery) {
            for (Listener listener : listeners) {
                try {
                    Engine.RunActivated(listener.engine, () -> delivery.deliver(listener.listener));
                } catch (RuntimeException e) {
                    Logger.Error(Logger.CATEGORY_INPUT, "A listener of the SDL gamepads failed (" + what + ")", e);
                }
            }
        }

        @Override
        public void gamepadAdded(int instanceId) {
            deliver("gamepad " + instanceId + " added", listener -> listener.gamepadAdded(instanceId));
        }

        @Override
        public void joystickAdded(int instanceId) {
            deliver("joystick " + instanceId + " added", listener -> listener.joystickAdded(instanceId));
        }

        @Override
        public void removed(int instanceId) {
            deliver("joystick " + instanceId + " removed", listener -> listener.removed(instanceId));
        }

        @Override
        public void sensor(int instanceId, int sensor, long timestampNs, float x, float y, float z) {
            // Hundreds of samples per second: given without activating the engine nor allocating (the listener only
            // stores them), by index (no iterator)
            for (int i = 0; i < listeners.size(); ++i) {
                try {
                    listeners.get(i).listener.sensor(instanceId, sensor, timestampNs, x, y, z);
                } catch (RuntimeException e) {
                    Logger.Error(Logger.CATEGORY_INPUT, "A listener of the SDL gamepads failed (sensor sample)", e);
                }
            }
        }
    }

    private static final class Library implements ILibrary {
        private SDL_LogOutputFunction logOutput;
        private SDL_Event.Buffer events;

        @Override
        public boolean init() {
            try {
                // Without it SDL takes SIGINT and SIGTERM, and the shutdown hooks of the JVM no longer run
                SDL_SetHint(SDL_HINT_NO_SIGNAL_HANDLERS, "1");
                // The window with the focus is a GLFW one, never an SDL one: the gamepads are read whatever the focus
                SDL_SetHint(SDL_HINT_JOYSTICK_ALLOW_BACKGROUND_EVENTS, "1");
                // Windows: XInput has no trigger rumble; the raw input driver of SDL has it for the Xbox One and Series
                // pads (tried on an Xbox One pad). An environment variable SDL_JOYSTICK_RAWINPUT=0 wins over it
                SDL_SetHint(SDL_HINT_JOYSTICK_RAWINPUT, "1");
                logOutput = SDL_LogOutputFunction.create((userdata, category, priority, message) ->
                        log(priority, MemoryUtil.memUTF8(message)));
                SDL_SetLogOutputFunction(logOutput, MemoryUtil.NULL);

                if (!SDL_Init(SDL_INIT_GAMEPAD)) {
                    Logger.Warn(Logger.CATEGORY_INPUT, "SDL could not start for the gamepads: " + SDL_GetError());
                    restoreLogOutput();
                    return false;
                }
            } catch (LinkageError e) {
                // lwjgl-sdl or its natives missing for this platform
                Logger.Warn(Logger.CATEGORY_INPUT, "SDL is not available for the gamepads: " + e);
                // Never called by an SDL that could not load
                if (logOutput != null) {
                    logOutput.free();
                    logOutput = null;
                }
                return false;
            }

            events = SDL_Event.malloc(64);
            Logger.Info(Logger.CATEGORY_INPUT, "SDL started for the gamepads");
            return true;
        }

        private static void log(int priority, String message) {
            String line = "SDL: " + message;
            if (priority >= SDL_LOG_PRIORITY_ERROR)
                Logger.Error(Logger.CATEGORY_INPUT, line);
            else if (priority == SDL_LOG_PRIORITY_WARN)
                Logger.Warn(Logger.CATEGORY_INPUT, line);
            else if (priority == SDL_LOG_PRIORITY_INFO)
                Logger.Info(Logger.CATEGORY_INPUT, line);
            else
                Logger.Debug(Logger.CATEGORY_INPUT, line);
        }

        private void restoreLogOutput() {
            nSDL_SetLogOutputFunction(SDL_GetDefaultLogOutputFunction(), MemoryUtil.NULL);
            logOutput.free();
            logOutput = null;
        }

        @Override
        public void quit() {
            SDL_Quit();
            restoreLogOutput();
            events.free();
            events = null;
        }

        @Override
        public void pump(MainAccess.ISdlGamepadListener dispatcher) {
            SDL_PumpEvents();
            int count;
            // Read through the addresses: no struct view allocated per event (the samples of the sensors)
            while ((count = nSDL_PeepEvents(events.address(), events.capacity(), SDL_GETEVENT,
                    SDL_EVENT_JOYSTICK_AXIS_MOTION, SDL_EVENT_JOYSTICK_AXIS_MOTION + 0xFF)) > 0) {
                for (int i = 0; i < count; ++i)
                    dispatch(events.address() + (long) i * SDL_Event.SIZEOF, dispatcher);
            }
            // Nothing else is read: the other events do not pile up
            SDL_FlushEvents(SDL_EVENT_FIRST, SDL_EVENT_LAST);
        }

        private static void dispatch(long event, MainAccess.ISdlGamepadListener dispatcher) {
            switch (SDL_Event.ntype(event)) {
                case SDL_EVENT_GAMEPAD_ADDED:
                    dispatcher.gamepadAdded(SDL_GamepadDeviceEvent.nwhich(event));
                    break;
                case SDL_EVENT_JOYSTICK_ADDED:
                    dispatcher.joystickAdded(SDL_JoyDeviceEvent.nwhich(event));
                    break;
                case SDL_EVENT_JOYSTICK_REMOVED:
                    dispatcher.removed(SDL_JoyDeviceEvent.nwhich(event));
                    break;
                case SDL_EVENT_GAMEPAD_SENSOR_UPDATE:
                    dispatcher.sensor(SDL_GamepadSensorEvent.nwhich(event), SDL_GamepadSensorEvent.nsensor(event),
                            SDL_GamepadSensorEvent.nsensor_timestamp(event), SDL_GamepadSensorEvent.ndata(event, 0),
                            SDL_GamepadSensorEvent.ndata(event, 1), SDL_GamepadSensorEvent.ndata(event, 2));
                    break;
                default:
                    // Buttons and axes are read as a state, each tick
                    break;
            }
        }
    }
}
