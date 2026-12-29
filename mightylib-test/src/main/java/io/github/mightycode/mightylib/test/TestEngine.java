package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.inputs.inputType.ActionInput;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.KitTimeAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.internal.SavesAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * An engine driven by a test: started from the configuration of the game (same plugins), it only runs when the test
 * calls step. Its time is manual: each step moves it by one tick (1 / TPS), advance moves it further.
 * Created by MightyTest; close it (try-with-resources) to stop it and free what it holds.
 * Main thread = the thread that started it: call it from that thread only (any other thread throws, naming both).
 * <p>
 * Several test engines run at once, on one thread or on several (the parallel execution of JUnit): each call of an
 * engine (step, execute, the calls of its {@link SceneRunner}...) runs with this engine bound to the thread, its view
 * and, with a window, the OpenGL context of its main window current, and the thread gets back what it had after it.
 * Between two calls, the thread is given to its <i>resting</i> engine: the last one started on it still open (its
 * engine for Engine.current, GameTime, the GL calls of the test). {@link #run(Runnable)} and {@link #supply(Supplier)}
 * run code of the test under another engine. The engines with windows run on the thread of GLFW only (the one of the
 * first engine with windows still running): the scene tests run in series on one thread.
 * <p>
 * It listens to the problems of the Logger channel from start to close: an error that no
 * {@link #expectProblem announce} covers fails the test (the JUnit extensions check after each test, a lone engine at
 * close), and so does an announce that no problem met. Warnings never fail a test: {@link #problems()} gives them.
 */
public final class TestEngine implements AutoCloseable {
    /**
     * The master seed of the random draws of a test engine ({@code Engine.random()}) whose configuration gives none:
     * every run of a test draws the same values.
     */
    public static final long RANDOM_SEED = 1;

    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    // The test engines of each thread (only touched from their thread)
    private static final ThreadLocal<ThreadEngines> THREAD_ENGINES = ThreadLocal.withInitial(ThreadEngines::new);
    // A call that found its engine already activated on the thread: nothing to close after it (a sentinel compared by
    // identity among the closers of the calls, hence a constant)
    @SuppressWarnings("UnnecessaryLambda")
    private static final Runnable NOT_OPENED = () -> { };
    // The configurations already given to a started engine (weak: forgotten with them)
    private static final Set<EngineConfig> STARTED_CONFIGS = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<>()));

    // Prefix of the temporary folder of the player data of each engine
    static final String PLAYER_DATA_PREFIX = "mightylib-player-";

    // Namespace of the plugin that stacks the folders of the test above the sources of the game
    static final String SOURCES_NAMESPACE = "mightytest";

    // Category of the messages of the kit in the Logger channel (lines "--Reference ..." read by tools/references.py):
    // INFO whatever the global threshold of the game, unless its configuration gives this category a threshold
    static final String LOG_CATEGORY = "test";
    // The frames of each thread logged when a wait of the loading expires
    private static final int STACK_FRAMES_LOGGED = 30;
    // Steps of stepUntilReleased: an image of an unloaded document given back at the next frame, its place free
    // SVGAtlasPacker.FRAMES_BEFORE_REUSE (3) frames later, with room to spare
    private static final int RELEASE_FRAMES_MAX = 16;

    // The rule of the engines with windows: GLFW keeps the windows and their events on one thread
    static final String SCENE_RULE = "scene tests run in series on one thread: keep @MightySceneTest classes"
            + " top-level, in SAME_THREAD";

    // End of the messages of a misuse of the threads: why, and what to do instead
    static final String PARALLEL_HINT = ". Under the parallel execution of JUnit, a headless engine runs on the thread"
            + " of its test and " + SCENE_RULE + "; a test body on another thread (assertTimeoutPreemptively,"
            + " @Timeout(threadMode = SEPARATE_THREAD)) can't drive the engine of its test";

    private final EngineConfig config;
    private final boolean headless;
    // Of the draws, at the start and after resetRandom
    private long randomSeed;
    // See hasLoadingExpired
    private boolean loadingExpired;
    private final List<Path> sources = new ArrayList<>();
    private final RecordingGLSink sink = new RecordingGLSink();
    private final ProblemRecorder problems = new ProblemRecorder();
    private boolean strictResources = true;
    // The folder of the player data used by the engine; deleted at close when the kit created it
    private Path playerDataFolder;
    private boolean temporaryPlayerData;

    private Engine engine;
    private SceneRunner runner;
    // Read by the time of the engine (GameTime)
    private final AtomicLong clock = new AtomicLong();
    // The thread that started the engine (its main thread): the only one that may drive or close it
    private volatile Thread thread;
    private boolean closed;
    // Kept between tests by the scene extension: it checks the problems after each test, not at close
    private boolean shared;
    // Shared: the problems of its shutdown, kept for the scene extension (close does not throw them)
    private AssertionError sharedShutdownFailure;
    // The test of this engine failed (extension of headless engines): at close, an unmet announce is not reported
    private boolean testFailed;

    TestEngine(EngineConfig config, boolean headless) {
        this.config = config;
        this.headless = headless;
    }

    /** A folder of resources above the sources of the game (its files replace theirs), before start. */
    public TestEngine addSource(Path folder) {
        if (engine != null)
            throw new IllegalStateException("The sources are added before start");

        sources.add(folder);
        return this;
    }

    /**
     * Before start, for a test of a failing resource: a failure gives the fallback (as in the game) instead of
     * throwing. The resources are strict by default.
     */
    public TestEngine allowResourceFailures() {
        if (engine != null)
            throw new IllegalStateException("The resources are made lenient before start");

        strictResources = false;
        return this;
    }

    /**
     * Starts the engine as the game does, with strict resources, the silent sound, neither standard input nor debug
     * server, the real keyboard, mouse and gamepads ignored (only the simulated inputs count), then loads the
     * resources. The data of the player go to a temporary folder deleted at close, unless the configuration gives its
     * own folder (EngineConfig.setPlayerDataFolder), used and kept.
     * <p>
     * Started outside any call of an engine, it becomes the resting engine of the thread (the other engines of the
     * thread stay open); started inside one ({@link #run(Runnable)} of another engine), it rests once that call ends.
     * @throws IllegalStateException if the engine can't start (the error is named), or if it has a window and GLFW
     * runs on another thread (the thread of an engine with windows still running)
     */
    public TestEngine start() {
        if (engine != null || closed)
            throw new IllegalStateException("A test engine starts once");
        if (!headless)
            requireGlfwThread();
        // The kit changes the configuration (plugin of the test sources, start scene, display): one per engine
        if (!STARTED_CONFIGS.add(config))
            throw new IllegalStateException("This EngineConfig already started a test engine: give a new one to each"
                    + " engine (a Supplier<EngineConfig>, as the JUnit annotations do)");
        thread = Thread.currentThread();
        // Kept: resetRandom gives it back whatever the test did
        randomSeed = config.getRandomSeed().orElse(RANDOM_SEED);
        config.setRandomSeed(randomSeed);

        try {
            usePlayerDataFolder();
        } catch (UncheckedIOException e) {
            close(false);
            throw e;
        }
        if (!sources.isEmpty())
            config.addPlugin(new SourcesPlugin(sources));

        if (!headless) {
            // On a scene without resources: the tests start the scenes they need
            config.setStartScene(EmptyTestScene::new);
            // Never the fullscreen of the game (it would switch the screen of the machine), no wait for the screen
            config.setDisplay(config.getDisplay().setMode(EWindowMode.WINDOWED).setVsync(false));
        }

        clock.set(0);

        ThreadEngines engines = THREAD_ENGINES.get();
        // Started inside a call: the GL context of the code of that call comes back after the setup
        boolean insideCall = !engines.calls.isEmpty();
        GLContext around = GLContext.currentOrNull();
        int status;
        try {
            engine = KitEngineAccess.create(config, strictResources);
            // The problems of this engine and the ones sent without engine, from its setup to its shutdown
            problems.install(engine.log());
            // Hidden windows; only the simulated inputs: a mouse moved or a key pressed at the machine during the tests
            // changes nothing
            KitEngineAccess.setHiddenWindows(engine, !headless);
            KitEngineAccess.setRealDevicesIgnored(engine, true);
            // The time of the engine starts from the manual clock
            KitTimeAccess.setClock(engine, clock::get);
            // The last started: the resting engine of the thread (now, or at the end of the call around)
            engines.open.addLast(this);
            settle(engines);
            status = headless ? KitEngineAccess.setupHeadless(engine, sink) : KitEngineAccess.setup(engine);
            if (insideCall)
                Restore(around);
            else
                KitEngineAccess.bindMainWindow(engine);
        } catch (RuntimeException | Error e) {
            // A strict resource that failed, a plugin that threw: the next test starts from a clean state
            close(false);
            throw e;
        }
        if (status != ListError.NO_ERROR) {
            close(false);
            // Another thread started GLFW meanwhile (the check above came first): the rule, not the error of GLFW
            if (status == ListError.LIBRARIES_LOAD_FAIL && !headless)
                requireGlfwThread();
            if (status == ListError.LIBRARIES_LOAD_FAIL)
                throw new GLUnavailableException("GLFW can't start: no screen (display server) here");
            if (status == ListError.WINDOW_CREATION_FAIL)
                throw new GLUnavailableException("No window with an OpenGL 3.3 core context here");
            throw new IllegalStateException("The engine did not start: error " + status + " (ListError)");
        }
        // The engine applied the thresholds of the game; the category of the kit at INFO unless the game set it
        if (!engine.log().categoryLevels().containsKey(LOG_CATEGORY))
            engine.log().setLevel(LOG_CATEGORY, ELogLevel.INFO);

        // An error while starting (plugin, service, strict resource of the engine...) is not a test to run
        AssertionError startProblems = problems.failure(false);
        if (startProblems != null) {
            close(false);
            throw new IllegalStateException("The engine started with errors: " + startProblems.getMessage(),
                    startProblems.getCause());
        }

        return this;
    }

    // The default folder of the game ("data/" of the working folder, or the one of the user of the machine when the
    // tests run as a packaged game) never receives what a test writes
    private void usePlayerDataFolder() {
        if (KitEngineAccess.isPlayerDataFolderGiven(config)) {
            playerDataFolder = Paths.get(config.getPlayerDataFolder());
            return;
        }

        try {
            playerDataFolder = Files.createTempDirectory(PLAYER_DATA_PREFIX);
        } catch (IOException e) {
            throw new UncheckedIOException("Can't create the temporary folder of the player data", e);
        }
        temporaryPlayerData = true;
        config.setPlayerDataFolder(playerDataFolder.toString());
    }

    /** One tick then one frame, without waiting: the time moves by one tick first. */
    public TestEngine step() {
        enter();
        try {
            tick();
            KitEngineAccess.frame(engine, Long.MAX_VALUE);
        } finally {
            exit();
        }
        return this;
    }

    public TestEngine step(int count) {
        for (int i = 0; i < count; i++)
            step();
        return this;
    }

    /**
     * Ticks only (no frame): the rules of a long game without the cost of its images. The loading, the tasks of the
     * main thread and the drawings wait for the next frame.
     */
    public TestEngine ticks(int count) {
        enter();
        try {
            for (int i = 0; i < count; i++)
                tick();
        } finally {
            exit();
        }
        return this;
    }

    // The time moves by one tick first
    private void tick() {
        clock.addAndGet(Math.round((double) NANOS_PER_SECOND / config.getTps()));
        KitEngineAccess.tick(engine);
    }

    /** Frames only (no tick), the time does not move: loading, GL elements, display. */
    public TestEngine frames(int count) {
        enter();
        try {
            for (int i = 0; i < count; i++)
                KitEngineAccess.frame(engine, Long.MAX_VALUE);
        } finally {
            exit();
        }
        return this;
    }

    /** Moves the time without running the engine: the next tick sees this much more real time (GameTime.RealDeltaTime; the game moves by GameTime.maxGameDelta at most). */
    public TestEngine advance(float seconds) {
        requireThread();
        if (seconds < 0)
            throw new IllegalArgumentException("The time only moves forward");

        clock.addAndGet(Math.round(seconds * (double) NANOS_PER_SECOND));
        return this;
    }

    /**
     * Steps until no data is being loaded nor any scene, no main thread task waits, no geometry of an SVG file asked by
     * a renderer is still building, and (with a window) no urgent GL element waits.
     */
    public TestEngine loadUntilDone() {
        return loadUntilDone(Duration.ofSeconds(30));
    }

    /** @throws AssertionError if the loading is not done before the timeout (real time) */
    public TestEngine loadUntilDone(Duration timeout) {
        enter();
        try {
            long end = System.nanoTime() + timeout.toNanos();
            while (!isLoadingDone()) {
                if (System.nanoTime() > end)
                    throw loadingTimeout("Loading not done after " + timeout.toMillis() + " ms");
                step();
            }
        } finally {
            exit();
        }
        return this;
    }

    /*
     * Steps while places of SVG images given back are not free yet (deleted frames later, the frames the GPU may still
     * draw with them), RELEASE_FRAMES_MAX steps at most: a scene that left has its objects deleted before a leak check
     */
    void stepUntilReleased() {
        enter();
        try {
            for (int i = 0; i < RELEASE_FRAMES_MAX && pendingSVGReleases() > 0; ++i)
                step();
        } finally {
            exit();
        }
    }

    // Places of SVG images given back and not free yet: more than 0 after stepUntilReleased, its wait ended first
    int pendingSVGReleases() {
        enter();
        try {
            return KitEngineAccess.pendingSVGReleases(engine);
        } finally {
            exit();
        }
    }

    // A wait that expired: what the loading still waits for in its message, the stacks of the threads in the log (a
    // worker or the main thread blocked, seen on a machine where it can't be reproduced)
    AssertionError loadingTimeout(String message) {
        loadingExpired = true;
        logThreadStacks();
        return new AssertionError(message + ", waiting for " + describeLoading());
    }

    // A wait of the loading expired: the engine may never end it (a step or a task blocked), the scene tests start
    // a new one instead of waiting again
    boolean hasLoadingExpired() {
        return loadingExpired;
    }

    private String describeLoading() {
        JSONObject state = new JSONObject();
        state.put("resourcesFinished", engine.resources().finishedCurrentLoading());
        state.put("pipeline", engine.resources().describe().optJSONObject("pipeline"));
        state.put("mainThreadTasks", engine.mainThread().pendingTasks());
        state.put("sceneLoading", KitEngineAccess.isAnySceneLoading(engine));
        state.put("svgBuilds", KitEngineAccess.pendingSVGBuilds(engine));
        if (!headless && engine.glResources().hasElementsToLoad())
            state.put("glElements", engine.glResources().describeWaitingElements());
        return state.toString();
    }

    private static void logThreadStacks() {
        StringBuilder stacks = new StringBuilder("Stacks of the threads at the end of the wait:");
        for (Map.Entry<Thread, StackTraceElement[]> thread : Thread.getAllStackTraces().entrySet()) {
            StackTraceElement[] frames = thread.getValue();
            // Without stack, or a thread of a pool waiting for a task
            if (frames.length == 0 || Arrays.stream(frames).anyMatch(frame -> frame.getMethodName().equals("getTask")
                    && frame.getClassName().equals(ThreadPoolExecutor.class.getName())))
                continue;
            stacks.append("\n\"").append(thread.getKey().getName()).append("\" ").append(thread.getKey().getState());
            for (int i = 0; i < Math.min(frames.length, STACK_FRAMES_LOGGED); ++i)
                stacks.append("\n    at ").append(frames[i]);
        }
        Logger.Info(LOG_CATEGORY, stacks.toString());
    }

    private boolean isLoadingDone() {
        return engine.resources().finishedCurrentLoading() && engine.mainThread().pendingTasks() == 0
                && !KitEngineAccess.isAnySceneLoading(engine) && KitEngineAccess.pendingSVGBuilds(engine) == 0
                && (headless || !engine.glResources().hasElementsToLoad());
    }

    /** Runs a command as the game's code would (Commands.execute), for the engine as its view. */
    public CommandResult execute(String line) {
        enter();
        try {
            return engine.commands().execute(line);
        } finally {
            exit();
        }
    }

    /**
     * Runs code of the test under this engine (a test with several engines: the others' code runs under the resting
     * one): this engine bound to the thread (Engine.current, GameTime), its view and, with a window, the OpenGL
     * context of its main window current; the thread gets back what it had after it. From the thread that started the
     * engine; what the code throws is thrown as is.
     */
    public void run(Runnable code) {
        Objects.requireNonNull(code, "code");
        enter();
        try {
            code.run();
        } finally {
            exit();
        }
    }

    /** What the code gives, run under this engine as {@link #run(Runnable)} does. */
    public <T> T supply(Supplier<T> code) {
        Objects.requireNonNull(code, "code");
        enter();
        try {
            return code.get();
        } finally {
            exit();
        }
    }

    /**
     * Reads the content of a file of a save as the game would (GameSaves.read), converted by its plugins: a game keeps
     * in the resources of its tests a file of each version it published, and checks that all are still read. Nothing is
     * played nor written.
     *
     * @return FAILED, with an ERROR of the log that fails the test unless it is announced ({@link #expectProblem}), when
     *         a plugin can't read it; DAMAGED for a text that is not a save
     */
    public SaveResult readSave(String json) {
        Objects.requireNonNull(json, "json");
        return supply(() -> SavesAccess.saves().read(engine.saves(), json));
    }

    public Engine engine() {
        requireStarted();
        return engine;
    }

    public Resources resources() {
        return engine().resources();
    }

    // ---- Simulated inputs (with or without window) ----

    /**
     * The inputs the game reads (Engine.inputs): those of the main window; without window, those of the engine, which
     * no device reaches (only the simulated actions and axes).
     */
    public IInputManager inputs() {
        IInputManager inputs = engine().inputs();
        if (inputs == null)
            throw new IllegalStateException("The engine has no inputs yet");
        return inputs;
    }

    // By its identifier or its unique path, as the input command
    InputAction action(String name) {
        List<ActionInput> matches = inputs().matchActions(name);
        if (matches.size() != 1)
            throw new IllegalArgumentException((matches.isEmpty() ? "No action " : "Ambiguous action ") + name
                    + ": " + matches.stream().map(match -> match.action().toString()).collect(Collectors.toList()));
        return matches.get(0).action();
    }

    /**
     * The simulated inputs of one player, numbered from 0 (press, hold and release here are those of player 0).
     * @throws IllegalArgumentException for a negative player
     */
    public TestPlayer player(int player) {
        if (player < 0)
            throw new IllegalArgumentException("A player is numbered from 0, not " + player);
        return new TestPlayer(this, player);
    }

    /** Presses the action during ticks, from the next tick: inputPressed at its first tick, held until the last one. */
    public TestEngine press(InputAction action, int ticks) {
        enter();
        try {
            inputs().simulatePress(action, ticks);
            return this;
        } finally {
            exit();
        }
    }

    /** By its identifier or unique path, as the input command. */
    public TestEngine press(String action, int ticks) {
        return press(action(action), ticks);
    }

    /** Holds the action from the next tick until {@link #release(InputAction)}. */
    public TestEngine hold(InputAction action) {
        return press(action, Simulation.UNTIL_RELEASE);
    }

    public TestEngine hold(String action) {
        return hold(action(action));
    }

    /** Releases the simulated action from the next tick (inputReleased then). */
    public TestEngine release(InputAction action) {
        enter();
        try {
            inputs().simulateRelease(action);
            return this;
        } finally {
            exit();
        }
    }

    public TestEngine release(String action) {
        return release(action(action));
    }

    /**
     * Releases every simulated input from the next tick (IInputManager.simulateReleaseAll): those of every window, or
     * those of the engine without window.
     */
    public TestEngine releaseInputs() {
        enter();
        try {
            if (headless) {
                inputs().simulateReleaseAll();
                return this;
            }
            for (Context context : engine.contexts().getContexts()) {
                for (WindowContext window : context.getWindows())
                    window.getInputManager().simulateReleaseAll();
            }
            return this;
        } finally {
            exit();
        }
    }

    /** Gives every scheme back to the player it was declared with (InputPlayers.reset), at once; the gamepads keep theirs. */
    public TestEngine resetPlayers() {
        enter();
        try {
            inputs().players().reset();
            return this;
        } finally {
            exit();
        }
    }

    /**
     * Gives back the time of the game as at the start (Engine.time().game()): every pause lifted, whoever
     * asked it (the steps left dropped), unfrozen, at scale 1, from the next tick. The clocks a scene made with
     * Clock.child keep their own settings.
     */
    public TestEngine resetGameTime() {
        enter();
        try {
            Clock game = engine.time().game();
            game.resumeAll();
            game.unfreeze();
            game.setScale(1f);
            return this;
        } finally {
            exit();
        }
    }

    /**
     * Puts every random stream of the engine (Engine.random()) back at the start of its draws, with the seed the
     * engine started with, at once.
     */
    public TestEngine resetRandom() {
        enter();
        try {
            engine.random().setSeed(randomSeed);
            return this;
        } finally {
            exit();
        }
    }

    /**
     * Announces a problem the current test wants (a failure it provokes): the errors of this level whose message (or
     * exception) matches the regex (Matcher.find) do not fail the test, and the test fails if none comes. Valid until
     * the end of the current test (lone engine: until close). Any thread may then send it. WARNING or ERROR only (the
     * other levels are not problems).
     */
    public TestEngine expectProblem(ELogLevel level, String regex) {
        if (closed)
            throw new IllegalStateException("The test engine is closed");
        if (!Objects.requireNonNull(level, "level").isProblem())
            throw new IllegalArgumentException("Not a problem level: " + level + ", expected WARNING or ERROR");
        problems.expect(level, regex);
        return this;
    }

    /** The problems received during the current test (lone engine: since start), warnings included, oldest first. */
    public List<LogEntry> problems() {
        return problems.problems();
    }

    // A test begins (scene extension, before each test): the problems before it are not its own
    void beginTest() {
        problems.reset();
    }

    /**
     * The failure of the problems of the test that ends, null if none; then a new test begins. A test that already
     * failed only reports its unexpected errors (an announce may be unmet because of its failure).
     */
    AssertionError endTest(boolean testFailed) {
        AssertionError failure = problems.failure(!testFailed);
        problems.reset();
        return failure;
    }

    // The test of a lone engine failed: close only reports its unexpected errors (an announce may be unmet because of
    // the failure). Its announces stay valid until close, which checks the test and the shutdown together
    void markTestFailed() {
        testFailed = true;
    }

    /**
     * Headless: the data whose GL element was asked (by a batch or a fallback), with the number of times.
     * Nothing is sent to a graphic card. Empty with a window (the GL elements are real: see the gl command).
     */
    public Map<DataType, Integer> glElementRequests() {
        return sink.references();
    }

    /** A resource that fails throws (default), or gives its fallback (allowResourceFailures). */
    public boolean isStrictResources() {
        return strictResources;
    }

    /**
     * The folder of the player data of this engine (Engine.playerData(), where ConfigData and the game write): a
     * temporary folder created at start and deleted at close, or the folder given by the configuration, kept. Still
     * answered after close.
     */
    public Path playerDataFolder() {
        if (engine != null && engine.playerData() != null)
            return engine.playerData().folder();
        if (playerDataFolder == null)
            throw new IllegalStateException("The folder of the player data is chosen at start");
        return playerDataFolder;
    }

    // The configuration this engine started from (the kit added the plugin of the test sources)
    public EngineConfig config() {
        return config;
    }

    boolean isClosed() {
        return closed;
    }

    // Shared and closed: the failure of the problems of its shutdown, null if none; given once
    AssertionError takeSharedShutdownFailure() {
        AssertionError failure = sharedShutdownFailure;
        sharedShutdownFailure = null;
        return failure;
    }

    // Kept between tests by the JUnit extension: it stays open while other engines start and close, until the
    // extension closes it
    void markShared() {
        shared = true;
    }

    /** With a window: the driver of its scenes and inputs. */
    public SceneRunner scenes() {
        requireStarted();
        if (headless)
            throw new IllegalStateException("A headless engine has no scene: MightyTest.withWindow");
        if (runner == null)
            runner = new SceneRunner(this);
        return runner;
    }

    /**
     * The time of the manual clock, in seconds since the start of the engine (0 at its start): the time of the engine
     * reads it, {@code GameTime.RealTime} after a tick.
     */
    public double time() {
        return (double) clock.get() / NANOS_PER_SECOND;
    }

    void requireStarted() {
        if (engine == null || closed)
            throw new IllegalStateException("The test engine is not started (start) or is closed");
        requireThread();
    }

    /*
     * Opens a call of this engine on its thread (paired with exit, in a finally): the engine activated for it, unless
     * it is already the engine of the thread (its resting engine, or a call of it around), and then the OpenGL context
     * of its main window made current. Allocates nothing when the engine is already activated.
     */
    void enter() {
        requireStarted();
        ThreadEngines engines = THREAD_ENGINES.get();
        GLContext previous = GLContext.currentOrNull();
        Runnable opened = NOT_OPENED;
        if (Engine.currentOrNull() != engine) {
            opened = KitEngineAccess.activate(engine);
            try {
                KitEngineAccess.bindMainWindow(engine);
            } catch (RuntimeException | Error e) {
                opened.run();
                throw e;
            }
        }
        engines.calls.add(opened);
        engines.calls.add(previous);
    }

    // Ends the innermost call of the thread: its activation closed and the GL context of the code around it current
    // again; the last call ended, the thread rests on its resting engine
    void exit() {
        ThreadEngines engines = THREAD_ENGINES.get();
        List<Object> calls = engines.calls;
        GLContext previous = (GLContext) calls.remove(calls.size() - 1);
        Runnable opened = (Runnable) calls.remove(calls.size() - 1);
        try {
            if (opened != NOT_OPENED) {
                try {
                    opened.run();
                } finally {
                    Restore(previous);
                }
            }
        } finally {
            settle(engines);
        }
    }

    /*
     * Outside any call: the thread activated on its resting engine, the last one started still open, from start to
     * close (a new resting engine also gets the GL context of its main window). Inside a call, nothing: the activations
     * close in the reverse order of their opening, the change waits for the end of the last call.
     */
    private static void settle(ThreadEngines engines) {
        if (!engines.calls.isEmpty())
            return;
        TestEngine top = engines.open.peekLast();
        if (engines.resting == top)
            return;

        Runnable previous = engines.restingActivation;
        engines.resting = null;
        engines.restingActivation = null;
        if (previous != null)
            previous.run();
        if (top != null) {
            engines.restingActivation = KitEngineAccess.activate(top.engine);
            engines.resting = top;
            KitEngineAccess.bindMainWindow(top.engine);
        }
    }

    // The GL context made current again, when there was one and it still exists
    private static void Restore(GLContext context) {
        if (context != null && !context.isDestroyed())
            context.makeCurrent();
    }

    // An engine with windows starts on the GLFW thread (the one of the first engine with windows still running)
    private static void requireGlfwThread() {
        Thread glfw = KitEngineAccess.glfwThread();
        Thread current = Thread.currentThread();
        if (glfw == null || glfw == current)
            return;
        throw new IllegalStateException("Test engine with a window started on " + Name(current) + " while GLFW runs on "
                + Name(glfw) + " (an engine with windows still running): GLFW keeps the windows and their events on"
                + " one thread, " + SCENE_RULE);
    }

    /**
     * Started: the current thread is the one that started the engine (its main thread, where its GL context is
     * current). Nothing to check before start.
     * @throws IllegalStateException naming both threads otherwise
     */
    void requireThread() {
        Thread started = thread;
        Thread current = Thread.currentThread();
        if (started == null || started == current)
            return;
        throw new IllegalStateException("Test engine started on " + Name(started) + ", used from " + Name(current)
                + ": an engine is driven and closed from the thread that started it" + PARALLEL_HINT);
    }

    private static String Name(Thread thread) {
        return "\"" + thread.getName() + "\" (id " + thread.getId() + ")";
    }

    /**
     * Stops the engine and frees everything; the thread rests on the engine started before it, if it was the resting
     * one. Can be called twice. From the thread that started it only (IllegalStateException otherwise, nothing freed).
     * @throws AssertionError once everything is freed, if an error no announce covers came since the start (or since
     * the last test of the JUnit extension of headless engines), or if an announce was never met
     */
    @Override
    public void close() {
        close(!shared);
    }

    // checkProblems false: closed after a failure that is already reported, or kept by the scene extension
    private void close(boolean checkProblems) {
        if (closed)
            return;
        // Before anything is freed: the engine stays usable from its own thread
        requireThread();
        closed = true;

        // Shared: its own problems since its last test, and the ones of its shutdown. Resting between its tests, it
        // also received the problems sent without engine by the other tests of the run, which are theirs
        if (shared && engine != null)
            problems.forgetWithoutEngine();
        AssertionError failure = null;
        // The GL context of the code that closes it (another engine's), current again after the shutdown
        GLContext around = GLContext.currentOrNull();
        try {
            if (engine != null)
                KitEngineAccess.shutdown(engine, ListError.NO_ERROR);
        } finally {
            try {
                // Its activation (resting) closed, the thread given to the next resting engine
                if (thread != null) {
                    ThreadEngines engines = THREAD_ENGINES.get();
                    engines.open.removeLastOccurrence(this);
                    Restore(around);
                    settle(engines);
                }
            } finally {
                // After the shutdown, which waits for the writes of the player data: none comes after the deletion
                if (temporaryPlayerData)
                    deleteFolder(playerDataFolder);
                // The problems of the shutdown included
                if (checkProblems && engine != null)
                    failure = problems.failure(!testFailed);
                // Shared: the problems of its shutdown, wherever it is closed from (by the scene extension, after the
                // last test that used it)
                else if (shared && engine != null)
                    sharedShutdownFailure = problems.failure(!testFailed);
                problems.uninstall();
            }
        }
        if (failure != null)
            throw failure;
    }

    // A failure is written, never thrown: the test itself passed
    private static void deleteFolder(Path folder) {
        if (!Files.exists(folder))
            return;

        try {
            Files.walkFileTree(folder, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                    Files.delete(file);
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult postVisitDirectory(Path directory, IOException e) throws IOException {
                    if (e != null)
                        throw e;
                    Files.delete(directory);
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Test engine: can't delete the folder of the player data " + folder
                    + " (" + e + ")");
        }
    }

    /*
     * The test engines started on one thread. Between two calls of the kit, the thread is activated on its resting
     * engine: the last one started still open. Each call of an engine runs under its own activation, opened then closed
     * around it (nested in the resting one: last opened, first closed). Only touched from its thread.
     */
    private static final class ThreadEngines {
        // In the order of their start: the last one is the resting engine (once no call runs)
        final ArrayDeque<TestEngine> open = new ArrayDeque<>();
        // The engine activated between the calls, and what closes its activation
        TestEngine resting;
        Runnable restingActivation;
        // Two entries per call running, innermost last: the activation it opened (NOT_OPENED when its engine was
        // already the engine of the thread), then the GL context current before it (null for none)
        final List<Object> calls = new ArrayList<>();
    }

    // The folders of the test, above the sources of the game and of its plugins (registered last)
    private static final class SourcesPlugin implements IPlugin {
        private final List<Path> folders;

        SourcesPlugin(List<Path> folders) {
            this.folders = List.copyOf(folders);
        }

        @Override
        public String namespace() {
            return SOURCES_NAMESPACE;
        }

        @Override
        public void register(EngineRegistry registry) {
            for (Path folder : folders)
                registry.resources().folder(folder.toAbsolutePath().toString());
        }
    }
}
