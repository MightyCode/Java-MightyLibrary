package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.utils.KitTimeAccess;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * An engine driven by a test: started from the configuration of the game (same plugins), it only runs when the test
 * calls step. Its time is manual: each step moves it by one tick (1 / TPS), advance moves it further.
 * Created by MightyTest; close it (try-with-resources) to stop it and reset the process-wide state of the engine.
 * Main thread = the thread that started it: call it from that thread only (any other thread throws, naming both).
 * One engine per JVM, on one thread: the parallel execution of JUnit is refused for the tests of the kit, the forks of
 * Surefire run them faster (forkCount, reuseForks=true).
 * <p>
 * It listens to the problems of the Logger channel from start to close: an error that no
 * {@link #expectProblem announce} covers fails the test (the JUnit extensions check after each test, a lone engine at
 * close), and so does an announce that no problem met. Warnings never fail a test: {@link #problems()} gives them.
 */
public final class TestEngine implements AutoCloseable {
    private static final long NANOS_PER_SECOND = 1_000_000_000L;

    // The engine has a process-wide state (main thread, workers, time): one test engine at a time
    private static final AtomicBoolean RUNNING = new AtomicBoolean();
    // An engine with a window kept between the tests (@MightySceneTest): closed when another engine starts
    private static final AtomicReference<TestEngine> SHARED = new AtomicReference<>();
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

    // End of the messages of a misuse of the threads: why, and what to do instead
    static final String PARALLEL_HINT = ". The kit runs one engine per JVM, on one thread: with the parallel"
            + " execution of JUnit, keep the classes that use it in @Execution(SAME_THREAD), or run the tests faster"
            + " with the forks of Surefire (forkCount, reuseForks=true); a test body on another thread"
            + " (assertTimeoutPreemptively, @Timeout(threadMode = SEPARATE_THREAD)) can't drive the engine either";

    private final EngineConfig config;
    private final boolean headless;
    private final List<Path> sources = new ArrayList<>();
    private final RecordingGLSink sink = new RecordingGLSink();
    private final ProblemRecorder problems = new ProblemRecorder();
    private boolean strictResources = true;
    // The folder of the player data used by the engine; deleted at close when the kit created it
    private Path playerDataFolder;
    private boolean temporaryPlayerData;

    private Engine engine;
    // Closes the activation of the engine on the thread of the test, from start to close
    private Runnable activation;
    private SceneRunner runner;
    // Read by the time of the engine (GameTime)
    private final AtomicLong clock = new AtomicLong();
    private boolean owner;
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
     * @throws IllegalStateException if another test engine runs, or if the engine can't start (the error is named)
     */
    public TestEngine start() {
        if (engine != null || closed)
            throw new IllegalStateException("A test engine starts once");
        // The kit changes the configuration (plugin of the test sources, start scene, display): one per engine
        if (!STARTED_CONFIGS.add(config))
            throw new IllegalStateException("This EngineConfig already started a test engine: give a new one to each"
                    + " engine (a Supplier<EngineConfig>, as the JUnit annotations do)");
        TestEngine idle = SHARED.get();
        if (idle != null && idle != this) {
            // Never closed from another thread (its GL context is current on its own): the parallel execution of JUnit
            idle.requireThread();
            idle.close();
        }
        if (!RUNNING.compareAndSet(false, true))
            throw new IllegalStateException("Another test engine runs: close it first (one engine per JVM at a time)"
                    + PARALLEL_HINT);
        owner = true;
        thread = Thread.currentThread();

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

        clock.set(NANOS_PER_SECOND);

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
            activation = KitEngineAccess.activate(engine);
            status = headless ? KitEngineAccess.setupHeadless(engine, sink) : KitEngineAccess.setup(engine);
        } catch (RuntimeException | Error e) {
            // A strict resource that failed, a plugin that threw: the next test starts from a clean state
            close(false);
            throw e;
        }
        if (status != ListError.NO_ERROR) {
            close(false);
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

    // The folder of the game ("data/" of the working folder) never receives what a test writes
    private void usePlayerDataFolder() {
        if (!EngineConfig.DEFAULT_PLAYER_DATA_FOLDER.equals(config.getPlayerDataFolder())) {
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
        requireStarted();
        clock.addAndGet(Math.round((double) NANOS_PER_SECOND / config.getTps()));
        KitEngineAccess.tick(engine);
        KitEngineAccess.frame(engine, Long.MAX_VALUE);
        return this;
    }

    public TestEngine step(int count) {
        for (int i = 0; i < count; i++)
            step();
        return this;
    }

    /** Frames only (no tick), the time does not move: loading, GL elements, display. */
    public TestEngine frames(int count) {
        requireStarted();
        for (int i = 0; i < count; i++)
            KitEngineAccess.frame(engine, Long.MAX_VALUE);
        return this;
    }

    /** Moves the time without running the engine: the next tick sees this much more time (GameTime.DeltaTime). */
    public TestEngine advance(float seconds) {
        requireThread();
        if (seconds < 0)
            throw new IllegalArgumentException("The time only moves forward");

        clock.addAndGet(Math.round(seconds * (double) NANOS_PER_SECOND));
        return this;
    }

    /**
     * Steps until no data is being loaded nor any scene, no main thread task waits, and (with a window) no urgent GL
     * element waits.
     */
    public TestEngine loadUntilDone() {
        return loadUntilDone(Duration.ofSeconds(30));
    }

    /** @throws AssertionError if the loading is not done before the timeout (real time) */
    public TestEngine loadUntilDone(Duration timeout) {
        requireStarted();
        long end = System.nanoTime() + timeout.toNanos();
        while (!isLoadingDone()) {
            if (System.nanoTime() > end)
                throw new AssertionError("Loading not done after " + timeout.toMillis() + " ms");
            step();
        }

        return this;
    }

    private boolean isLoadingDone() {
        return engine.resources().finishedCurrentLoading() && engine.mainThread().pendingTasks() == 0
                && !KitEngineAccess.isAnySceneLoading(engine)
                && (headless || !engine.glResources().hasElementsToLoad());
    }

    /** Runs a command as the game's code would (Commands.execute), for the engine as its view. */
    public CommandResult execute(String line) {
        requireStarted();
        return engine.commands().execute(line);
    }

    public Engine engine() {
        requireStarted();
        return engine;
    }

    public Resources resources() {
        return engine().resources();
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

    boolean isHeadless() {
        return headless;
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

    // Kept between tests by the JUnit extension: the next engine to start closes it first
    void markShared() {
        shared = true;
        SHARED.set(this);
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

    /** The time of the manual clock, in seconds (the time of the engine reads it: GameTime.CurrentTime at a tick). */
    public float time() {
        return (float) ((double) clock.get() / NANOS_PER_SECOND);
    }

    void requireStarted() {
        if (engine == null || closed)
            throw new IllegalStateException("The test engine is not started (start) or is closed");
        requireThread();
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
     * Stops the engine, frees everything, resets the process-wide state. Can be called twice. From the thread that
     * started it only (IllegalStateException otherwise, nothing freed).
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

        AssertionError failure = null;
        try {
            if (engine != null)
                KitEngineAccess.shutdown(engine, ListError.NO_ERROR);
        } finally {
            try {
                if (activation != null)
                    activation.run();
            } finally {
                // After the shutdown, which waits for the writes of the player data: none comes after the deletion
                if (temporaryPlayerData)
                    deleteFolder(playerDataFolder);
                // Whatever failed above, the next test can start an engine
                SHARED.compareAndSet(this, null);
                if (owner)
                    RUNNING.set(false);
                // The problems of the shutdown included
                if (checkProblems && engine != null)
                    failure = problems.failure(!testFailed);
                // Shared: the problems since the last test, its shutdown included, wherever it is closed from (the
                // scene extension, or the next engine that starts)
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
            Files.walkFileTree(folder, new SimpleFileVisitor<Path>() {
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

    // The folders of the test, above the sources of the game and of its plugins (registered last)
    private static final class SourcesPlugin implements IPlugin {
        private final List<Path> folders;

        SourcesPlugin(List<Path> folders) {
            this.folders = Collections.unmodifiableList(new ArrayList<>(folders));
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
