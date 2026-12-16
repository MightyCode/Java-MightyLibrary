package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The thresholds, the GL error check and the listeners of the log are the ones of each engine: a message sent on a
// thread of an engine uses the thresholds of that engine and reaches its listeners, then the ones of the process;
// without engine, it reaches each running engine under its thresholds and is printed when one lets it pass
// (DEFAULT_LEVEL when none runs). Two engines without window, each bound to its own thread
class EngineLogTest {
    // Unique category: the messages of other code of the process are not counted
    private static final String CATEGORY = "engine-log-test";
    private static final long WAIT_SECONDS = 10;

    @TempDir
    Path resources;

    private final List<Engine> started = new ArrayList<>();
    private final List<ExecutorService> threads = new ArrayList<>();
    private final Recorder recorder = new Recorder();

    @AfterEach
    void stop() {
        Logger.RemoveListener(recorder);
        for (ExecutorService thread : threads)
            thread.shutdownNow();
        for (Engine engine : started)
            engine.shutdown(ListError.NO_ERROR);
    }

    private Engine start(Path player, ELogLevel level) {
        Engine engine = new Engine(new EngineConfig().setResourcesFolder(resources.toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setLogLevel(level));
        // Silent sound
        engine.setUnderTest(false);
        started.add(engine);
        assertEquals(ListError.NO_ERROR, engine.setupHeadless(new HeadlessEngineTest.RecordingSink()));
        return engine;
    }

    // The code on a thread of its own, bound to the engine (null: without engine)
    private <T> T on(Engine engine, Callable<T> code) throws Exception {
        ExecutorService thread = Executors.newSingleThreadExecutor(task -> {
            Thread created = new Thread(task, "engine-log-test-" + threads.size());
            created.setDaemon(true);
            return created;
        });
        threads.add(thread);
        return thread.submit(() -> {
            if (engine == null)
                return code.call();
            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                return code.call();
            }
        }).get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    private static Void send(String message, ELogLevel level) {
        OutputCapture.of(() -> OutputCapture.errorsOf(() -> Logger.Log(level, CATEGORY, message, null)));
        return null;
    }

    @Test
    void eachEngineUsesItsOwnThresholds(@TempDir Path playerA, @TempDir Path playerB) throws Exception {
        Engine quiet = start(playerA, ELogLevel.WARNING);
        Engine verbose = start(playerB, ELogLevel.DEBUG);
        Logger.AddListener(recorder);

        assertFalse(on(quiet, () -> Logger.isEnabled(ELogLevel.INFO, CATEGORY)));
        assertTrue(on(verbose, () -> Logger.isEnabled(ELogLevel.DEBUG, CATEGORY)));
        on(quiet, () -> send("dropped by the quiet engine", ELogLevel.INFO));
        on(verbose, () -> send("shown by the verbose engine", ELogLevel.DEBUG));
        assertEquals(List.of("shown by the verbose engine"), recorder.messages());

        // A threshold changed in one engine only
        quiet.log().setLevel(CATEGORY, ELogLevel.DEBUG);
        assertTrue(on(quiet, () -> Logger.isEnabled(ELogLevel.DEBUG, CATEGORY)));
        verbose.log().setLevel(ELogLevel.ERROR);
        assertFalse(on(verbose, () -> Logger.isEnabled(ELogLevel.WARNING, CATEGORY)));
        assertEquals(ELogLevel.WARNING, quiet.log().getLevel());
    }

    @Test
    void theCategoriesSeenAreTheOnesOfEachEngine(@TempDir Path playerA, @TempDir Path playerB) throws Exception {
        Engine first = start(playerA, ELogLevel.INFO);
        Engine second = start(playerB, ELogLevel.INFO);

        on(first, () -> send("seen by the first", ELogLevel.INFO));
        assertTrue(first.log().knownCategories().contains(CATEGORY));
        assertFalse(second.log().knownCategories().contains(CATEGORY));
    }

    @Test
    void theGLErrorCheckIsTheOneOfTheEngineTrueWithoutEngine(@TempDir Path playerA, @TempDir Path playerB)
            throws Exception {
        Engine unchecked = start(playerA, ELogLevel.INFO);
        Engine checked = start(playerB, ELogLevel.INFO);
        unchecked.log().setGLErrorCheck(false);
        checked.log().setGLErrorCheck(true);

        assertFalse(on(unchecked, Logger::isGLErrorCheck));
        assertTrue(on(checked, Logger::isGLErrorCheck));
        assertTrue(on(null, Logger::isGLErrorCheck));
    }

    @Test
    void withoutEngineAMessagePassesWhenOneRunningEngineLetsItPass(@TempDir Path playerA, @TempDir Path playerB)
            throws Exception {
        Engine first = start(playerA, ELogLevel.WARNING);
        Engine second = start(playerB, ELogLevel.ERROR);
        Logger.AddListener(recorder);

        assertFalse(on(null, () -> Logger.isEnabled(ELogLevel.INFO, CATEGORY)));
        assertTrue(on(null, () -> Logger.isEnabled(ELogLevel.WARNING, CATEGORY)));
        on(null, () -> send("dropped by both", ELogLevel.INFO));
        assertTrue(recorder.messages().isEmpty());

        second.log().setLevel(CATEGORY, ELogLevel.DEBUG);
        assertTrue(on(null, () -> Logger.isEnabled(ELogLevel.DEBUG, CATEGORY)));
        on(null, () -> send("passed by the second", ELogLevel.DEBUG));
        assertEquals(List.of("passed by the second"), recorder.messages());
        // Seen by the engine that let it pass only
        assertTrue(second.log().knownCategories().contains(CATEGORY));
        assertFalse(first.log().knownCategories().contains(CATEGORY));
    }

    @Test
    void withoutRunningEngineTheDefaultThreshold() throws Exception {
        assertEquals(0, EngineProcess.runningEnginesArray().length, "an engine of another test still runs");
        assertTrue(on(null, () -> Logger.isEnabled(Logger.DEFAULT_LEVEL, CATEGORY)));
        assertFalse(on(null, () -> Logger.isEnabled(ELogLevel.DEBUG, CATEGORY)));
    }

    @Test
    void isEnabledAllocatesNothing(@TempDir Path playerA, @TempDir Path playerB) throws Exception {
        Engine engine = start(playerA, ELogLevel.INFO);
        engine.log().setLevel("gl", ELogLevel.DEBUG);
        start(playerB, ELogLevel.WARNING);

        Allocations.assertNoAllocationPerOperation(count -> {
            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                for (int i = 0; i < count; ++i)
                    Logger.isEnabled(ELogLevel.DEBUG, CATEGORY);
            }
        }, 10_000);
        on(null, () -> {
            Allocations.assertNoAllocationPerOperation(count -> {
                for (int i = 0; i < count; ++i)
                    Logger.isEnabled(ELogLevel.DEBUG, CATEGORY);
            }, 10_000);
            return null;
        });
    }

    // ---- Lines ----

    @Test
    void withOneEngineTheLineIsUnchanged(@TempDir Path player) throws Exception {
        Engine engine = start(player, ELogLevel.INFO);
        assertEquals("--alone" + System.lineSeparator(),
                on(engine, () -> OutputCapture.of(() -> Logger.Info(CATEGORY, "alone"))));
        assertEquals("--from the game" + System.lineSeparator(),
                on(null, () -> OutputCapture.errorsOf(() -> Logger.Warn(CATEGORY, "from the game"))));
    }

    @Test
    void fromTwoEnginesTheLineNamesItsEngine(@TempDir Path playerA, @TempDir Path playerB) throws Exception {
        Engine first = start(playerA, ELogLevel.INFO);
        Engine second = new Engine(new EngineConfig().setResourcesFolder(resources.toString())
                .setPlayerDataFolder(playerB.toString()).setLogFile(false).setProjectName(first.name()));
        second.setUnderTest(false);
        started.add(second);
        assertEquals(ListError.NO_ERROR, second.setupHeadless(new HeadlessEngineTest.RecordingSink()));

        assertEquals("--[" + first.name() + "] information" + System.lineSeparator(),
                on(first, () -> OutputCapture.of(() -> Logger.Info(CATEGORY, "information"))));
        assertEquals("--[" + first.name() + "#2] warning" + System.lineSeparator(),
                on(second, () -> OutputCapture.errorsOf(() -> Logger.Warn(CATEGORY, "warning"))));
        assertEquals("--[no engine] from the game" + System.lineSeparator(),
                on(null, () -> OutputCapture.errorsOf(() -> Logger.Warn(CATEGORY, "from the game"))));

        String[] withError = on(second, () -> OutputCapture.errorsOf(
                () -> Logger.Error(CATEGORY, "failed", new IllegalStateException("boom")))).split("\\R");
        assertEquals("--[" + second.name() + "] failed: java.lang.IllegalStateException: boom", withError[0]);
    }

    // ---- Listeners ----

    @Test
    void eachEngineGivesItsEntriesToItsOwnListenersThenToTheProcess(@TempDir Path playerA, @TempDir Path playerB)
            throws Exception {
        Engine first = start(playerA, ELogLevel.INFO);
        Engine second = start(playerB, ELogLevel.INFO);
        Recorder ofFirst = new Recorder(false);
        Recorder ofSecond = new Recorder(false);
        first.log().addListener(ofFirst);
        second.log().addListener(ofSecond);
        Logger.AddListener(recorder);

        on(first, () -> send("from the first", ELogLevel.INFO));
        on(second, () -> send("from the second", ELogLevel.WARNING));

        assertEquals(List.of("from the first"), ofFirst.messages());
        assertEquals(List.of("from the second"), ofSecond.messages());
        assertEquals(List.of("from the first", "from the second"), recorder.messages());
        assertEquals(List.of(first.name(), second.name()), recorder.engines());
        assertTrue(ofFirst.entries().get(0).thread().startsWith("engine-log-test-"), ofFirst.entries().toString());

        assertTrue(first.log().removeListener(ofFirst));
        assertFalse(first.log().removeListener(ofFirst));
        on(first, () -> send("after removal", ELogLevel.INFO));
        assertEquals(List.of("from the first"), ofFirst.messages());
    }

    @Test
    void anEntryWithoutEngineReachesEachRunningEngineUnderItsThresholds(@TempDir Path playerA, @TempDir Path playerB)
            throws Exception {
        Engine quiet = start(playerA, ELogLevel.ERROR);
        Engine verbose = start(playerB, ELogLevel.INFO);
        Recorder ofQuiet = new Recorder(false);
        Recorder problemsOfQuiet = new Recorder(true);
        Recorder ofVerbose = new Recorder(false);
        quiet.log().addListener(ofQuiet);
        quiet.log().addListener(problemsOfQuiet);
        verbose.log().addListener(ofVerbose);
        Logger.AddListener(recorder);

        on(null, () -> send("information", ELogLevel.INFO));
        on(null, () -> send("warning", ELogLevel.WARNING));

        // Under the threshold of the quiet engine: its listeners of problems only, the warning only
        assertTrue(ofQuiet.messages().isEmpty());
        assertEquals(List.of("warning"), problemsOfQuiet.messages());
        assertEquals(List.of("information", "warning"), ofVerbose.messages());
        // Printed once: the process sees each entry once, without engine
        assertEquals(List.of("information", "warning"), recorder.messages());
        assertEquals(Arrays.asList(null, null), recorder.engines());
    }

    @Test
    void aThrowingListenerIsRemovedFromItsListOnly(@TempDir Path playerA, @TempDir Path playerB) throws Exception {
        Engine first = start(playerA, ELogLevel.INFO);
        Engine second = start(playerB, ELogLevel.INFO);
        Recorder ofFirst = new Recorder(false);
        ILogListener throwing = entry -> {
            if (CATEGORY.equals(entry.category()))
                throw new IllegalStateException("listener bug");
        };
        first.log().addListener(throwing);
        first.log().addListener(ofFirst);
        second.log().addListener(throwing);

        String printed = on(first, () -> OutputCapture.errorsOf(() -> Logger.Error(CATEGORY, "one")));
        on(first, () -> send("two", ELogLevel.ERROR));

        assertTrue(printed.contains("--Log listener removed, it threw: java.lang.IllegalStateException: listener bug"),
                printed);
        assertFalse(first.log().removeListener(throwing));
        assertTrue(second.log().removeListener(throwing));
        // The other listener of the engine still receives both
        assertEquals(List.of("one", "two"), ofFirst.messages());
    }

    @Test
    void aListenerOfAnEngineThatLogsDoesNotLoop(@TempDir Path player) throws Exception {
        Engine engine = start(player, ELogLevel.INFO);
        Recorder ofEngine = new Recorder(false);
        engine.log().addListener(ofEngine);
        engine.log().addListener(entry -> {
            if (CATEGORY.equals(entry.category()))
                Logger.Error(CATEGORY, "again");
        });

        String printed = on(engine, () -> OutputCapture.errorsOf(() -> Logger.Error(CATEGORY, "once")));

        assertEquals(List.of("once"), ofEngine.messages());
        // Printed, never sent
        assertTrue(printed.contains("--again"), printed);
    }

    // A problem under its threshold reaches the listeners of problems only: with none, it allocates nothing
    @Test
    void aDroppedMessageAllocatesNothingWithoutListener() throws Exception {
        Engine bare = new Engine(new EngineConfig());
        bare.log().setLevel(ELogLevel.ERROR);
        Allocations.assertNoAllocationPerOperation(count -> {
            try (Engine.ThreadBinding ignored = Engine.bind(bare)) {
                for (int i = 0; i < count; ++i) {
                    Logger.Warn(CATEGORY, "dropped");
                    Logger.Debug(CATEGORY, "dropped");
                }
            }
        }, 10_000);

        assertEquals(0, EngineProcess.runningEnginesArray().length, "an engine of another test still runs");
        on(null, () -> {
            Allocations.assertNoAllocationPerOperation(count -> {
                for (int i = 0; i < count; ++i)
                    Logger.Debug(CATEGORY, "dropped");
            }, 10_000);
            return null;
        });
    }

    private static final class Recorder implements ILogListener {
        private final ConcurrentLinkedQueue<LogEntry> entries = new ConcurrentLinkedQueue<>();
        private final boolean allProblems;

        Recorder() {
            this(false);
        }

        Recorder(boolean allProblems) {
            this.allProblems = allProblems;
        }

        @Override
        public void onLog(LogEntry entry) {
            entries.add(entry);
        }

        @Override
        public boolean receivesAllProblems() {
            return allProblems;
        }

        List<LogEntry> entries() {
            return entries.stream().filter(entry -> CATEGORY.equals(entry.category())).collect(Collectors.toList());
        }

        List<String> messages() {
            return entries().stream().map(LogEntry::message).collect(Collectors.toList());
        }

        List<String> engines() {
            return entries().stream().map(LogEntry::engine).collect(Collectors.toList());
        }
    }
}
