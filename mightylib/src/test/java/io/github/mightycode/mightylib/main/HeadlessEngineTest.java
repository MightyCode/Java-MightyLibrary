package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.achievements.Achievement;
import io.github.mightycode.mightylib.achievements.PlayerCounter;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.graphics.GLElement;
import io.github.mightycode.mightylib.main.internal.BuildVersions;
import io.github.mightycode.mightylib.main.internal.BuildVersionsTestAccess;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.registry.OptionsSection;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.FakeLoader;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.services.IEngineService;
import io.github.mightycode.mightylib.services.ServiceKey;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.IScriptService;
import io.github.mightycode.mightylib.scripting.NoScriptService;
import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.tweaks.FloatTweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.internal.TweaksAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.TestCommands;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;

// The core of the engine, without window nor GL: plugins, resources, commands and services
class HeadlessEngineTest {
    private static final ServiceKey<CountingService> COUNTER =
            ServiceKey.of(Identifier.of("test", "counter"), CountingService.class);

    private static final class CountingService implements IEngineService {
        int updates;
        // The engine of the thread seen by the last update
        Engine seen;

        @Override
        public void update() {
            ++updates;
            seen = Engine.currentOrNull();
        }
    }

    // Keeps the data whose GL element is asked, sends nothing
    // Also used by the other tests of an engine without window
    static final class RecordingSink implements IGLElementSink {
        final List<DataType> acquired = new ArrayList<>();

        @Override
        public GLElement acquire(DataType data, boolean urgent) {
            acquired.add(data);
            return null;
        }

        @Override
        public void release(GLElement element, boolean urgent) {
        }
    }

    private final FakeLoader loader = new FakeLoader();
    // The engine of the thread seen by the last run of the command test:current
    private Engine seenByCommand;

    private final IPlugin plugin = new IPlugin() {
        @Override
        public String namespace() {
            return "test";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.commands().register(TestCommands.Syntax("hello", ECommandLevel.USER, "Answers hello",
                    root -> root.executes(context -> CommandResult.ok("hello"))));
            registry.commands().register(TestCommands.Syntax("current", ECommandLevel.USER, "Reads the engine",
                    root -> root.executes(context -> {
                        seenByCommand = Engine.currentOrNull();
                        return CommandResult.ok("read");
                    })));
            registry.resources().add(loader);
            registry.services().register(COUNTER, engine -> new CountingService());
        }
    };

    private Engine engine;
    private Views.Scope scope;

    @AfterEach
    void stop() {
        if (engine != null)
            assertEquals(ListError.NO_ERROR, engine.shutdown(ListError.NO_ERROR));
        if (scope != null)
            scope.close();
    }

    private Engine start(Path resources) {
        return start(resources, config -> {});
    }

    private Engine start(Path resources, Consumer<EngineConfig> configure) {
        System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
        try {
            // No log file in the player data folder of the working directory, unless the test asks for one
            EngineConfig config = new EngineConfig()
                    .setResourcesFolder(resources.toString())
                    .setLogFile(false)
                    .addPlugin(plugin);
            configure.accept(config);
            engine = new Engine(config);
            scope = Views.enter(engine);
            assertEquals(ListError.NO_ERROR, engine.setupHeadless(new RecordingSink()));
            return engine;
        } finally {
            System.clearProperty(EngineConfig.SOUND_PROPERTY);
        }
    }

    @Test
    void theCoreStartsWithoutWindowNorGL(@TempDir Path resources) {
        Engine started = start(resources);

        assertTrue(started.isHeadless());
        assertNull(started.sceneManager());
        assertNull(started.glResources());
        assertNull(started.contexts().getMainWindow());
        assertNotNull(started.scenes());
        // The console shows itself in a window: none
        assertNull(started.console());
    }

    @Test
    void theScriptServiceIsCreatedAndClosedWithTheEngine(@TempDir Path resources) {
        Engine started = start(resources);

        IScriptService scripts = started.scripting();
        assertTrue(scripts.available());
        assertEquals("Lua 5.4", scripts.language());
        assertEquals("2", scripts.eval("1 + 1"));
        IScriptRef value = scripts.load("scripts/test.lua", "return {}".getBytes(StandardCharsets.UTF_8));
        assertFalse(value.isReleased());

        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        // The state is closed with the engine, its values with it
        assertTrue(value.isReleased());
        assertThrows(IllegalStateException.class, () -> scripts.eval("1"));
    }

    private static void writeLeverScripts(Path resources) throws IOException {
        Files.createDirectories(resources.resolve("scripts/common"));
        Files.writeString(resources.resolve("scripts/common/effect.lua"), "return {name = \"effect\"}");
        Files.writeString(resources.resolve("scripts/lever.lua"),
                "local effect = require(\"common/effect\")\nreturn {name = function() return effect.name end}");
    }

    @Test
    void theScriptsOfTheResourcesAreRunByTheServiceOfTheEngine(@TempDir Path resources) throws IOException {
        writeLeverScripts(resources);
        Engine started = start(resources);

        ScriptData lever = started.resources().getResource(ScriptData.class, "lever");
        assertTrue(lever.isLoaded());
        IScriptRef value = lever.value();
        IScriptCall call = lever.function("name").call();
        assertTrue(call.invoke(1));
        // require of the scripts is answered by the resources of the engine
        assertEquals("effect", call.string(0));

        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        assertTrue(value.isReleased());
    }

    @Test
    void noScriptRunsWithTheLaunchOptionOff(@TempDir Path resources) throws IOException {
        writeLeverScripts(resources);
        System.setProperty(EngineConfig.SCRIPTING_PROPERTY, "off");
        try {
            List<LogEntry> entries = problemsOf(() -> start(resources));
            // A script of the resources fails as a resource, with the reason
            assertTrue(entries.stream().anyMatch(entry -> entry.level() == ELogLevel.WARNING
                    && entry.message().contains("ScriptData lever failed: scripts/lever.lua: no script runs in this "
                    + "engine (mightylib.scripting=off)")), entries.toString());
            assertTrue(engine.resources().getResource(ScriptData.class, "lever").hasFailed());
            assertTrue(entries.stream().anyMatch(entry -> entry.level() == ELogLevel.INFO
                    && Logger.CATEGORY_SCRIPTS.equals(entry.category())
                    && entry.message().equals("mightylib.scripting=off: no script runs")), entries.toString());

            IScriptService scripts = engine.scripting();
            assertInstanceOf(NoScriptService.class, scripts);
            assertFalse(scripts.available());
            assertEquals("none", scripts.language());
            // A script fails like a missing resource, with the reason
            ScriptException refused = assertThrows(ScriptException.class,
                    () -> scripts.load("scripts/lever.lua", new byte[0]));
            assertEquals("scripts/lever.lua: no script runs in this engine (mightylib.scripting=off)",
                    refused.getMessage());
            assertThrows(ScriptException.class, () -> scripts.eval("1"));
        } finally {
            System.clearProperty(EngineConfig.SCRIPTING_PROPERTY);
        }
    }

    @Test
    void theCommandsLoadersAndServicesOfThePluginsExist(@TempDir Path resources) {
        Engine started = start(resources);

        CommandResult result = started.commands().execute("test:hello");
        assertTrue(result.isSuccess(), result.toString());
        assertEquals("hello", result.getMessage());

        assertTrue(started.registrations().loaders().contains(loader));
        assertTrue(started.hasService(COUNTER));
        assertTrue(started.sound().isSilent());
    }

    @Test
    void theLogThresholdsAreTheOnesOfTheConfiguration(@TempDir Path resources) {
        Engine started = start(resources,
                config -> config.setLogLevel(ELogLevel.WARNING).setLogLevel("gl", ELogLevel.DEBUG)
                        .setOpenGLErrorCheck(false));

        assertEquals(ELogLevel.WARNING, started.log().getLevel());
        assertEquals(Map.of("gl", ELogLevel.DEBUG), started.log().categoryLevels());
        assertFalse(started.log().isGLErrorCheck());
        try (Engine.Activation ignored = started.activate()) {
            assertFalse(Logger.isEnabled(ELogLevel.INFO, "resources"));
            assertTrue(Logger.isEnabled(ELogLevel.DEBUG, "gl"));
            assertFalse(Logger.isGLErrorCheck());
        }
    }

    @Test
    void theDurationOfTheStreamedSoundsIsTheOneOfTheConfiguration(@TempDir Path resources) {
        for (float wrong : new float[]{0, -1, Float.NaN})
            assertThrows(IllegalArgumentException.class, () -> new EngineConfig().setSoundStreamSeconds(wrong));
        assertEquals(10, new EngineConfig().getSoundStreamSeconds());
        assertEquals(Float.POSITIVE_INFINITY,
                new EngineConfig().setSoundStreamSeconds(Float.POSITIVE_INFINITY).getSoundStreamSeconds());
        assertEquals(3, start(resources, config -> config.setSoundStreamSeconds(3)).resources().soundStreamSeconds());
    }

    @Test
    void theBudgetOfTheSVGGeometriesIsTheOneOfTheConfiguration(@TempDir Path resources) {
        assertThrows(IllegalArgumentException.class, () -> new EngineConfig().setSVGGeometryBudget(-1));
        assertEquals(64L << 20, new EngineConfig().getSVGGeometryBudget());
        Engine started = start(resources, config -> config.setSVGGeometryBudget(1234));

        assertEquals(1234, started.svgGeometries().budget());
        assertFalse(started.svgGeometries().isClosed());
        engine = null;
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        // Closed at the shutdown: a build that ends later is ignored
        assertTrue(started.svgGeometries().isClosed());
    }

    @Test
    void anInvalidLogLevelOptionIsAProblemOfTheEngine(@TempDir Path resources) {
        System.setProperty(EngineConfig.LOG_LEVEL_PROPERTY, "info,gl=verbose");
        try {
            OutputCapture.errorsOf(() -> start(resources));

            List<LogEntry> warnings = engine.problems().last(ELogLevel.WARNING, 10);
            assertTrue(warnings.stream().anyMatch(entry -> entry.message().contains("gl=verbose")), warnings.toString());
        } finally {
            System.clearProperty(EngineConfig.LOG_LEVEL_PROPERTY);
        }
    }

    @Test
    void ticksAndFramesRunWithoutWindow(@TempDir Path resources) {
        Engine started = start(resources);

        MainLoop.tick(started);
        MainLoop.frame(started, System.nanoTime());
        MainLoop.tick(started);

        assertEquals(2, started.service(COUNTER).updates);
    }

    @Test
    void theEngineIsBoundDuringEachOfItsStepsOnly(@TempDir Path resources) {
        Engine started = start(resources);

        // Between its steps, outside the test kit: another engine may run on the thread
        assertNull(Engine.currentOrNull());
        MainLoop.tick(started);
        assertSame(started, started.service(COUNTER).seen);
        assertNull(Engine.currentOrNull());
        MainLoop.frame(started, System.nanoTime());
        assertNull(Engine.currentOrNull());

        // Activated (a step, a callback of its window, the test kit): its commands and the conveniences see it
        try (Engine.Activation ignored = started.activate()) {
            assertSame(started, Engine.current());
            assertSame(started, Views.current());
            assertTrue(started.commands().execute("test:current").isSuccess());
            assertSame(started, seenByCommand);
            assertEquals(started.time().deltaTime(), GameTime.DeltaTime());
            assertEquals(1f / started.config().getTps(), GameTime.FixedDeltaTime());
            assertEquals(started.time().fixedDeltaTime(), GameTime.FixedDeltaTime());
            assertEquals(started.time().currentTime(), GameTime.CurrentTime());
            // A step inside keeps it, then gives it back
            MainLoop.tick(started);
            assertSame(started, Engine.current());
        }

        engine = null;
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        assertNull(Engine.currentOrNull());
        assertThrows(IllegalStateException.class, Engine::current);
        assertThrows(IllegalStateException.class, GameTime::DeltaTime);
    }

    // A setup that lasts 5 seconds of the clock: the first tick measures from its end, not from the creation
    @Test
    void theFirstTickDoesNotLastTheSetup(@TempDir Path resources) {
        AtomicLong clock = new AtomicLong(1_000_000_000L);
        ServiceKey<CountingService> slow = ServiceKey.of(Identifier.of("slow", "start"), CountingService.class);
        Engine started = start(resources, config -> config.addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "slow";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.services().register(slow, created -> {
                    GameTimeTestAccess.setClock(created.time(), clock::get);
                    clock.addAndGet(5_000_000_000L);
                    return new CountingService();
                });
            }
        }));

        assertEquals(0f, started.time().deltaTime());
        assertEquals(0f, started.time().sinceLastTick());
        // The time of the engine starts at the end of its setup, not before the 5 seconds of the service
        assertEquals(0, started.time().currentTime());
        clock.addAndGet(20_000_000L);
        MainLoop.tick(started);
        assertEquals(0.02f, started.time().deltaTime(), 1e-6);
        assertEquals(0.02, started.time().currentTime(), 1e-9);
    }

    @Test
    void anExceptionOfTheMainThreadIsAnErrorAndTheEngineStillShutsDown(@TempDir Path resources) {
        Engine started = start(resources);
        // Shut down by the loop
        engine = null;

        // An engine of a loop whose tick throws: the loop shuts it down
        EngineLoop loop = new EngineLoop(System::nanoTime, milliseconds -> {});
        CompletableFuture<Integer> exit = loop.launch(new EngineLoop.ILoopEntry() {
            @Override
            public int setup() { return ListError.NO_ERROR; }

            @Override
            public double tickTime() { return 0; }

            @Override
            public double frameTime() { return 0; }

            @Override
            public boolean isStopped() { return false; }

            @Override
            public int exitStatus() { return ListError.NO_ERROR; }

            @Override
            public long tick() { throw new IllegalStateException("main"); }

            @Override
            public long frame(long deadline) { return 0; }

            @Override
            public void secondEnded(int frames, int ticks, long frameNanos, long tickNanos) {}

            @Override
            public int shutdown(int status) { return started.shutdown(status); }

            @Override
            public String name() { return "headless"; }
        });
        loop.run();

        assertEquals(ListError.UNCAUGHT_EXCEPTION, (int) exit.getNow(-1));
        List<LogEntry> errors = started.problems().last(ELogLevel.ERROR, 10);
        assertTrue(errors.stream().anyMatch(entry -> entry.message().startsWith("Uncaught exception on the main thread")
                && entry.error() != null && "main".equals(entry.error().getMessage())), errors.toString());
        // Everything freed: the workers are stopped, the thread is no more bound
        assertEquals(0, Workers.ThreadCount());
        assertNull(Engine.currentOrNull());
    }

    @Test
    void anEngineStoppedByAnInterruptionOfItsLoopExitsWithoutError(@TempDir Path resources) {
        Engine started = start(resources);
        // Shut down by the loop
        engine = null;

        EngineLoop loop = new EngineLoop(System::nanoTime, milliseconds -> {});
        CompletableFuture<Integer> exit = loop.launch(new EngineLoop.ILoopEntry() {
            @Override
            public int setup() { return ListError.NO_ERROR; }

            // A step every millisecond (0 would never let the tick time catch up)
            @Override
            public double tickTime() { return 1_000_000; }

            @Override
            public double frameTime() { return 1_000_000; }

            @Override
            public boolean isStopped() { return false; }

            @Override
            public int exitStatus() { return ListError.NO_ERROR; }

            @Override
            public long tick() {
                Thread.currentThread().interrupt();
                return 0;
            }

            @Override
            public long frame(long deadline) { return 0; }

            @Override
            public void secondEnded(int frames, int ticks, long frameNanos, long tickNanos) {}

            @Override
            public int shutdown(int status) { return started.shutdown(status); }

            @Override
            public String name() { return "headless"; }
        });
        boolean interruptedAfter;
        List<LogEntry> log;
        try {
            log = problemsOf(loop::run);
        } finally {
            // Never leaks to the next test of the thread
            interruptedAfter = Thread.interrupted();
        }

        assertTrue(interruptedAfter);
        assertEquals(ListError.INTERRUPTED, (int) exit.getNow(-1));
        assertTrue(log.stream().anyMatch(entry -> entry.level() == ELogLevel.INFO
                && "Exit asked from outside: thread interrupted, or end of the JVM".equals(entry.message())), log.toString());
        assertTrue(log.stream().noneMatch(entry -> entry.level() == ELogLevel.ERROR), log.toString());
        assertTrue(started.problems().last(ELogLevel.ERROR, 10).isEmpty());
        assertEquals(0, Workers.ThreadCount());
    }

    // ---- Player data at the shutdown ----

    // Holds the only worker until released: the operations of the player data wait behind it
    private static CountDownLatch blockTheWorker() {
        CountDownLatch release = new CountDownLatch(1);
        Workers.Execute(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
        return release;
    }

    private static List<LogEntry> problemsOf(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(action);
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries;
    }

    @Test
    void theShutdownWaitsForASlowWrite(@TempDir Path resources, @TempDir Path player) throws Exception {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setMaxThreads(1));
        assertEquals(player.toAbsolutePath().normalize(), started.playerData().folder());
        CountDownLatch release = blockTheWorker();
        CompletableFuture<Void> written = started.playerData().write("saves/slot1.json", "{\"count\": 1}");

        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            release.countDown();
        });
        releaser.start();
        engine = null;
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        releaser.join(5_000);

        assertTrue(written.isDone() && !written.isCompletedExceptionally());
        assertEquals("{\"count\": 1}", Files.readString(player.resolve("saves/slot1.json")));
        assertTrue(started.problems().last(ELogLevel.ERROR, 10).isEmpty());
    }

    @Test
    void theShutdownOfAnInterruptedThreadStillWaitsForASlowWrite(@TempDir Path resources, @TempDir Path player)
            throws Exception {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setMaxThreads(1));
        CountDownLatch release = blockTheWorker();
        CompletableFuture<Void> written = started.playerData().write("saves/slot1.json", "{\"count\": 1}");

        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(200);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            release.countDown();
        });
        releaser.start();
        engine = null;
        boolean interruptedAfter;
        try {
            // Raised before the shutdown: its waits do not stop at once, the flag is set again at the end
            Thread.currentThread().interrupt();
            assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        } finally {
            // Never leaks to the next test of the thread
            interruptedAfter = Thread.interrupted();
        }
        releaser.join(5_000);

        assertTrue(interruptedAfter);
        assertTrue(written.isDone() && !written.isCompletedExceptionally());
        assertEquals("{\"count\": 1}", Files.readString(player.resolve("saves/slot1.json")));
        assertTrue(started.problems().last(ELogLevel.ERROR, 10).isEmpty());
    }

    @Test
    void anInterruptionDuringTheShutdownDoesNotLoseAWrite(@TempDir Path resources, @TempDir Path player)
            throws Exception {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setMaxThreads(1));
        CountDownLatch release = blockTheWorker();
        CompletableFuture<Void> written = started.playerData().write("saves/slot1.json", "{\"count\": 1}");

        Thread stopping = Thread.currentThread();
        Thread releaser = new Thread(() -> {
            try {
                Thread.sleep(200);
                stopping.interrupt();
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            release.countDown();
        });
        releaser.start();
        engine = null;
        boolean interruptedAfter;
        try {
            assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        } finally {
            // Never leaks to the next test of the thread
            interruptedAfter = Thread.interrupted();
        }
        releaser.join(5_000);

        assertTrue(interruptedAfter);
        assertTrue(written.isDone() && !written.isCompletedExceptionally());
        assertEquals("{\"count\": 1}", Files.readString(player.resolve("saves/slot1.json")));
        assertTrue(started.problems().last(ELogLevel.ERROR, 10).stream()
                .noneMatch(entry -> Logger.CATEGORY_PLAYER_DATA.equals(entry.category())));
    }

    @Test
    void aWriteBlockedPastTheWaitIsAnErrorNamingTheFile(@TempDir Path resources, @TempDir Path player) {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setMaxThreads(1));
        started.setPlayerDataShutdownWait(100);
        // Released by the interruption of the workers, after their own wait
        blockTheWorker();
        started.playerData().write("saves/slot1.json", "{}");

        engine = null;
        List<LogEntry> problems = problemsOf(() -> started.shutdown(ListError.NO_ERROR));

        assertTrue(problems.stream().anyMatch(entry -> entry.level() == ELogLevel.ERROR
                && Logger.CATEGORY_PLAYER_DATA.equals(entry.category())
                && entry.message().contains("saves/slot1.json") && entry.message().contains("100 ms")), problems.toString());
        assertFalse(Files.exists(player.resolve("saves/slot1.json")));
    }

    // A value of the game tweaked by a previous run, kept in tweaks.txt of the player folder
    private static final FloatTweak TWEAKED_SPEED = Tweaks.floatValue("test:headless.speed", 15f);

    @Test
    void theTweakedValuesOfThePreviousRunAreBackInDebugMode(@TempDir Path resources, @TempDir Path player)
            throws IOException {
        Files.writeString(player.resolve("tweaks.txt"), "test:headless.speed = 22\n");
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString())
                .setMode(EEngineMode.DEBUG));
        try (Engine.ThreadBinding ignored = Engine.bind(started)) {
            assertEquals(22f, TWEAKED_SPEED.get());
            assertTrue(TweaksAccess.tweaks().fileText(started).contains("test:headless.speed = 22   # default 15, "),
                    TweaksAccess.tweaks().fileText(started));
        }
    }

    @Test
    void releaseModeNeitherReadsNorWritesTheTweakedValues(@TempDir Path resources, @TempDir Path player)
            throws IOException {
        Files.writeString(player.resolve("tweaks.txt"), "test:headless.speed = 22\n");
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()));
        try (Engine.ThreadBinding ignored = Engine.bind(started)) {
            assertEquals(15f, TWEAKED_SPEED.get(), "the value of the code");
            assertNull(TweaksAccess.tweaks().fileText(started));
            TWEAKED_SPEED.set(30f);
            assertEquals(30f, TWEAKED_SPEED.get(), "set by the code still works");
        }
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        engine = null;
        assertEquals("test:headless.speed = 22\n", Files.readString(player.resolve("tweaks.txt")), "not written");
    }

    @Test
    void anOperationAskedAfterTheShutdownIsRefused(@TempDir Path resources, @TempDir Path player) {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()));
        engine = null;
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));

        List<CompletableFuture<Void>> futures = new ArrayList<>();
        List<LogEntry> problems = problemsOf(() -> {
            futures.add(started.playerData().write("a.txt", "x"));
            futures.add(started.playerData().delete("a.txt"));
        });

        for (CompletableFuture<Void> future : futures)
            assertTrue(future.isCompletedExceptionally());
        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.stream().allMatch(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().contains("a.txt")), problems.toString());
        assertFalse(Files.exists(player.resolve("a.txt")));
        // A refused operation does not start the workers again
        assertEquals(0, Workers.ThreadCount());
    }

    @Test
    void theLogFileIsInTheFolderOfThePlayerAndClosedAfterItsWrites(@TempDir Path resources, @TempDir Path player)
            throws IOException {
        IPlugin saver = new IPlugin() {
            @Override
            public String namespace() {
                return "saver";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.lifecycle().onShutdown(() -> engine.playerData().write("saves/last.json", "{}"));
            }
        };
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setLogFile(true)
                .addPlugin(saver));
        Path latest = player.resolve("logs").resolve("latest.log");
        assertEquals(latest, started.logFile().path());

        // The hook writes through the field: emptied once the engine is shut down
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        engine = null;
        assertNull(started.logFile().path());
        assertTrue(Files.exists(player.resolve("saves/last.json")));
        List<String> lines = Files.readAllLines(latest);
        assertTrue(lines.get(1).endsWith("Start program without window."), lines.get(1));
        // The very last line of the engine
        assertTrue(lines.get(lines.size() - 1).endsWith("Exit without error"), lines.toString());
    }

    // The first line of the log: the game, the engine, Java and the system, with their versions
    @Test
    void theLogStartsWithTheVersions(@TempDir Path resources, @TempDir Path player) throws IOException {
        List<String> lines = logOf(resources, player, "1.6.0-SNAPSHOT");
        assertTrue(lines.get(0).endsWith(" Tanks 1.6.0-SNAPSHOT" + ENGINE_AND_SYSTEM), lines.get(0));
    }

    // No file of a game in the tests of the library: said by this line, not a problem
    @Test
    void theLogOfAGameWithoutVersionSaysIt(@TempDir Path resources, @TempDir Path player) throws IOException {
        List<String> lines = logOf(resources, player, null);
        assertTrue(lines.get(0).endsWith(" Tanks (version unknown)" + ENGINE_AND_SYSTEM), lines.get(0));
        assertTrue(lines.stream().noneMatch(line -> line.contains("WARN")), lines.toString());
    }

    // A WARNING after the two first lines
    @Test
    void aVersionNotReplacedIsAWarningOfTheLog(@TempDir Path resources, @TempDir Path player, @TempDir Path classes)
            throws IOException {
        List<String> lines = logOf(resources, player, null, notReplaced(classes));
        assertTrue(lines.get(0).endsWith(" Tanks (version unknown)" + ENGINE_AND_SYSTEM), lines.get(0));
        assertTrue(lines.get(2).contains("WARN") && lines.get(2).contains("was not replaced by the build"),
                lines.get(2));
    }

    @Test
    void aGameThatGivesItsVersionDoesNotReadTheFile(@TempDir Path resources, @TempDir Path player,
                                                    @TempDir Path classes) throws IOException {
        List<String> lines = logOf(resources, player, "2.0", notReplaced(classes));
        assertTrue(lines.get(0).endsWith(" Tanks 2.0" + ENGINE_AND_SYSTEM), lines.get(0));
        assertTrue(lines.stream().noneMatch(line -> line.contains("WARN")), lines.toString());
    }

    @Test
    void theLogSaysWhereTheDataOfThePlayerIs(@TempDir Path resources, @TempDir Path player) throws IOException {
        List<String> lines = logOf(resources, player, "2.0");
        assertTrue(lines.stream().anyMatch(line -> line.endsWith("The folder of the player is " + player)),
                lines.toString());
    }

    // Left open to the player by mistake: said at the start, and only for a packaged game
    @ParameterizedTest
    @CsvSource({"true, DEBUG, true", "true, RELEASE, false", "false, DEBUG, false"})
    void aPackagedGameInDebugModeIsAWarning(boolean packaged, EEngineMode mode, boolean warned,
                                            @TempDir Path resources, @TempDir Path player) throws IOException {
        System.setProperty(EngineConfig.PACKAGED_PROPERTY, String.valueOf(packaged));
        try {
            Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setLogFile(true)
                    .setMode(mode).setDebugServerPort(0));
            started.shutdown(ListError.NO_ERROR);
            engine = null;
        } finally {
            System.clearProperty(EngineConfig.PACKAGED_PROPERTY);
        }
        List<String> lines = Files.readAllLines(player.resolve("logs").resolve("latest.log"));
        assertEquals(warned, lines.stream().anyMatch(line -> line.contains("WARN") && line.contains("debug mode")),
                lines.toString());
    }

    // The file of a game whose IDE did not replace the version
    private static BuildVersions.Found notReplaced(Path classes) throws IOException {
        Path file = classes.resolve("META-INF/mightylib/game.properties");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "version=@project.version@");
        try (URLClassLoader loader = new URLClassLoader(new URL[]{classes.toUri().toURL()}, null)) {
            return BuildVersionsTestAccess.readGame(loader);
        }
    }

    private static final String ENGINE_AND_SYSTEM = ", MightyLibrary " + BuildVersions.Engine().version() + ", Java "
            + System.getProperty("java.version") + ", " + System.getProperty("os.name");

    // The log file of the game Tanks of this version, started then stopped
    private List<String> logOf(Path resources, Path player, String version) throws IOException {
        return logOf(resources, player, version, null);
    }

    // Null: the file of the version of the classpath
    private List<String> logOf(Path resources, Path player, String version, BuildVersions.Found file)
            throws IOException {
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setLogFile(true)
                .setProjectName("Tanks").setProjectVersion(version).setBuildVersion(file));
        assertEquals(version != null, started.projectVersion().isKnown());
        started.shutdown(ListError.NO_ERROR);
        engine = null;
        return Files.readAllLines(player.resolve("logs").resolve("latest.log"));
    }

    @Test
    void theLaunchOptionTurnsTheLogFileOff(@TempDir Path resources, @TempDir Path player) {
        System.setProperty(EngineConfig.LOG_FILE_PROPERTY, "false");
        try {
            Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).setLogFile(true));
            assertNull(started.logFile());
            assertFalse(Files.exists(player.resolve("logs")));
        } finally {
            System.clearProperty(EngineConfig.LOG_FILE_PROPERTY);
        }
    }

    // The hooks of the plugins, the scenes and the services are released before the wait: they still write
    @Test
    void aHookOfTheShutdownStillWrites(@TempDir Path resources, @TempDir Path player) throws IOException {
        IPlugin saver = new IPlugin() {
            @Override
            public String namespace() {
                return "saver";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.lifecycle().onShutdown(() -> engine.playerData().write("saves/last.json", "{}"));
            }
        };
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).addPlugin(saver));
        assertEquals(ListError.NO_ERROR, started.shutdown(ListError.NO_ERROR));
        engine = null;

        assertEquals("{}", Files.readString(player.resolve("saves/last.json")));
    }

    private static final Option<Integer> LIVES = Option.integer("options:lives", 3, 1, 9);

    // A plugin that only declares options
    private static IPlugin options(Consumer<OptionsSection> register) {
        return new IPlugin() {
            @Override
            public String namespace() {
                return "options";
            }

            @Override
            public void register(EngineRegistry registry) {
                register.accept(registry.options());
            }
        };
    }

    @Test
    void theOptionsComeBackAtTheNextStart(@TempDir Path resources, @TempDir Path player) {
        Consumer<EngineConfig> withLives = config -> config.setPlayerDataFolder(player.toString())
                .addPlugin(options(section -> section.register(LIVES)));
        EngineConfig config = new EngineConfig();
        withLives.accept(config);
        Engine first = HeadlessEngineTestAccess.start(config, resources, true);
        assertEquals(3, first.options().get(LIVES));
        first.options().set(LIVES, 5);
        assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(first));

        assertEquals(5, start(resources, withLives).options().get(LIVES));
        assertThrows(IllegalStateException.class, () -> new Engine(new EngineConfig()).options());
    }

    // The effects find the services, before the resources are loaded; a hook reads options already applied
    @Test
    void theOptionsAreAppliedBeforeTheLoadingAndTheHooks(@TempDir Path resources, @TempDir Path player) {
        List<String> calls = new ArrayList<>();
        IPlugin game = new IPlugin() {
            @Override
            public String namespace() {
                return "options";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.lifecycle().onStarted(() -> calls.add("started"));
                registry.options().register(LIVES, (started, value) -> {
                    assertNotNull(started.sound());
                    assertNull(started.sceneManager());
                    calls.add("lives " + value + (started.resources().isInitialized() ? " loaded" : ""));
                });
            }
        };
        Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString()).addPlugin(game));
        assertEquals(List.of("lives 3", "started"), calls);
        started.options().set(LIVES, 4);
        assertEquals(List.of("lives 3", "started", "lives 4 loaded"), calls);
    }

    @Test
    void twoEnginesHaveTheirOwnOptions(@TempDir Path resources, @TempDir Path player, @TempDir Path otherPlayer) {
        Engine other = HeadlessEngineTestAccess.start(new EngineConfig().setPlayerDataFolder(otherPlayer.toString())
                .addPlugin(options(section -> section.register(LIVES))), resources, true);
        try {
            Engine started = start(resources, config -> config.setPlayerDataFolder(player.toString())
                    .addPlugin(options(section -> section.register(LIVES))));
            started.options().set(LIVES, 5);
            other.options().set(LIVES, 7);
            assertEquals(5, started.options().get(LIVES));
            assertEquals(7, other.options().get(LIVES));
        } finally {
            HeadlessEngineTestAccess.shutdown(other);
        }
    }

    private static final PlayerCounter WINS = PlayerCounter.of("prizes:wins");
    private static final Achievement FIRST_WIN = Achievement.counted("prizes:first_win", WINS, 1);
    private static final Achievement THREE_WINS = Achievement.counted("prizes:three_wins", WINS, 3);
    private static final Achievement SECRET = Achievement.of("prizes:secret");

    private static IPlugin prizes(Consumer<EngineRegistry> register) {
        return new IPlugin() {
            @Override
            public String namespace() {
                return "prizes";
            }

            @Override
            public void register(EngineRegistry registry) {
                register.accept(registry);
            }
        };
    }

    // The role of a platform (Steam): it reads what the player already has, then listens
    private static final class FakePlatform implements IPlugin {
        final Set<Achievement> sent = new LinkedHashSet<>();
        final List<String> calls = new ArrayList<>();
        // Given once it exists
        private Engine engine;

        @Override
        public String namespace() {
            return "platform";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.lifecycle().onStarted(() -> {
                engine = Engine.current();
                for (Achievement achievement : engine.achievements().list()) {
                    if (engine.achievements().isUnlocked(achievement))
                        send("had", achievement);
                }
            });
            registry.achievements().onUnlocked(achievement -> send("got", achievement));
        }

        private void send(String how, Achievement achievement) {
            calls.add(how + " " + achievement.identifier().path());
            sent.add(achievement);
        }
    }

    // A platform installed after the first run, by the public API alone, gets every achievement; one added by the update
    // is unlocked before the hooks of the start
    @Test
    void aPlatformReceivesTheAchievementsOfBeforeIt(@TempDir Path resources, @TempDir Path player) {
        EngineConfig config = new EngineConfig().setPlayerDataFolder(player.toString())
                .addPlugin(prizes(registry -> registry.achievements().register(FIRST_WIN, SECRET)));
        Engine first = HeadlessEngineTestAccess.start(config, resources, true);
        first.achievements().add(WINS, 1);
        first.achievements().add(WINS, 2);
        assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(first));

        FakePlatform platform = new FakePlatform();
        Engine started = start(resources, next -> next.setPlayerDataFolder(player.toString()).addPlugin(prizes(
                registry -> registry.achievements().register(FIRST_WIN, THREE_WINS, SECRET))).addPlugin(platform));
        assertEquals(List.of("got three_wins", "had first_win", "had three_wins"), platform.calls);
        started.achievements().unlock(SECRET);
        assertEquals(Set.of(FIRST_WIN, THREE_WINS, SECRET), platform.sent);
        assertThrows(IllegalStateException.class, () -> new Engine(new EngineConfig()).achievements());
    }

    @Test
    void aHookOfTheShutdownStillCounts(@TempDir Path resources, @TempDir Path player) {
        EngineConfig config = new EngineConfig().setPlayerDataFolder(player.toString()).addPlugin(prizes(registry -> {
            registry.achievements().register(FIRST_WIN, THREE_WINS);
            registry.lifecycle().onShutdown(() -> Engine.current().achievements().add(WINS, 2));
        }));
        assertEquals(ListError.NO_ERROR,
                HeadlessEngineTestAccess.shutdown(HeadlessEngineTestAccess.start(config, resources, true)));

        Engine started = start(resources, next -> next.setPlayerDataFolder(player.toString())
                .addPlugin(prizes(registry -> registry.achievements().register(FIRST_WIN, THREE_WINS))));
        assertEquals(2, started.achievements().value(WINS));
        assertTrue(started.achievements().isUnlocked(FIRST_WIN));
    }
}
