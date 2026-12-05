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
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The thresholds and the GL error check of the log are the ones of each engine: a message sent on a thread of an engine
// uses the ones of that engine; without engine, it passes when one running engine lets it pass (DEFAULT_LEVEL when
// none runs). Two engines without window, each bound to its own thread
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

    private static final class Recorder implements ILogListener {
        private final ConcurrentLinkedQueue<LogEntry> entries = new ConcurrentLinkedQueue<>();

        @Override
        public void onLog(LogEntry entry) {
            entries.add(entry);
        }

        List<String> messages() {
            return entries.stream().filter(entry -> CATEGORY.equals(entry.category())).map(LogEntry::message)
                    .collect(Collectors.toList());
        }
    }
}
