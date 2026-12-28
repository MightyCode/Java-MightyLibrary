package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import org.apiguardian.api.API;

import static org.apiguardian.api.API.Status.INTERNAL;

/** Bridge of the test kit to the package-private start, loop and process-wide state of the engine. Not for the games. */
@API(status = INTERNAL)
public final class KitEngineAccess {
    private KitEngineAccess() {}

    // An engine run by the test kit: silent sound, neither standard input nor debug server, strict or lenient resources
    public static Engine create(EngineConfig config, boolean strictResources) {
        Engine engine = new Engine(config);
        engine.setUnderTest(strictResources);
        return engine;
    }

    // Whether the game chose the folder of the player, instead of the default one
    public static boolean isPlayerDataFolderGiven(EngineConfig config) {
        return config.isPlayerDataFolderGiven();
    }

    public static boolean isStrictResources(Engine engine) {
        return engine.isStrictResources();
    }

    // The engine activated on the current thread (bound to it, current view, its OpenAL context) until the returned
    // Runnable is run, the previous ones restored then (nested, last opened first closed)
    public static Runnable activate(Engine engine) {
        Engine.Activation activation = engine.activate();
        return activation::close;
    }

    // The OpenGL context of the main window of the engine made current on this thread (nothing without window)
    public static void bindMainWindow(Engine engine) {
        engine.bindMainWindow();
    }

    // The thread GLFW runs on (the one of the first engine with windows still running), null without such engine
    public static Thread glfwThread() {
        return GlfwProcess.PROCESS.thread();
    }

    // ListError.NO_ERROR or the error of the start
    public static int setupHeadless(Engine engine, IGLElementSink sink) {
        return engine.setupHeadless(sink);
    }

    public static int setup(Engine engine) {
        return engine.setup();
    }

    public static int shutdown(Engine engine, int status) {
        return engine.shutdown(status);
    }

    public static void tick(Engine engine) {
        MainLoop.tick(engine);
    }

    public static void frame(Engine engine, long deadlineNanos) {
        MainLoop.frame(engine, deadlineNanos);
    }

    // Frames whose fence is not deleted yet (the GPU may still draw them): FramesInFlight.MAX_FRAMES at most
    public static int framesInFlight(Engine engine) {
        return engine.framesInFlight();
    }

    public static int maxFramesInFlight() {
        return FramesInFlight.MAX_FRAMES;
    }

    public static boolean isStopRequested(Engine engine) {
        return engine.isStopRequested();
    }

    public static boolean isAnySceneLoading(Engine engine) {
        return engine.isAnySceneLoading();
    }

    // Geometries of SVG files asked by the renderers and not yet published: the loading waits for them
    public static int pendingSVGBuilds(Engine engine) {
        return engine.svgGeometries().pendingBuilds();
    }

    // Places of SVG images given back and not free yet (deleted frames later): the leak check waits for them
    public static int pendingSVGReleases(Engine engine) {
        return engine.svgTextures().pendingReleases();
    }

    // Before the setup of an engine with windows: they are created hidden
    public static void setHiddenWindows(Engine engine, boolean hidden) {
        engine.setHiddenWindows(hidden);
    }

    // Before the setup: true, the keyboard, the mouse and the gamepads of the machine are ignored by this engine, only
    // the simulated inputs count
    public static void setRealDevicesIgnored(Engine engine, boolean ignored) {
        engine.setRealDevicesIgnored(ignored);
    }

    // The window that has the focus for this engine, its real devices ignored; null: another program has it
    public static void simulateFocus(Engine engine, WindowContext window) {
        engine.contexts().simulateFocus(window);
    }
}
