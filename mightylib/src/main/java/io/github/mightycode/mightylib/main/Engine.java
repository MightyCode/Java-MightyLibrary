package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.achievements.internal.AchievementsAccess;
import io.github.mightycode.mightylib.console.internal.CommandEcho;
import io.github.mightycode.mightylib.console.IConsoleService;
import io.github.mightycode.mightylib.console.internal.ConsoleLog;
import io.github.mightycode.mightylib.console.internal.LogCapture;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.internal.GraphicsAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.EBatch2DMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.Batches2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.SharedGeometryBuffers;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGradientTable;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGSharedGeometrySender;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureAtlas;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTextureCache;
import io.github.mightycode.mightylib.graphics.color.IColorService;
import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.graphics.text.internal.TextAccess;
import io.github.mightycode.mightylib.integrations.links.ILinkService;
import io.github.mightycode.mightylib.main.internal.BuildVersions;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.internal.SeenFiles;
import io.github.mightycode.mightylib.main.monitors.IMonitorSelector;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.MonitorSelectors;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.utils.EngineStats;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.internal.OptionsAccess;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.internal.EngineRandom;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.LifecycleHooks;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.replay.Replays;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import io.github.mightycode.mightylib.resources.config.ConfigDataLoader;
import io.github.mightycode.mightylib.resources.internal.ResourcesAccess;
import io.github.mightycode.mightylib.resources.source.FilteredSource;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.resources.texture.TextureUploader;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.scenes.internal.ScenesAccess;
import io.github.mightycode.mightylib.scenes.screen.ScreenRegistry;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.RunningService;
import io.github.mightycode.mightylib.services.ServiceKey;
import io.github.mightycode.mightylib.services.ServiceSet;
import io.github.mightycode.mightylib.services.ServiceWrapping;
import io.github.mightycode.mightylib.sounds.OpenALSoundDevice;
import io.github.mightycode.mightylib.sounds.internal.SoundAccess;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.tweaks.internal.TweaksAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.EngineLog;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.LogAccess;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import io.github.mightycode.mightylib.utils.internal.ProblemFile;
import io.github.mightycode.mightylib.utils.internal.ProblemLog;
import io.github.mightycode.mightylib.utils.internal.ThreadValue;
import io.github.mightycode.mightylib.utils.enginecommand.BaseCommand;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugHttpServer;
import io.github.mightycode.mightylib.utils.enginecommand.internal.DebugServer;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.joml.Vector2i;
import org.json.JSONObject;
import org.lwjgl.Version;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11C.*;
import static org.lwjgl.opengl.GL20.GL_SHADING_LANGUAGE_VERSION;

/**
 * The services shared by everything the engine shows: resources, GL elements, shaders, sounds, and the contexts
 * (a scene and its windows). Created and driven by MainLoop; a process may run several: the engines with windows share
 * GLFW and its thread (MainLoop.launch adds one to the loop of that thread), each has its own sound context.
 * Code that runs for a view reaches it by Views.engine(); the engine is itself the view of the code that runs
 * outside any scene (start, commands, loading), with the main window.
 */
public final class Engine implements IView {
    private final EngineConfig config;

    private final ContextManager contexts = new ContextManager(this);
    // What the plugins registered (the engine first), frozen; null before setup
    private Registrations registrations;
    // The sources of the files of the resources, built once the registry is frozen; null before
    private ResourceSources resourceSources;
    private Resources resources;
    // The icons of the project (EngineConfig.setIconName), loaded before the main window; empty without any
    private Icon[] projectIcons = {};
    // The folder and the files of the player, created by the setup; null before
    // Volatile: awaited by the thread that ends the JVM (awaitPlayerData)
    private volatile PlayerData playerData;
    // The longest wait for the operations of the player data at the shutdown (tests: shorter, set by the kit before
    // the start, maybe from another thread than the engine's)
    private volatile long playerDataShutdownMilliseconds = 30_000;
    private GLResources glResources;
    private ISceneManager sceneManager;
    private Commands commands;
    // The services registered by the plugins, created by setup; null before
    private ServiceSet services;
    // The OpenAL devices opened for this engine and not ended yet, by opening
    private final List<OpenALSoundDevice> openALDevices = new ArrayList<>();
    // The first of them (null for none), the one of the sound service: its context is current on the thread while the
    // engine is activated
    private OpenALSoundDevice openAL;
    private static final String SILENT_OUTPUT = "silent";
    // Where the sounds go (openal, silent, other), null without sound service; read from any thread (describe)
    private volatile String soundOutput;
    private DebugServer debugServer;
    // The HTTP debug server, started by the command web (main thread), null until then
    private volatile DebugHttpServer webServer;
    // Program output and commands: null without console nor debug mode
    private ConsoleLog consoleLog;
    // Its console log receives the standard streams of the process (one engine at a time)
    private boolean capturesStandardStreams;
    // The messages of the Logger channel in the console log, with their level (LogCapture leaves them out)
    private final ILogListener consoleLogListener = entry -> {
        ConsoleLog log = consoleLog;
        if (log != null)
            log.addLog(entry);
    };

    // Uses GLFW of the process (GlfwProcess), from loadLibraries to the shutdown
    private boolean glfwStarted;
    // Started without window nor GL (setupHeadless); read from any thread (exit --all, describe)
    private volatile boolean headless;
    // Refresh rate of the screen of the main window, read by the loop (EngineConfig.SCREEN_RATE), 0 when unknown
    private int screenRate;
    // Run by the test kit: silent sound, neither standard input nor debug server (setUnderTest, before the start,
    // like hiddenWindows)
    private volatile boolean underTest;
    private volatile boolean strictUnderTest;
    // Where the engine is (command engines): setup, running, stopping
    private volatile String lifecycleState = "created";
    // Test kit, set before the start: the windows are created hidden, the real keyboard, mouse and gamepads ignored
    private volatile boolean hiddenWindows;
    private volatile boolean realDevicesIgnored;
    // A window that stops the engine was closed
    private boolean stopRequested;

    // The time exists with the engine (the test kit sets its clock before the setup); the setup sets its tick from the
    // configuration, then restarts it at its end
    private final GameTime time = MainUtilsAccess.time().create(System::nanoTime, 1f / 60f);

    Engine(EngineConfig config) {
        this.config = config;
        workers = new Workers(this, config.getMaxThreads());
        svgGeometries = new SVGGeometryCache(workers.executor(), mainThread.executor());
        svgGeometries.setBudget(config.getSVGGeometryBudget());
        svgTextures = new SVGTextureCache(svgGeometries);
        svgTextures.setBudget(config.getSVGTextureBudget());
        svgTextures.setRasterBudget(config.getSVGTextureRasterBudget());
    }

    /** The time of this engine: duration of its last tick and of a tick. Read on its thread. */
    public GameTime time() { return time; }

    // Created by the setup, before the plugins and the services; null before
    private RandomStreams random;

    /**
     * The random draws of this engine: {@code random().game()} for the rules of the game, other streams for what must
     * not change them. Shared by its windows. Main thread; null before the start.
     */
    public RandomStreams random() { return random; }

    // The seed is always in the log: a run is replayed by giving it back
    private RandomStreams createRandom() {
        OptionalLong option = config.randomSeedOption();
        String property = System.getProperty(EngineConfig.RANDOM_SEED_PROPERTY);
        if (property != null && option.isEmpty())
            Logger.Warn(Logger.CATEGORY_CONFIG, EngineConfig.RANDOM_SEED_PROPERTY + " : not a number ->" + property
                    + "<-, ignored");
        OptionalLong asked = option.isPresent() ? option : config.getRandomSeed();
        long seed = asked.isPresent() ? asked.getAsLong() : EngineRandom.DrawSeed();
        String origin = option.isPresent() ? EngineConfig.RANDOM_SEED_PROPERTY
                : asked.isPresent() ? "configuration" : "drawn at the start";
        Logger.Info(Logger.CATEGORY_ENGINE, "Random seed : " + seed + " (" + origin + ")");
        return new RandomStreams(seed);
    }

    // The counters and timings of this engine
    private final EngineStats stats = MainUtilsAccess.stats().create();

    /** The rendering counters and timings of this engine (last full second). Main thread. */
    public EngineStats stats() { return stats; }

    // The texts drawn by this engine
    private final DrawnTexts drawnTexts = TextAccess.drawnTexts().create();

    /** The texts drawn during the last complete frame of this engine (command gl text). Main thread. */
    public DrawnTexts drawnTexts() { return drawnTexts; }

    // The thresholds of the log of this engine; the configuration is applied by the setup
    private final EngineLog log = LogAccess.createEngineLog();

    /**
     * The state of the log for this engine: thresholds, global and by category, and GL error check, used by the
     * messages sent on its threads. Any thread.
     */
    public EngineLog log() { return log; }

    // The queue of the main thread of this engine; its thread is set by the setup
    private final MainThread mainThread = new MainThread();
    // Counted among the running engines of the process, from the start of the setup to the end of the shutdown
    private boolean running;
    // Unique among the running engines, given by the process at the start of the setup; null before
    private volatile String name;

    /**
     * The name of this engine in the logs and the command engines: the one of {@link EngineConfig#getName()}, with a
     * suffix {@code #2}, {@code #3}... when another running engine had it at the start of this one. Given at the start
     * of the setup and kept after the shutdown; before the start, the name asked by the configuration.
     */
    public String name() {
        String given = name;
        return given != null ? given : config.getName();
    }

    // By the process, at the start of the setup
    void setName(String name) {
        this.name = name;
    }

    /** The main thread of this engine: the thread of its setup and its loop, and the queue of the tasks posted to it. */
    public MainThread mainThread() { return mainThread; }

    // The worker tasks of this engine, on the pool of the process; its quota is set by the setup
    private final Workers workers;

    /** The worker tasks of this engine: at most EngineConfig.getMaxThreads at once, this engine bound to their thread. */
    public Workers workers() { return workers; }

    // The geometries of the SVG files drawn by this engine, built on its workers; closed at its shutdown
    private final SVGGeometryCache svgGeometries;

    // Main thread
    SVGGeometryCache svgGeometries() { return svgGeometries; }

    // The images of the SVG files drawn into textures by this engine, made at the start of each rendering; closed at
    // its shutdown
    private final SVGTextureCache svgTextures;

    // Main thread
    SVGTextureCache svgTextures() { return svgTextures; }

    // The shared geometry of the 2D batch, kept for the statistics of each frame; null without OpenGL (main thread)
    private SharedGeometryBuffers sharedGeometryBuffers;

    SharedGeometryBuffers sharedGeometryBuffers() { return sharedGeometryBuffers; }

    // The frames the GPU has not finished, at most FramesInFlight.MAX_FRAMES (main thread)
    private final FramesInFlight framesInFlight = new FramesInFlight();

    int framesInFlight() { return framesInFlight.pending(); }

    // Objects of other packages kept for the life of the engine, one per type (MainAccess.attachment)
    private final Map<Class<?>, Object> attachments = new ConcurrentHashMap<>();

    // ---- Engine of the thread ----

    // Read on the hot paths: without the ThreadLocal in the common case; two engines that alternate on their threads
    // go through the ThreadLocal, still right
    private static final ThreadValue<Engine> CURRENT = new ThreadValue<>();

    /**
     * Restores the engine bound before it when closed, on the thread that entered it. Package-private: only the engine
     * binds a thread (its steps, its worker tasks).
     */
    static final class ThreadBinding implements AutoCloseable {
        private final Engine previous;

        private ThreadBinding(Engine previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            CURRENT.set(previous);
        }
    }

    // Binds the engine to the current thread until the binding is closed (try-with-resources)
    static ThreadBinding bind(Engine engine) {
        return new ThreadBinding(CURRENT.swap(engine));
    }

    /*
     * The engine is the one of the current thread and its view until closed, the previous ones restored: around each
     * step of this engine (setup, tick, frame, shutdown) and each GLFW callback of its windows, on a thread that may run
     * several engines. Its OpenAL context becomes the one of the thread (OpenALSoundDevice). The GL context is not part
     * of it: each step binds the window it works in.
     */
    static final class Activation implements AutoCloseable {
        private final ThreadBinding binding;
        private final Views.Scope scope;
        // The OpenAL device of the thread before (its context restored), null for none
        private final OpenALSoundDevice previousSound;

        private Activation(Engine engine) {
            ThreadBinding bound = bind(engine);
            Views.Scope entered = null;
            try {
                entered = Views.enter(engine);
                previousSound = SoundAccess.openAL().enter(engine.openAL);
            } catch (RuntimeException | Error e) {
                // Nothing stays entered: the thread keeps the engine and the view it had
                if (entered != null)
                    entered.close();
                bound.close();
                throw e;
            }
            binding = bound;
            scope = entered;
        }

        @Override
        public void close() {
            SoundAccess.openAL().restore(previousSound);
            scope.close();
            binding.close();
        }
    }

    // Activates this engine on the current thread until the activation is closed (try-with-resources)
    Activation activate() {
        return new Activation(this);
    }

    // The task with the engine activated, or as is without engine
    static void RunActivated(Engine engine, Runnable task) {
        if (engine == null) {
            task.run();
            return;
        }
        try (Activation ignored = engine.activate()) {
            task.run();
        }
    }

    /**
     * The engine of the current thread: during each step of an engine on its main thread (setup, tick, frame, shutdown,
     * the callbacks of its windows: scenes, commands, MainThread tasks), in its worker tasks, and from the start to the
     * close of an engine of the test kit.
     * @throws IllegalStateException elsewhere (a thread of the game, between two steps of the loop, before the start or
     * after the shutdown): give the engine explicitly there
     */
    public static Engine current() {
        Engine engine = currentOrNull();
        if (engine == null)
            throw new IllegalStateException("No engine on this thread (" + Thread.currentThread().getName()
                    + "): this code must run on the thread of an engine (its main thread, inside a scene, a command "
                    + "or a MainThread task), or be given the engine explicitly");

        return engine;
    }

    /** The engine of the current thread (see {@link #current()}), or null: for the code that only passes it along. */
    public static Engine currentOrNull() {
        return CURRENT.getOrNull();
    }

    public EngineConfig config() { return config; }

    /**
     * The version of the game, from its pom or from {@link EngineConfig#setProjectVersion}; never null, see
     * {@link ProjectVersion#isKnown}. Readable from any thread.
     */
    public ProjectVersion projectVersion() { return config.getProjectVersion(); }

    public ContextManager contexts() { return contexts; }

    public Resources resources() { return resources; }
    // The data of the player (saves, screenshots, configurations): its folder and its files (null before the start)
    public PlayerData playerData() { return playerData; }

    // The slots of the saves and the save played, created by the setup; null before
    private GameSaves saves;

    /** The slots of the saves of the player and the save played, kept from a scene to the next (null before the start). */
    public GameSaves saves() { return saves; }

    // Created by the setup; null before
    private Replays replays;
    // The engine stops in the scene of a replay
    private boolean replayedAtExit;

    /**
     * The replays: the scene in progress recorded as it is played, in debug mode, and played again identically (null
     * before the start).
     */
    public Replays replays() { return replays; }

    // It failed (setup, uncaught exception of a step): what the game holds may be half changed, it is not saved
    private boolean failed;

    // By the loop, before the shutdown
    void setFailed() {
        failed = true;
        // Null: the start failed before them
        if (saves != null)
            SavesAccess.saves().fail(saves);
    }

    // Before each write of the save played: the scenes, then the plugins, which see what the scenes put in it
    private void completeSave(GameSave save) {
        for (Context context : contexts.getContexts()) {
            ISceneManager manager = context.getSceneManager();
            Scene scene = manager == null ? null : manager.getCurrentScene();
            if (scene != null && !replayedAtExit)
                ScenesAccess.state().saving(scene, save);
        }
        lifecycle().saving(save);
    }

    // Tests: a shorter wait for the player data at the shutdown
    void setPlayerDataShutdownWait(long milliseconds) { playerDataShutdownMilliseconds = milliseconds; }
    // What the plugins registered, frozen (null before the start)
    public Registrations registrations() { return registrations; }
    // The actions and axes declared by the plugins (null before the start)
    public InputRegistry inputRegistry() { return registrations != null ? registrations.inputs() : null; }
    // The hooks of the plugins on the life of the engine (none before the registration), called by the engine
    public LifecycleHooks lifecycle() { return registrations != null ? registrations.lifecycle() : NO_HOOKS; }
    private static final LifecycleHooks NO_HOOKS = new LifecycleHooks();
    // The scenes registered by the plugins, by name (an IllegalStateException before the start)
    public SceneRegistry scenes() {
        if (registrations == null)
            throw new IllegalStateException("No scene registry: the engine is not started");

        return registrations.scenes();
    }

    /**
     * The screens registered by the plugins, by name.
     * @throws IllegalStateException before the start
     */
    public ScreenRegistry screens() {
        if (registrations == null)
            throw new IllegalStateException("No screen registry: the engine is not started");

        return registrations.screens();
    }

    // The values of the options of the player (null before the start)
    private volatile EngineOptions options;
    // What the player unlocked and counted (null before the start)
    private EngineAchievements achievements;
    // The display options of the player on the main window (null before the start, or EngineConfig.setPlayerDisplay)
    private PlayerDisplay playerDisplay;

    /**
     * The achievements of the player and what they count, kept from one run to the next whatever the save played. Main
     * thread.
     * @throws IllegalStateException before the start of the engine
     */
    public EngineAchievements achievements() {
        if (achievements == null)
            throw new IllegalStateException("No achievements: the engine is not started");
        return achievements;
    }

    /**
     * The options of the player, with the values kept from the last run: read before the window is open.
     * @throws IllegalStateException before the start
     */
    public EngineOptions options() {
        EngineOptions current = options;
        if (current == null)
            throw new IllegalStateException("No options: the engine is not started");

        return current;
    }

    // The inputs the player chose for the actions (null before the start)
    private volatile Controls controls;

    /**
     * The inputs the player chooses for the actions the plugins open to them, with those kept from the last run: they
     * exist before the window. Main thread.
     * @throws IllegalStateException before the start
     */
    public Controls controls() {
        Controls current = controls;
        if (current == null)
            throw new IllegalStateException("No controls: the engine is not started");

        return current;
    }

    public GLResources glResources() { return glResources; }

    // The debug drawings of the views: the switch (EngineConfig.setDebugDraw at the start), the drawings of each view
    private DebugDraws debugDraws;

    public DebugDraws debugDraws() {
        if (debugDraws == null)
            debugDraws = new DebugDraws(config.isDebugDraw());
        return debugDraws;
    }

    /** How the 2D draws are sent now: EngineConfig.setBatch2DMode at the start, then setBatch2DMode. */
    public EBatch2DMode batch2DMode() {
        return glResources == null ? config.getBatch2DMode() : Batches2D.of(this).mode();
    }

    /**
     * Changes how the 2D draws are sent, at once (the draws waiting are sent first). Main thread.
     * @throws IllegalStateException without window (nothing is drawn)
     */
    public void setBatch2DMode(EBatch2DMode mode) {
        if (glResources == null)
            throw new IllegalStateException("No 2D batch without window");
        Batches2D.of(this).setMode(mode);
    }

    /**
     * The batched 2D draws outside the view are culled: EngineConfig.setViewCulling2D at the start, then
     * setViewCulling2D.
     */
    public boolean isViewCulling2D() {
        return glResources == null ? config.isViewCulling2D() : Batches2D.of(this).viewCulling();
    }

    /**
     * Culls the batched 2D draws outside the view or not, from the next draw. Main thread.
     * @throws IllegalStateException without window (nothing is drawn)
     */
    public void setViewCulling2D(boolean viewCulling) {
        if (glResources == null)
            throw new IllegalStateException("No 2D batch without window");
        Batches2D.of(this).setViewCulling(viewCulling);
    }

    // The shaders: declarations and prelude of their sources (service mightylib:shaders)
    public IShaderService shaders() { return service(EngineServices.SHADERS); }
    public IColorService colors() { return service(EngineServices.COLORS); }

    // The sound (service mightylib:sound)
    public ISoundService sound() { return service(EngineServices.SOUND); }

    // The music (service mightylib:music)
    public IMusicService music() { return service(EngineServices.MUSIC); }

    // The scripts (service mightylib:scripting)
    public IScriptService scripting() { return service(EngineServices.SCRIPTING); }

    // The web pages opened for the player (service mightylib:links)
    public ILinkService links() { return service(EngineServices.LINKS); }

    // The scenes of the main context
    public ISceneManager sceneManager() { return sceneManager; }

    // The commands of the engine, the game and the views, created by setup
    public Commands commands() { return commands; }

    // The in-game console (service mightylib:console), null without access to the commands
    // (EngineConfig.setCommandAccess)
    public IConsoleService console() {
        return hasService(EngineServices.CONSOLE) ? service(EngineServices.CONSOLE) : null;
    }

    // What the console shows: program output and commands of every source; null without console nor debug mode
    ConsoleLog consoleLog() { return consoleLog; }

    // The problems of the Logger channel received from the start to the shutdown (command problems)
    private final ProblemLog problems = new ProblemLog();
    // The same problems written in the file of a tool (tools/scenario.py), shutdown included
    private final ProblemFile problemFile = new ProblemFile();
    // The log of the session in the folder of the player, from the creation of the player data to the very end of the
    // shutdown; null without log file
    private LogFile logFile;

    ProblemLog problems() { return problems; }

    LogFile logFile() { return logFile; }

    // The other packages of the engine reach them through MainAccess
    static {
        MainAccess.setEngine(new Access());
    }

    private static final class Access implements MainAccess.IEngineAccess {
        @Override
        public ConsoleLog consoleLog(Engine engine) { return engine.consoleLog(); }

        @Override
        public ProblemLog problems(Engine engine) { return engine.problems(); }

        @Override
        public LogFile logFile(Engine engine) { return engine.logFile(); }

        @Override
        public boolean isDisplayOption(Option<?> option) { return PlayerDisplay.OPTIONS.contains(option); }

        @Override
        public boolean isRealDevicesIgnored(Engine engine) { return engine.realDevicesIgnored; }

        @Override
        public void runActivated(Engine engine, Runnable task) { RunActivated(engine, task); }

        @Override
        public List<Engine> engines() { return EngineProcess.engines(); }

        @Override
        public Engine[] runningEngines() { return EngineProcess.runningEnginesArray(); }

        @Override
        public JSONObject describe(Engine engine) { return engine.describe(); }

        @Override
        public void soundDeviceOpened(Engine engine, OpenALSoundDevice device) {
            engine.openALDevices.add(device);
            engine.openAL = engine.openALDevices.get(0);
        }

        @Override
        public void soundDeviceClosed(Engine engine, OpenALSoundDevice device) {
            engine.openALDevices.remove(device);
            engine.openAL = engine.openALDevices.isEmpty() ? null : engine.openALDevices.get(0);
        }

        @Override
        public boolean isUnderTest(Engine engine) { return engine.underTest; }

        @Override
        public boolean claimDiscord(Engine engine) { return EngineProcess.claimDiscord(engine); }

        @Override
        public DebugHttpServer webServer(Engine engine) { return engine.webServer; }

        @Override
        public DebugHttpServer startWebServer(Engine engine) { return engine.startWebServer(); }

        @Override
        public boolean stopWebServer(Engine engine) { return engine.stopWebServer(); }

        @Override
        public SVGGeometryCache svgGeometries(Engine engine) { return engine.svgGeometries; }

        @Override
        public SVGTextureCache svgTextures(Engine engine) { return engine.svgTextures; }

        @Override
        public <T> T attachment(Engine engine, Class<T> type, Supplier<? extends T> factory) {
            // Read first: the lambda of computeIfAbsent is allocated at each call (attachments read at each frame)
            Object attached = engine.attachments.get(type);
            if (attached != null)
                return type.cast(attached);
            return type.cast(engine.attachments.computeIfAbsent(type, key -> factory.get()));
        }

        @Override
        public List<String> displayChoices(Engine engine, MainAccess.EDisplayChoices choices,
                                           IOptionValues values) {
            return engine.playerDisplay == null ? List.of() : engine.playerDisplay.choices(choices, values);
        }

        @Override
        public Runnable subscribeGamepadConnections(Engine engine, MainAccess.IGamepadConnectionListener listener) {
            return GlfwProcess.PROCESS.gamepads().subscribe(engine, listener);
        }

        @Override
        public Runnable subscribeSdlGamepads(Engine engine, MainAccess.ISdlGamepadListener listener) {
            return SdlProcess.PROCESS.subscribe(engine, listener);
        }

        @Override
        public boolean hasFocusedWindow(Engine engine) {
            return engine.contexts.hasFocusedWindow();
        }

        @Override
        public void pumpSdlGamepads() {
            SdlProcess.PROCESS.pump();
        }

        @Override
        public void runBound(Engine engine, Runnable task) {
            try (ThreadBinding ignored = bind(engine)) {
                task.run();
            }
        }
    }

    /**
     * The service of this key, as its contract.
     * @throws IllegalArgumentException if no service has this key: test an optional one with hasService
     */
    public <T extends IEngineService> T service(ServiceKey<T> key) {
        if (services == null)
            throw new IllegalArgumentException("No service " + key + ": the engine is not started");
        return services.get(key);
    }

    public boolean hasService(ServiceKey<?> key) {
        return services != null && services.has(key);
    }

    // The services created, in their order of creation (empty before the start)
    public List<RunningService> services() {
        return services == null ? Collections.emptyList() : services.running();
    }

    // ---- IView: the code outside any scene runs for the main window, without cameras ----

    @Override
    public Engine engine() { return this; }

    @Override
    public WindowContext context() { return contexts.getMainWindow(); }

    /** Those of the main window; without window, those of the engine (simulated actions and axes only). */
    @Override
    public IInputManager inputs() {
        WindowContext main = contexts.getMainWindow();
        return main != null ? main.getInputManager() : contexts.headlessInputs();
    }

    @Override
    public Camera2D camera2D() {
        throw new IllegalStateException("The engine has no camera: create it from a scene");
    }

    @Override
    public Camera3D camera3D() {
        throw new IllegalStateException("The engine has no camera: create it from a scene");
    }

    // ---- Start ----

    // Null without display options (EngineConfig.setPlayerDisplay)
    PlayerDisplay playerDisplay() { return playerDisplay; }

    // GLFW of the process: initialized by the first engine with windows, on the GLFW thread only
    private int loadLibraries() {
        try {
            if (!GlfwProcess.PROCESS.acquire(this)) {
                Logger.Error(Logger.CATEGORY_ENGINE, "GLFW fail to initialize");
                return -1;
            }
        } catch (IllegalStateException e) {
            Logger.Error(Logger.CATEGORY_ENGINE, e.getMessage());
            return -1;
        }

        glfwStarted = true;
        return 0;
    }

    // Decide the screen of the window before its creation: system property, else the selector of the project
    private MonitorInfo chooseMonitor() {
        List<MonitorInfo> monitors = contexts.screens().connected();
        StringBuilder list = new StringBuilder("Monitors :");
        for (MonitorInfo monitor : monitors)
            list.append("\n  ").append(monitor);
        Logger.Info(Logger.CATEGORY_ENGINE, list.toString());

        String property = System.getProperty(MonitorSelectors.PROPERTY);
        IMonitorSelector selector = property != null && !property.trim().isEmpty()
                ? MonitorSelectors.FromText(property) : config.getMonitorSelector();

        MonitorInfo chosen = selector == null ? null : selector.select(monitors);
        if (chosen == null)
            Logger.Info(Logger.CATEGORY_ENGINE, "Window on the primary monitor"
                    + (property != null ? " (no monitor matches " + property + ")" : ""));
        else
            Logger.Info(Logger.CATEGORY_ENGINE, "Window on monitor " + chosen.getIndex() + " : " + chosen.getName());

        return chosen;
    }

    // Return ListError.NO_ERROR, or the error that prevents the engine from starting. Run with the engine activated
    int setup() {
        lifecycleState = "setup";
        try (Activation ignored = activate()) {
            int status = setupWindowed();
            if (status == ListError.NO_ERROR)
                lifecycleState = "running";
            return status;
        }
    }

    private int setupWindowed() {
        int status = setupCore(null);
        if (status != ListError.NO_ERROR)
            return status;

        status = setupWindow();
        if (status == ListError.NO_ERROR)
            startTime();
        return status;
    }

    // The time runs from the end of the setup: the first tick does not last the whole start (window, plugins, loading)
    private void startTime() {
        MainUtilsAccess.time().restart(time);
    }

    /**
     * The engine without window nor GL (test kit, later a dedicated server): the core, then the loading of the
     * resources, whose GL elements go to the given sink. No scene manager, no console, no debug server; inputs
     * without device (inputs()), reached by the simulated actions and axes only.
     */
    int setupHeadless(IGLElementSink sink) {
        if (sink == null)
            throw new IllegalArgumentException("A headless engine needs a sink for the GL elements");

        lifecycleState = "setup";
        try (Activation ignored = activate()) {
            int status = setupCore(sink);
            if (status != ListError.NO_ERROR)
                return status;

            contexts.createHeadlessInputs();

            loadResources();
            startTime();
            lifecycleState = "running";
            return ListError.NO_ERROR;
        }
    }

    /**
     * Whether this engine runs without window nor OpenGL (tests, servers): it has no scene manager nor GL resources,
     * and its owner stops it. Readable from any thread.
     */
    public boolean isHeadless() { return headless; }

    // Reads again the refresh rate of the screen of the main window (main thread), 0 without window
    void readScreenRate() {
        WindowContext main = headless ? null : contexts().getMainWindow();
        screenRate = main == null ? 0 : Monitors.RefreshRateOfWindow(main.getWindow().getInfo().getWindowId());
    }

    int screenRate() { return screenRate; }

    // Before the setup, by the test kit: silent sound, neither standard input nor debug server; strict or lenient
    // resources whatever the mode
    void setUnderTest(boolean strictResources) {
        underTest = true;
        strictUnderTest = strictResources;
    }

    // Test kit: the windows of this engine are created and drawn, never shown
    void setHiddenWindows(boolean hidden) {
        hiddenWindows = hidden;
    }

    boolean isHiddenWindows() {
        return hiddenWindows;
    }

    // Test kit: only the simulated inputs reach this engine, whatever the person at the machine does
    void setRealDevicesIgnored(boolean ignored) {
        realDevicesIgnored = ignored;
    }

    boolean isRealDevicesIgnored() { return realDevicesIgnored; }

    // A resource that fails stops the program: the configuration (debug mode only), or the choice of the test kit
    boolean isStrictResources() {
        return underTest ? strictUnderTest : config.isStrictResources();
    }

    /**
     * Everything that needs neither a window nor GL: threads, plugins, sources, resources (not loaded yet),
     * commands, services. A null sink: the window part follows and gives the GL resources as the sink.
     */
    private int setupCore(IGLElementSink headlessSink) {
        if (!running) {
            running = true;
            EngineProcess.engineStarted(this);
        }
        mainThread.setCurrent();
        headless = headlessSink != null;
        problems.install(log);
        // One engine of the process writes the file of the property: the first one that asks; null when not asked
        Engine problemFileWriter = null;
        if (!underTest && ProblemFile.isAsked()) {
            problemFileWriter = EngineProcess.claimProblemFile(this);
            if (problemFileWriter == this)
                problemFile.install(log);
        }
        // The thresholds of this engine; after the listeners of problems: reading the option -Dmightylib.logs.level
        // reports its invalid items
        log.resetLevels();
        log.setLevel(config.getLogLevel(underTest));
        for (Map.Entry<String, ELogLevel> category : config.getCategoryLogLevels().entrySet())
            log.setLevel(category.getKey(), category.getValue());
        // Under the thresholds of the game
        if (problemFileWriter != null && problemFileWriter != this)
            Logger.Info(Logger.CATEGORY_ENGINE, "The problem file is written by the engine " + problemFileWriter.name()
                    + ": no problem file for " + name());
        config.validate(!headless);
        workers.start(config.getMaxThreads());
        playerData = new PlayerData(Path.of(config.getPlayerDataFolder()), workers.executor());
        if (!EngineProcess.claimPlayerDataFolder(this, playerData.folder()))
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "The folder of the player " + playerData.folder() + " is used by "
                    + "another running engine: the writes of " + config.getProjectName() + " and of the other engine "
                    + "are not ordered");
        if (config.isLogFile(underTest)) {
            logFile = new LogFile(config.getLogFileCount(), config.getLogFileMaxBytes());
            logFile.install(log, playerData.folder());
        }
        log.setGLErrorCheck(config.isOpenGLErrorCheck());

        // Resolved once (the launch option is read and reported once). Without access, the player has no console:
        // only the game (api) and, in debug mode, the standard input and the debug server send commands.
        // A maximum of null closes the access for good: no console, the launch option is ignored
        ECommandLevel access = config.getCommandAccess();
        ECommandLevel maxAccess = config.getMaxCommandAccess();

        // From the first line: the console and the debug server clients see the whole output
        Engine streamsCapturer = this;
        if (access != null || config.getMode() == EEngineMode.DEBUG) {
            consoleLog = new ConsoleLog(config.getConsoleLogCapacity());
            // One console of the process receives the standard streams: the first one that asks; the others show the
            // messages of their engine only
            streamsCapturer = EngineProcess.claimStandardStreams(this);
            capturesStandardStreams = streamsCapturer == this;
            if (capturesStandardStreams)
                LogCapture.install(consoleLog);
            log.addListener(consoleLogListener);
        }

        Logger.Info(Logger.CATEGORY_ENGINE, header());
        Logger.Info(Logger.CATEGORY_ENGINE, "Start program" + (headless ? " without window." : "."));
        // After the header, which stays the first line of the log
        if (streamsCapturer != this)
            Logger.Info(Logger.CATEGORY_ENGINE, "The standard streams are captured by the console of the engine "
                    + streamsCapturer.name() + ": the console of " + name() + " shows the messages of its log only");
        String versionProblem = config.projectVersionProblem();
        if (versionProblem != null)
            Logger.Warn(Logger.CATEGORY_CONFIG, versionProblem);
        String engineVersionProblem = BuildVersions.Engine().problem();
        if (engineVersionProblem != null)
            Logger.Warn(Logger.CATEGORY_CONFIG, engineVersionProblem);
        Logger.Info(Logger.CATEGORY_PLAYER_DATA, "The folder of the player is " + playerData.folder());
        if (config.isPackaged() && config.getMode() == EEngineMode.DEBUG)
            Logger.Warn(Logger.CATEGORY_CONFIG, "This packaged game runs in debug mode: its player has the console and "
                    + "the debug server (EngineConfig.setMode(EEngineMode.RELEASE) before a release)");
        random = createRandom();
        // Debug mode: the values tweaked by a previous run are back before any scene reads them
        if (config.getMode() == EEngineMode.DEBUG)
            TweaksAccess.tweaks().openFile(this, playerData);

        // Before the window: a mistake of a plugin stops the engine before anything is opened.
        // The console shows itself in the main window: none without window
        Logger.Info(Logger.CATEGORY_ENGINE, "Register the plugins.");
        try {
            registrations = EngineRegistry.Collect(new EnginePlugin(config,
                    () -> hasService(EngineServices.SHADERS) ? shaders() : null,
                    () -> hasService(EngineServices.SCRIPTING) ? scripting() : null, playerData,
                    access != null && !headless),
                    config.getPlugins());
        } catch (RuntimeException e) {
            Logger.LogException("The registration of the plugins failed", e);
            return ListError.PLUGIN_REGISTRATION_FAIL;
        }
        // What they declare is needed to read a save
        saves = SavesAccess.saves().create(playerData, registrations.saves(), projectVersion(),
                workers.executor(), this::completeSave);
        replays = ReplaysAccess.replays().create(this, !headless && config.isReplayRecording(underTest));
        // Before the window and the services, which may read them
        // The runs of the test kit and the reproducible ones start from the display of the project
        boolean displayForgotten = underTest || config.isPlayerDisplayForgotten();
        options = OptionsAccess.options().create(this, registrations.options(), registrations.optionOrder(),
                registrations.optionPages(), playerData, isStrictResources(),
                displayForgotten ? PlayerDisplay.OPTIONS : List.of());
        achievements = AchievementsAccess.achievements().create(this, registrations.achievements(),
                registrations.counters(), registrations.unlockListeners(), playerData, isStrictResources());
        playerDisplay = config.isPlayerDisplay() ? new PlayerDisplay(this, displayForgotten) : null;
        // Before the shaders and the resources, which read their files in it
        try {
            // The player's configurations (configs/ of its data folder) win over every other source
            resourceSources = registrations.resourceSources(new FolderSource(config.getResourcesFolder()),
                    new FilteredSource(new FolderSource(config.getPlayerDataFolder()), ConfigDataLoader.FOLDER));
        } catch (RuntimeException e) {
            Logger.LogException("The sources of the resources can't be stacked", e);
            return ListError.PLUGIN_REGISTRATION_FAIL;
        }
        contexts.setResourceSources(resourceSources);
        Logger.Info(Logger.CATEGORY_RESOURCES, "Resource sources : " + resourceSources.sources().stream()
                .map(IResourceSource::name).collect(Collectors.joining(" < ")));
        // Before the windows, which bind them: an update of the game may have taken an input the player chose
        controls = InputsAccess.controls().create(registrations.inputs(), options);
        contexts.setInputRegistry(registrations.inputs());
        contexts.setControls(controls);
        contexts.setInputManagerFactory(registrations.inputManagerFactory());
        registrations.lifecycle().setStrict(isStrictResources());

        MainUtilsAccess.time().setFixedDeltaTime(time, 1f / config.getTps());
        MainUtilsAccess.time().setMaxGameDelta(time, config.getMaxGameDelta());

        Logger.Info(Logger.CATEGORY_RESOURCES, "Create Resources");
        resources = new Resources(config.getResourcesLoadingMethod(), Math.max(1, config.getMaxThreads()),
                resourceSources, registrations.loaders(), registrations.readers());
        resources.setStrict(isStrictResources());
        resources.setMapResourceProperties(registrations.mapResources());
        if (isStrictResources())
            Logger.Info(Logger.CATEGORY_RESOURCES, "Strict resources: a resource that fails stops the program");

        if (config.getWatchResources() != null) {
            resources.watcher().configure(config.getWatchResources(), config.getWatchResourcesInterval());
            resources.watcher().watchAll();
        }

        // The batches send the GL elements of their data (textures) during the loading
        if (headless)
            ResourcesAccess.resources().setGLElementSink(resources, headlessSink);

        // Before the scenes and the game: they add their commands to it
        if (maxAccess == null && System.getProperty(EngineConfig.COMMAND_ACCESS_PROPERTY) != null)
            Logger.Info(Logger.CATEGORY_CONFIG, EngineConfig.COMMAND_ACCESS_PROPERTY + " ignored: this game has no command access");

        commands = new Commands(maxAccess == null ? ECommandLevel.USER : maxAccess,
                access == null ? ECommandLevel.USER : access);
        // Each plugin owns its commands (the engine its general ones), fixed for the whole run
        for (String plugin : registrations.plugins()) {
            CommandOwner owner = CommandOwner.Plugin(plugin);
            for (BaseCommand command : registrations.commands(plugin))
                commands.register(command, owner);
        }
        commands.freezePluginCommands();
        // Without window, there is no view to choose among: the commands run for the engine
        if (!headless)
            commands.setViewChooser(this::targetedView);
        if (consoleLog != null)
            commands.addListener(new CommandEcho(consoleLog));

        // After the resources and the commands, before the scenes: they can use the services
        Logger.Info(Logger.CATEGORY_ENGINE, "Create the services");
        services = new ServiceSet();
        if (underTest) {
            Logger.Info(Logger.CATEGORY_SOUND, "Run by the test kit: no sound device");
            services.override(EngineServices.SOUND, EnginePlugin.SilentSound());
            services.override(EngineServices.LINKS, EnginePlugin.UnopenedLinks());
        } else if (config.isSoundForcedSilent()) {
            Logger.Info(Logger.CATEGORY_SOUND, EngineConfig.SOUND_PROPERTY + "=silent: no sound device");
            services.override(EngineServices.SOUND, EnginePlugin.SilentSound());
        }
        if (config.isScriptingOff()) {
            Logger.Info(Logger.CATEGORY_SCRIPTS, EngineConfig.SCRIPTING_PROPERTY + "=off: no script runs");
            services.override(EngineServices.SCRIPTING, EnginePlugin.NoScripts(EngineConfig.SCRIPTING_PROPERTY + "=off"));
        }
        for (ServiceWrapping<?> wrapping : registrations.serviceWrappings())
            services.wrap(wrapping);
        if (!services.create(this, registrations.services()))
            return ListError.SERVICE_FAIL;
        // Before the resources are loaded: the sounds keep their samples in the sound service
        resources.setSoundBuffers(sound());
        resources.setSoundStreamSeconds(config.getSoundStreamSeconds());
        soundOutput = readSoundOutput();

        return ListError.NO_ERROR;
    }

    // Neither of the two: the output of a sound service of the game
    private String readSoundOutput() {
        if (sound().isSilent())
            return SILENT_OUTPUT;
        return openAL != null ? "openal" : "other";
    }

    // The window, GL and what shows the game: scene manager, loading, start scene, console, debug server
    private int setupWindow() {
        Logger.Info(Logger.CATEGORY_ENGINE, "Load libraries.");

        if (loadLibraries() == -1)
            return ListError.LIBRARIES_LOAD_FAIL;
        contexts.screens().start(this);

        Logger.Info(Logger.CATEGORY_ENGINE, "Create main context.");

        // The window opens as the player wants it: the first call of the effects of the options changes nothing
        DisplaySettings display = config.getDisplay().setMonitor(chooseMonitor());
        WindowConfig windowConfig = new WindowConfig(config.getProjectName())
                .setDisplay(playerDisplay == null ? display : playerDisplay.launch(display));
        // Null: the size of the window when it is created, as the project shows it
        Vector2i virtualSize = config.getVirtualSize();
        if (playerDisplay != null) {
            windowConfig.setPosition(playerDisplay.launchPosition()).setMaximized(playerDisplay.launchMaximized());
            // The scene does not depend on the mode nor on the size the player chose
            if (virtualSize == null) {
                MonitorInfo screen = display.getMonitor() != null ? display.getMonitor()
                        : WindowScreens.Primary(contexts.screens().connected());
                virtualSize = display.sizeOn(screen == null ? null : new Vector2i(screen.getWidth(), screen.getHeight()));
            }
        }
        if (virtualSize != null)
            windowConfig.setVirtualSize(virtualSize.x, virtualSize.y);

        // Before the window: it is shown with its icon, the other resources are loaded behind it
        if (!config.getIconNames().isEmpty())
            loadProjectIcons();

        // Checked before any GL call: there is no GL context without a window
        Context mainContext = contexts.createMainContext(this, windowConfig);
        if (mainContext == null)
            return ListError.WINDOW_CREATION_FAIL;

        Logger.Info(Logger.CATEGORY_GL, "LWJGL " + Version.getVersion() + ", GLFW " + glfwGetVersionString()
                + "\n  GL VENDOR    : " + glGetString(GL_VENDOR)
                + "\n  GL RENDERER  : " + glGetString(GL_RENDERER)
                + "\n  GL VERSION   : " + glGetString(GL_VERSION)
                + "\n  GLSL VERSION : " + glGetString(GL_SHADING_LANGUAGE_VERSION));

        // The batches send the GL elements of their data (textures) during the loading
        glResources = new GLResources(config.getMaxGLUploadMillisecondsPerFrame());
        GraphicsAccess.glResources().setStrict(glResources, isStrictResources());
        GraphicsAccess.glResources().setShareGroup(glResources, contexts::shareGroupOrNull);
        GraphicsAccess.glResources().setSceneLoading(glResources, () -> !isSceneRunning() || isAnySceneLoading());
        // The share group of the windows exists with the main window: its upload of the textures takes the mode
        TextureUploader.of(glResources).setMode(config.getTextureUpload());
        ResourcesAccess.resources().setGLElementSink(resources, GraphicsAccess.glResources().elementSink(glResources));
        // The buffers of the 2D batches of the main window, before any scene draws
        Batches2D.of(this).prepare();
        // The SVG gradient table holds as many rows as a texture of this GL allows; its textures exist from the start
        svgGeometries.gradientRows().setMaxRows(SVGGradientTable.MaxRows());
        SVGGradientTable.of(glResources).sync(svgGeometries.gradientRows());
        // The levels of the SVG files are sent to the shared geometry of the 2D batch once published
        svgGeometries.setSender(new SVGSharedGeometrySender(SharedGeometry2D.of(this)));
        // The SVG images drawn into textures are made in the pages of an atlas, in the main context
        svgTextures.setBackend(new SVGTextureAtlas(this, glResources, resources,
                svgGeometries.gradientRows()));
        sharedGeometryBuffers = SharedGeometryBuffers.of(glResources);

        Logger.Info(Logger.CATEGORY_SCENES, "Create the scene manager");
        sceneManager = registrations.sceneManagerFactory().create(this, mainContext, true, config.getLoadingScene());
        mainContext.setSceneManager(sceneManager);

        loadResources();
        // Unit 0 of the batched draws without texture, referenced until the end of the engine
        Batches2D.of(this).acquireWhiteTexture(glResources, resources);
        sceneManager.init(config.getStartScene().get(), new String[]{"start"});

        // The standard input and the debug server only exist in debug mode, never in a test
        if (config.getMode() == EEngineMode.DEBUG && !underTest) {
            // One engine of the process reads the standard input: the first one that asks. None in a packaged game: its
            // executable has no console, reading it fails
            if (config.isPackaged())
                Logger.Debug(Logger.CATEGORY_ENGINE, "Packaged game: the standard input is not read");
            else if (EngineProcess.claimStandardInput(this))
                commands.startConsole();
            else
                Logger.Info(Logger.CATEGORY_ENGINE, "The standard input is read by another engine: no command from it "
                        + "for " + config.getProjectName());

            int debugServerPort = config.getDebugServerPort();
            if (debugServerPort > 0 && !EngineProcess.claimDebugPort(this, debugServerPort)) {
                Logger.Warn(Logger.CATEGORY_ENGINE, "Debug port " + debugServerPort + " already used by another engine, "
                        + "no debug server for " + config.getProjectName());
            } else if (debugServerPort > 0) {
                debugServer = new DebugServer(commands, debugServerPort, consoleLog);
                if (!debugServer.start())
                    debugServer = null;
            }
        }

        return ListError.NO_ERROR;
    }

    // Held for good: the windows opened later have them too. An icon that failed to load (already reported) is left out
    private void loadProjectIcons() {
        List<Icon> loaded = new ArrayList<>();
        for (Icon icon : ResourcesAccess.resources().loadBeforeInit(resources, Icon.class, config.getIconNames(),
                "engine icon")) {
            if (icon.isLoaded())
                loaded.add(icon);
        }
        for (String name : config.getIconNames()) {
            if (!resources.isExistingResource(Icon.class, name))
                Logger.Warn(Logger.CATEGORY_CONFIG, "No icon " + name + " in the resources (" + name
                        + ".png in a folder icon): not on the windows");
        }
        projectIcons = loaded.toArray(new Icon[0]);
    }

    // The icons of the windows that have none of their own (EngineConfig.setIconName), empty without any
    Icon[] projectIcons() { return projectIcons; }

    // The effects of the options (the services and the scene manager exist), the dependencies of the resources, then
    // their loading, then the plugins are told the engine is started
    private void loadResources() {
        OptionsAccess.options().applyEffects(options);
        resources.init();
        resources.load();
        // An update of the game may have added an achievement whose goal is already reached
        AchievementsAccess.achievements().start(achievements);
        lifecycle().started();
    }

    // ---- Contexts and windows ----

    /**
     * Open another context while the engine runs: a window with its own scene, scene changes and loading screen,
     * sharing the resources. Closing its main window (or its scene asking to exit) closes only this context.
     * The scene is created with the new context as its view.
     *
     * @throws IllegalStateException when the window can't be created
     */
    public Context openContext(String name, WindowConfig windowConfig, Supplier<Scene> startScene) {
        if (sceneManager == null)
            throw new IllegalStateException("The engine is not started");

        GLContext previous = GLContext.currentOrNull();

        Context context = contexts.createContext(this, name, false, windowConfig);
        if (context == null)
            throw new IllegalStateException("The window of the context " + name + " can't be created");

        ISceneManager manager = registrations.sceneManagerFactory().create(this, context, false,
                config.getLoadingScene());
        context.setSceneManager(manager);

        try (Views.Scope ignored = Views.enter(context)) {
            context.getMainWindow().getWindow().bindWindow();
            Batches2D.of(this).prepare();
            manager.init(startScene.get(), new String[]{"start"});
        }

        if (previous != null && !previous.isDestroyed())
            previous.makeCurrent();
        else
            contexts.requireMainWindow().getWindow().bindWindow();
        return context;
    }


    // ---- Window targeted by the commands ----

    // Null: the main window of the main context
    private WindowContext commandWindow;

    /** The window the debug commands (input, screenshot, monitors, scene, camera...) work on. */
    public WindowContext commandWindow() {
        // A closed window gives the target back to the main window
        if (commandWindow != null && !isOpen(commandWindow))
            commandWindow = null;

        return commandWindow != null ? commandWindow : contexts.getMainWindow();
    }

    public Context commandContext() {
        return commandWindow().getContext();
    }

    private boolean isOpen(WindowContext window) {
        return window.getContext().getWindows().contains(window) && contexts.getContexts().contains(window.getContext());
    }

    /**
     * The window the command being run works on: the window of the view whose code ran it directly
     * (Commands.execute from a scene), else the one chosen by the "window" command (console, stdin, debug server).
     * The commands read their target here, not in commandWindow().
     */
    public WindowContext targetWindow() {
        WindowContext caller = commands.getCallerWindow();
        return caller != null && isOpen(caller) ? caller : commandWindow();
    }

    public Context targetContext() {
        return targetWindow().getContext();
    }

    // Null to come back to the main window
    public void setCommandWindow(WindowContext window) {
        commandWindow = window;
    }

    /**
     * Among views having the same command (a scene shown in two windows), the one of the targeted window, else the
     * one of its context; null if none or several.
     */
    private IView targetedView(List<IView> views) {
        WindowContext target = targetWindow();
        IView inContext = null;
        int inContextCount = 0;
        for (IView view : views) {
            WindowContext window = view.context();
            if (window == target)
                return view;
            if (window != null && window.getContext() == target.getContext()) {
                inContext = view;
                ++inContextCount;
            }
        }

        return inContextCount == 1 ? inContext : null;
    }

    /**
     * A window by its number, its title (case-insensitive), or the name of a context (its main window); null if none.
     */
    public WindowContext findWindow(String reference) {
        try {
            int id = Integer.parseInt(reference);
            for (Context context : contexts.getContexts()) {
                for (WindowContext window : context.getWindows()) {
                    if (window.getId() == id)
                        return window;
                }
            }

            return null;
        } catch (NumberFormatException ignored) {
            // Not a number: a title or a context
        }

        for (Context context : contexts.getContexts()) {
            for (WindowContext window : context.getWindows()) {
                if (window.getName().equalsIgnoreCase(reference))
                    return window;
            }
        }

        Context context = contexts.getContext(reference);
        return context == null ? null : context.getMainWindow();
    }

    // ---- Run by the loop ----

    boolean isStopRequested() { return stopRequested; }

    private boolean isSceneRunning() {
        for (Context context : contexts.getContexts()) {
            if (context.getSceneManager() != null && context.getSceneManager().getCurrentScene() != null)
                return true;
        }

        return false;
    }

    // A scene of any context is loading: the loading queues use the whole frame
    boolean isAnySceneLoading() {
        for (Context context : contexts.getContexts()) {
            if (context.getSceneManager() != null && context.getSceneManager().isCurrentSceneLoading())
                return true;
        }

        return false;
    }

    // The inputs of every window, then one tick of every context
    void update() {
        // First the inputs of this tick, from the events read since the previous one (and the simulated inputs given
        // meanwhile): a key read by the last frame acts in the next tick, not one tick later
        contexts.updateInputs();
        ReplaysAccess.replays().inputsRead(replays);

        // The delay of the options to confirm goes on whatever the pause, with or without a screen that shows it
        OptionsAccess.options().tick(options, time.realDeltaTime());
        AchievementsAccess.achievements().tick(achievements, time.realDeltaTime());

        // Before the services: neither the console nor the scenes see the Enter of Alt+Enter
        if (playerDisplay != null)
            playerDisplay.update();

        // Before the scenes: the console captures the inputs and runs what is typed in this tick
        services.update();

        for (Context context : contexts.getContexts())
            context.update();

        services.lateUpdate();
        // Started without any output, one came
        if (openAL != null && SILENT_OUTPUT.equals(soundOutput))
            soundOutput = readSoundOutput();

        for (Context context : contexts.getContexts())
            context.postUpdate();
    }

    // The events of the process are read (by this engine or another one of the GLFW thread): a window can be drawn
    // again from a callback
    boolean isPollingEvents() { return GlfwProcess.PROCESS.isReadingEvents(); }

    // The overlays of the services (the console on top) over the main window, once its scene is drawn
    void displayOverlays() {
        services.displayOverlays();
    }

    // Each window shows its view
    void displayWindows() {
        if (glResources != null)
            Batches2D.of(this).frameStarted();
        for (Context context : contexts.getContexts())
            context.displayWindows();

        long gpuNanos = -1;
        for (Context context : contexts.getContexts()) {
            long last = context.lastGpuNanos();
            if (last >= 0)
                gpuNanos = Math.max(0, gpuNanos) + last;
        }
        if (gpuNanos >= 0)
            MainUtilsAccess.stats().countFrameGpuNanos(stats, gpuNanos);
    }

    // What runs, on the first line of the log: the one asked first in a report of a bug
    private String header() {
        String engineVersion = BuildVersions.Engine().version();
        return Versioned(config.getProjectName(), projectVersion())
                + ", " + Versioned("MightyLibrary", engineVersion == null ? ProjectVersion.unknown()
                        : ProjectVersion.of(engineVersion))
                + ", Java " + System.getProperty("java.version") + ", " + System.getProperty("os.name");
    }

    private static String Versioned(String name, ProjectVersion version) {
        return name + (version.isKnown() ? " " + version.full() : " (version unknown)");
    }

    // What the command engines shows of this engine, read from any thread of the process
    JSONObject describe() {
        JSONObject json = new JSONObject();
        json.put("name", name());
        json.put("project", config.getProjectName());
        json.put("version", projectVersion().full());
        Thread thread = mainThread.thread();
        json.put("thread", thread == null ? JSONObject.NULL : thread.getName());
        json.put("state", lifecycleState);
        json.put("headless", headless);
        int windows = 0;
        for (Context context : contexts.getContexts())
            windows += context.getWindows().size();
        json.put("windows", windows);
        String output = soundOutput;
        json.put("sound", output == null ? JSONObject.NULL : output);
        DebugServer server = debugServer;
        json.put("debugPort", server == null ? JSONObject.NULL : server.getPort());
        DebugHttpServer web = webServer;
        json.put("webPort", web == null ? JSONObject.NULL : web.port());
        PlayerData data = playerData;
        json.put("playerData", data == null ? JSONObject.NULL : data.folder().toString());
        return json;
    }

    // Its main window is the current GL context of the thread (its share group), when it exists: at the start of each
    // step, another engine may have run on the thread before
    void bindMainWindow() {
        if (headless)
            return;
        WindowContext mainWindow = contexts.getMainWindow();
        if (mainWindow != null && mainWindow.getWindow().getInfo().isWindowCreated())
            mainWindow.getWindow().bindWindow();
    }

    // The buffers of all the windows are swapped, then the events of all of them are read
    void swapWindows() {
        for (Context context : contexts.getContexts())
            context.swapWindows();

        // The CPU never gets more than FramesInFlight.MAX_FRAMES frames ahead of the GPU (main context)
        WindowContext mainWindow = contexts.getMainWindow();
        if (mainWindow != null && mainWindow.getWindow().getInfo().isWindowCreated()) {
            mainWindow.getWindow().bindWindow();
            framesInFlight.frameSwapped(mainWindow.getWindow().getGLContext());
        }

        GlfwProcess.PROCESS.readEvents(GLFW::glfwPollEvents);

        if (contexts.processClosures())
            stopRequested = true;
    }

    // ---- HTTP debug server ----

    // Started at the first call (command web, main thread), the one already started after; debug mode only
    private DebugHttpServer startWebServer() {
        DebugHttpServer running = webServer;
        if (running != null)
            return running;
        if (config.getMode() != EEngineMode.DEBUG)
            throw new IllegalStateException("The HTTP debug server only runs in debug mode");
        if (config.getDebugHttpPort() <= 0)
            throw new IllegalStateException("The HTTP debug server is disabled (EngineConfig.setDebugHttpPort)");

        DebugHttpServer server = new DebugHttpServer(commands, consoleLog,
                DebugHttpServer.FromSources(resources.sources()), config.getDebugHttpPort());
        if (!server.start())
            throw new IllegalStateException("The HTTP debug server found no free port from "
                    + config.getDebugHttpPort());
        webServer = server;
        return server;
    }

    // True when it was running
    private boolean stopWebServer() {
        DebugHttpServer running = webServer;
        if (running == null)
            return false;
        webServer = null;
        running.stop();
        return true;
    }

    // ---- Stop ----

    // Waits for the writes of the player already asked, without stopping the engine: the JVM exits and the thread of the
    // engine cannot shut it down (JvmExitHook). From any thread; the files still not written, empty when all are
    List<String> awaitPlayerData(long timeout, TimeUnit unit) {
        PlayerData data = playerData;
        return data == null ? List.of() : data.awaitPending(timeout, unit);
    }

    // Free everything created by setup (whatever stage it reached), return the status. Run with the engine activated
    // until the very end, even when the release throws
    int shutdown(int status) {
        // Not cancellable: an interruption raised before the shutdown (the loop stopped by an interruption, a test
        // interrupted by JUnit) must not cut its bounded waits short (writes of the player data, workers). Noted and
        // cleared here, set again at the very end. One received during the shutdown cuts short the waits that follow,
        // except that of the writes of the player (PlayerData.awaitPending)
        boolean interrupted = Thread.interrupted();
        lifecycleState = "stopping";
        try {
            try (Activation ignored = activate()) {
                return release(status);
            }
        } finally {
            try {
                EngineProcess.releaseResources(this);
                if (running) {
                    running = false;
                    EngineProcess.engineStopped(this);
                }
            } finally {
                if (interrupted)
                    Thread.currentThread().interrupt();
            }
        }
    }

    // First: the scenes, their worlds and the plugins are still whole. A write that the unload of a scene asks later on
    // the same slot takes the place of this one
    private void writeSaveOnExit() {
        // The scene of a replay: what it holds is not of the player, who gets their own save and options back first
        try {
            replayedAtExit = replays != null && ReplaysAccess.replays().stopping(replays);
        } catch (RuntimeException | Error e) {
            Logger.LogException("The end of the replay failed", e);
        }
        if (saves == null || failed)
            return;
        try {
            SavesAccess.saves().writeOnExit(saves);
        } catch (RuntimeException | Error e) {
            // The code of the game (onSaving) may throw both. The release goes on
            Logger.LogException("The write of the save played at the exit failed", e);
        }
    }

    private int release(int status) {
        // The GL objects of this engine are freed in its own share group, whichever engine ran before on the thread
        bindMainWindow();
        writeSaveOnExit();
        lifecycle().shutdown();

        if (debugServer != null) {
            debugServer.stop();
            debugServer = null;
        }
        stopWebServer();

        // What every window shows, then the resources, while the OpenGL contexts exist
        // The scene of a replay may still write in its unload: for nobody
        JSONObject realAchievements = null;
        if (replayedAtExit) {
            realAchievements = AchievementsAccess.achievements().replace(achievements, null);
            MainAccess.playerData().detach(playerData, new SeenFiles());
        }
        try {
            contexts.unloadViews();
        } finally {
            if (replayedAtExit) {
                MainAccess.playerData().detach(playerData, null);
                AchievementsAccess.achievements().restore(achievements, realAchievements);
            }
        }

        // The voices of the sound, the GL objects of the console (in the main window when it exists)
        WindowContext mainWindow = contexts.getMainWindow();
        boolean windowExists = mainWindow != null && mainWindow.getWindow().getInfo().isWindowCreated();
        if (windowExists) {
            mainWindow.getWindow().bindWindow();
            framesInFlight.release();
        }
        if (services != null && (windowExists || headless))
            services.unload();

        if (resources != null)
            resources.unload();
        // The SVG textures deleted, then the SVG geometries still building are ignored when they end; their ranges
        // given back before the GL resources go
        svgTextures.close();
        svgGeometries.close();
        if (glResources != null)
            glResources.unload();
        // After the resources: their workers may still read the sources until their unload
        if (resourceSources != null)
            resourceSources.close();

        // Tasks still waiting can free GL objects: run them while the context exists
        mainThread.processAll();
        // The last pass: a task posted from now on (a worker that ends late) is dropped, counted at the end
        mainThread.close();

        if (playerDisplay != null)
            playerDisplay.savePlace(contexts.getMainWindow());
        contexts.unload();

        // The values of the file of the changes never declared are reported; the file is no more followed
        if (playerData != null)
            TweaksAccess.tweaks().closeFile(this);

        // What the scenes and the hooks of the stop still counted
        if (achievements != null)
            AchievementsAccess.achievements().writeCounters(achievements);

        // The saves and the configurations of the player, written before the workers stop: everything that may still
        // write (scenes, services, hooks) is released
        if (playerData != null) {
            for (String path : playerData.shutdown(playerDataShutdownMilliseconds, TimeUnit.MILLISECONDS))
                Logger.Error(Logger.CATEGORY_PLAYER_DATA, "Player data: " + path + " still not written after "
                        + playerDataShutdownMilliseconds + " ms, the engine stops without it");
        }

        // Its own tasks only: the pool of the process stops with the last engine
        workers.stop();

        // The last engine with windows terminates GLFW and frees its error callback
        if (glfwStarted) {
            GlfwProcess.PROCESS.release(this);
            glfwStarted = false;
        }
        // The sound device, once everything is released
        if (services != null)
            services.terminate();
        openALDevices.clear();
        openAL = null;
        soundOutput = null;

        // Strict mode: a hook that failed while stopping did not stop the release, it fails the exit
        if (status == ListError.NO_ERROR && lifecycle().hasTeardownFailed())
            status = ListError.LIFECYCLE_HOOK_FAIL;

        // Expected when a loading ends late: no problem, a detail
        int dropped = mainThread.droppedTasks();
        if (dropped > 0)
            Logger.Debug(Logger.CATEGORY_ENGINE, dropped + " task(s) posted to the main thread after its last pass, dropped");

        if (status == ListError.INTERRUPTED)
            Logger.Info(Logger.CATEGORY_ENGINE, "Exit asked from outside: thread interrupted, or end of the JVM");
        else if (status != ListError.NO_ERROR)
            Logger.Error(Logger.CATEGORY_ENGINE, "Exit with error " + status);
        else
            Logger.Info(Logger.CATEGORY_ENGINE, "Exit without error");

        log.removeListener(consoleLogListener);
        if (capturesStandardStreams) {
            capturesStandardStreams = false;
            LogCapture.uninstall();
        }
        problems.uninstall();
        problemFile.uninstall();
        // Last: everything above, the writes of the player data included, is in the file
        if (logFile != null)
            logFile.uninstall();

        return status;
    }
}
