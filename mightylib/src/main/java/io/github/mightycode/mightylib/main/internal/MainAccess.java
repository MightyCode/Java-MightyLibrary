package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.ScreenshotRequests;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.sounds.OpenALSoundDevice;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugHttpServer;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import io.github.mightycode.mightylib.utils.internal.ProblemLog;
import org.json.JSONObject;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The access of the engine to the package-private members of the package main (AccessSlot). */
public final class MainAccess {
    private MainAccess() {}

    // The lists of the display options that depend on the screens
    public enum EDisplayChoices { MONITORS, RESOLUTIONS, REFRESH_RATES }

    public interface IEngineAccess {
        // What the console shows: program output and commands of every source; null without console nor debug mode
        ConsoleLog consoleLog(Engine engine);

        // The problems of the Logger channel received from the start to the shutdown (command problems)
        ProblemLog problems(Engine engine);

        // The log of the session in the folder of the player; null without log file
        LogFile logFile(Engine engine);

        // Test kit: the real keyboard, mouse and gamepads are ignored by this engine, only the simulated inputs count
        boolean isRealDevicesIgnored(Engine engine);

        // Runs the task on the current thread with the engine activated (bound to the thread and current view), the
        // previous ones restored; as is when the engine is null. The GLFW callbacks of a window run its engine's code so
        void runActivated(Engine engine, Runnable task);

        // The choices of a display option of the player, for the screens connected now; empty for an engine without
        // display options. Main thread
        List<String> displayChoices(Engine engine, EDisplayChoices choices, IOptionValues values);

        // One of the options of the window (its mode, its screen, its size): they follow the machine, not the game
        boolean isDisplayOption(Option<?> option);

        // The listener is told of the gamepads connected and disconnected (GLFW thread), with its engine activated
        // (none when null), until the returned Runnable is run. One GLFW callback serves every engine of the process
        Runnable subscribeGamepadConnections(Engine engine, IGamepadConnectionListener listener);

        // SDL of the process for the gamepads of the engine (initialized by the first one, quit after the last), its
        // events given to the listener with the engine activated until the returned Runnable is run; null when SDL
        // cannot start (natives missing, SDL_Init failed: the reason is logged). GLFW thread only
        // throws IllegalStateException on another thread than the one of SDL
        Runnable subscribeSdlGamepads(Engine engine, ISdlGamepadListener listener);

        // A window of the engine has the focus, or its real devices are ignored (test kit): the gamepads rumble
        boolean hasFocusedWindow(Engine engine);

        // Reads the gamepad events of SDL and gives them to every listener (each engine reading its gamepads asks);
        // nothing when SDL is not started
        void pumpSdlGamepads();

        // The engines of the process from the start of their setup to the end of their shutdown, in their order of start
        List<Engine> engines();

        // The same, the array of the process read without lock nor allocation (the Logger), never to modify
        Engine[] runningEngines();

        // Project, thread, state (setup, running, stopping), headless, windows, sound (openal, silent, other), debug
        // port and folder of the player of the engine, read from any thread
        JSONObject describe(Engine engine);

        // Run by the test kit (silent sound, no standard input nor debug server, no Discord); any thread
        boolean isUnderTest(Engine engine);

        // The presence on Discord claimed for the engine until its shutdown; false when another running engine of
        // the process has it
        boolean claimDiscord(Engine engine);

        // The HTTP debug server of the engine, null while not started (command web); any thread
        DebugHttpServer webServer(Engine engine);

        // The HTTP debug server started when it is not (main thread), the one running otherwise
        // throws IllegalStateException in release, when disabled (port -1) or without free port, with the reason
        DebugHttpServer startWebServer(Engine engine);

        // Stops it; false when not started (main thread)
        boolean stopWebServer(Engine engine);

        // The OpenAL device opened while the engine was the one of the thread: its context is the one of the thread
        // during each step of the engine, whatever wraps the device or the sound service. Several at once: the
        // oldest one still open counts, a second device of the game never takes the place of the one of the service
        void soundDeviceOpened(Engine engine, OpenALSoundDevice device);

        // The device ends: the engine has the context of the next one still open, or none
        void soundDeviceClosed(Engine engine, OpenALSoundDevice device);

        // Runs the task on the current thread with the engine bound to it (Engine.current), the previous one restored
        void runBound(Engine engine, Runnable task);

        // The geometries of the SVG files drawn by the engine (main thread)
        SVGGeometryCache svgGeometries(Engine engine);

        // The images of the SVG files drawn into textures by the engine (main thread)
        SVGTextureCache svgTextures(Engine engine);

        // An object of another package kept by the engine for its whole life, one per type, made by the factory at
        // the first call (the registry of the arcade worlds of the command physics); any thread
        <T> T attachment(Engine engine, Class<T> type, Supplier<? extends T> factory);
    }

    // A gamepad connected or disconnected (GLFW joystick id)
    public interface IGamepadConnectionListener {
        void changed(int joystickId, boolean connected);
    }

    // The gamepad events of SDL, by SDL instance id (SDL_JoystickID)
    public interface ISdlGamepadListener {
        // A device with a gamepad mapping (SDL_EVENT_GAMEPAD_ADDED), or one added since as a joystick
        void gamepadAdded(int instanceId);

        // A joystick, with or without gamepad mapping (SDL_EVENT_JOYSTICK_ADDED, before the gamepad event)
        void joystickAdded(int instanceId);

        void removed(int instanceId);

        // A sample of a sensor (SDL_SENSOR_GYRO, SDL_SENSOR_ACCEL), time of the sample in nanoseconds; given without
        // activating the engine (hundreds per second): only stored by the listener
        void sensor(int instanceId, int sensor, long timestampNs, float x, float y, float z);
    }

    public interface IWindowAccess {
        // The OpenGL context of the window, where the objects that are not shared (vertex arrays, framebuffers) live
        GLContext glContext(Window window);

        // The captures asked for the window (Screenshot, test kit), cancelled when it is destroyed
        ScreenshotRequests screenshots(Window window);
    }

    public interface IPlayerDataAccess {
        // The operations waiting or running, by path, sorted: "write" or "delete"
        Map<String, String> pending(PlayerData data);

        // The latest failures (at most 20), the oldest first: path, operation, message, date
        List<JSONObject> failures(PlayerData data);

        // The files read from now on are noted there as they were at this moment, whatever is written since; null: no
        // longer noted
        void note(PlayerData data, SeenFiles seen);

        // Detached: the files of these notes are read in place of those of the disk, the writes and the deletes asked
        // from now on stay in memory, read back as if they were done (their futures complete too). Null: attached
        // again, they are forgotten. The replay of a scene writes nothing of the player
        void detach(PlayerData data, SeenFiles given);
    }

    private static final AccessSlot<IEngineAccess> ENGINE = new AccessSlot<>(Engine.class);
    private static final AccessSlot<IWindowAccess> WINDOW = new AccessSlot<>(Window.class);
    private static final AccessSlot<IPlayerDataAccess> PLAYER_DATA = new AccessSlot<>(PlayerData.class);

    public static IEngineAccess engine() { return ENGINE.get(); }

    public static void setEngine(IEngineAccess access) { ENGINE.set(access); }

    public static IWindowAccess window() { return WINDOW.get(); }

    public static void setWindow(IWindowAccess access) { WINDOW.set(access); }

    public static IPlayerDataAccess playerData() { return PLAYER_DATA.get(); }

    public static void setPlayerData(IPlayerDataAccess access) { PLAYER_DATA.set(access); }
}
