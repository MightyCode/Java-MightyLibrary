package io.github.mightycode.mightylib.utils;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

class LoggerTest {
    // Unique category: problems sent by other code of the process are not counted
    private static final String CATEGORY = "logger-test";

    private final List<ILogListener> added = new ArrayList<>();

    @AfterEach
    void removeListeners() {
        for (ILogListener listener : added)
            Logger.RemoveListener(listener);
        Logger.ResetLevels();
    }

    @Test
    void levelsAreOrderedFromTheMostVerbose() {
        assertArrayEquals(new ELogLevel[] {ELogLevel.DEBUG, ELogLevel.INFO, ELogLevel.WARNING, ELogLevel.ERROR},
                ELogLevel.values());
        assertTrue(ELogLevel.ERROR.isAtLeast(ELogLevel.WARNING));
        assertTrue(ELogLevel.INFO.isAtLeast(ELogLevel.INFO));
        assertFalse(ELogLevel.DEBUG.isAtLeast(ELogLevel.INFO));
        assertFalse(ELogLevel.INFO.isProblem());
        assertTrue(ELogLevel.WARNING.isProblem());
        assertEquals(ELogLevel.WARNING, ELogLevel.parse(" warn "));
        assertEquals(ELogLevel.DEBUG, ELogLevel.parse("Debug"));
        assertNull(ELogLevel.parse("verbose"));
        assertNull(ELogLevel.parse(null));
    }

    @Test
    void infoAndDebugGoToTheStandardOutputDebugIsOffByDefault() {
        assertEquals(ELogLevel.INFO, Logger.GetLevel());
        Recorder recorder = record();
        String[] err = new String[1];
        String out = OutputCapture.of(() -> err[0] = OutputCapture.errorsOf(() -> {
            Logger.Info(CATEGORY, "started");
            Logger.Debug(CATEGORY, "detail");
        }));

        assertEquals("--started" + System.lineSeparator(), out);
        assertEquals("", err[0]);
        List<LogEntry> entries = recorder.entries();
        assertEquals(1, entries.size());
        assertEquals(ELogLevel.INFO, entries.get(0).level());
    }

    @Test
    void underTheGlobalThresholdNothingIsPrintedNorSent() {
        Recorder recorder = record();
        Logger.SetLevel(ELogLevel.ERROR);
        String[] err = new String[1];
        String out = OutputCapture.of(() -> err[0] = OutputCapture.errorsOf(() -> {
            Logger.Info(CATEGORY, "info");
            Logger.Warn(CATEGORY, "warning");
            Logger.Error(CATEGORY, "error");
        }));

        assertEquals("", out);
        assertEquals("--error" + System.lineSeparator(), err[0]);
        assertEquals(List.of("error"), messages(recorder));
    }

    @Test
    void aWarningUnderItsThresholdStillReachesTheListenersOfProblems() {
        Recorder recorder = record();
        List<LogEntry> problems = new ArrayList<>();
        add(new ILogListener() {
            @Override
            public void onLog(LogEntry entry) {
                problems.add(entry);
            }

            @Override
            public boolean receivesAllProblems() {
                return true;
            }
        });
        Logger.SetLevel(CATEGORY, ELogLevel.ERROR);
        String[] err = new String[1];
        String out = OutputCapture.of(() -> err[0] = OutputCapture.errorsOf(() -> {
            Logger.Info(CATEGORY, "info");
            Logger.Warn(CATEGORY, "warning");
        }));

        // Neither printed nor given to the other listeners
        assertEquals("", out);
        assertEquals("", err[0]);
        assertTrue(recorder.entries().isEmpty());
        // The problem only, not the information
        assertEquals(1, problems.size());
        assertEquals(ELogLevel.WARNING, problems.get(0).level());
        assertEquals("warning", problems.get(0).message());
    }

    @Test
    void aCategoryThresholdThenBackToTheGlobalOne() {
        Recorder recorder = record();
        Logger.SetLevel(CATEGORY, ELogLevel.DEBUG);
        assertEquals(ELogLevel.DEBUG, Logger.GetLevel(CATEGORY));
        assertEquals(ELogLevel.INFO, Logger.GetLevel("other"));
        assertEquals(1, Logger.CategoryLevels().size());
        OutputCapture.of(() -> {
            Logger.Debug(CATEGORY, "seen");
            Logger.Debug("other", "dropped");
        });
        assertEquals(List.of("seen"), messages(recorder));

        // The category takes the global threshold again, whatever it is now
        Logger.SetLevel(CATEGORY, null);
        Logger.SetLevel(ELogLevel.WARNING);
        assertEquals(ELogLevel.WARNING, Logger.GetLevel(CATEGORY));
        OutputCapture.of(() -> Logger.Info(CATEGORY, "dropped too"));
        assertEquals(List.of("seen"), messages(recorder));

        Logger.SetLevel(CATEGORY, ELogLevel.ERROR);
        Logger.ResetLevels();
        assertEquals(Logger.DEFAULT_LEVEL, Logger.GetLevel(CATEGORY));
        assertTrue(Logger.CategoryLevels().isEmpty());
    }

    @Test
    void isEnabledFollowsTheThresholds() {
        assertTrue(Logger.isEnabled(ELogLevel.INFO, CATEGORY));
        assertFalse(Logger.isEnabled(ELogLevel.DEBUG, CATEGORY));
        Logger.SetLevel(CATEGORY, ELogLevel.DEBUG);
        assertTrue(Logger.isEnabled(ELogLevel.DEBUG, CATEGORY));
        assertFalse(Logger.isEnabled(ELogLevel.DEBUG, "other"));
        Logger.SetLevel(ELogLevel.ERROR);
        // ERROR always passes: no threshold is above it
        assertTrue(Logger.isEnabled(ELogLevel.ERROR, "other"));
        assertFalse(Logger.isEnabled(ELogLevel.WARNING, "other"));
        // A null category is refused, with or without category thresholds
        assertThrows(NullPointerException.class, () -> Logger.isEnabled(ELogLevel.INFO, null));
        Logger.ResetLevels();
        assertThrows(NullPointerException.class, () -> Logger.isEnabled(ELogLevel.INFO, null));
    }

    private static List<String> messages(Recorder recorder) {
        return recorder.entries().stream().map(LogEntry::message).collect(Collectors.toList());
    }

    private Recorder record() {
        Recorder recorder = new Recorder();
        add(recorder);
        return recorder;
    }

    private void add(ILogListener listener) {
        added.add(listener);
        Logger.AddListener(listener);
    }

    @Test
    void levelsCategoryAndMessage() {
        Recorder recorder = record();
        OutputCapture.errorsOf(() -> {
            Logger.Error(CATEGORY, "first");
            Logger.Warn(CATEGORY, "second");
        });

        List<LogEntry> entries = recorder.entries();
        assertEquals(2, entries.size());
        assertEquals(ELogLevel.ERROR, entries.get(0).level());
        assertEquals("first", entries.get(0).message());
        assertNull(entries.get(0).error());
        assertEquals(ELogLevel.WARNING, entries.get(1).level());
        assertEquals(CATEGORY, entries.get(1).category());
        assertEquals(Thread.currentThread().getName(), entries.get(1).thread());
        assertNotNull(entries.get(1).time());
    }

    @Test
    void removedListenerReceivesNothing() {
        Recorder recorder = record();
        assertTrue(Logger.RemoveListener(recorder));
        assertFalse(Logger.RemoveListener(recorder));

        OutputCapture.errorsOf(() -> Logger.Error(CATEGORY, "nobody"));
        assertTrue(recorder.entries().isEmpty());
    }

    @Test
    void logExceptionIsAnEngineErrorWithItsException() {
        Recorder recorder = new Recorder();
        add(recorder);
        IllegalStateException boom = new IllegalStateException("boom");
        OutputCapture.errorsOf(() -> Logger.LogException("Hook failed", boom));

        List<LogEntry> entries = recorder.all().stream()
                .filter(entry -> entry.error() == boom).collect(Collectors.toList());
        assertEquals(1, entries.size());
        assertEquals(ELogLevel.ERROR, entries.get(0).level());
        assertEquals(Logger.CATEGORY_ENGINE, entries.get(0).category());
        assertEquals("Hook failed", entries.get(0).message());
    }

    @Test
    void printedLinesAreUnchanged() {
        String plain = OutputCapture.errorsOf(() -> Logger.Warn(CATEGORY, "Unknown property 'x'"));
        assertEquals("--Unknown property 'x'" + System.lineSeparator(), plain);

        String withException = OutputCapture.errorsOf(
                () -> Logger.LogException("Hook failed", new IllegalStateException("boom")));
        String[] lines = withException.split("\\R");
        assertEquals("--Hook failed: java.lang.IllegalStateException: boom", lines[0]);
        assertEquals("java.lang.IllegalStateException: boom", lines[1]);
        assertTrue(lines[2].trim().startsWith("at "), lines[2]);
    }

    @Test
    void entriesFromSeveralThreads() throws InterruptedException {
        Recorder recorder = record();
        int threads = 4;
        int perThread = 200;
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        String output = OutputCapture.errorsOf(() -> {
            for (int t = 0; t < threads; ++t) {
                Thread thread = new Thread(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < perThread; ++i)
                            Logger.Warn(CATEGORY, "from worker");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                }, "logger-test-" + t);
                thread.start();
            }
            start.countDown();
            try {
                assertTrue(done.await(10, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });

        List<LogEntry> entries = recorder.entries();
        assertEquals(threads * perThread, entries.size());
        assertEquals(threads, entries.stream().map(LogEntry::thread).distinct().count());
        assertEquals(threads * perThread, OutputCapture.lines(output.trim()));
    }

    @Test
    void throwingListenerIsRemovedWithoutLoop() {
        Recorder recorder = record();
        int[] calls = new int[1];
        ILogListener throwing = entry -> {
            calls[0]++;
            throw new IllegalStateException("listener bug");
        };
        add(throwing);

        String output = OutputCapture.errorsOf(() -> {
            Logger.Error(CATEGORY, "one");
            Logger.Error(CATEGORY, "two");
        });

        assertEquals(1, calls[0]);
        assertFalse(Logger.RemoveListener(throwing));
        // The other listener still receives both, and the listener's failure is not a problem of the channel
        assertEquals(2, recorder.entries().size());
        assertEquals(0, recorder.all().stream().filter(entry -> entry.message().contains("listener")).count());
        assertTrue(output.contains("--Log listener removed, it threw: java.lang.IllegalStateException: listener bug"));
    }

    @Test
    void listenerThatLogsDoesNotLoop() {
        Recorder recorder = record();
        ILogListener relogging = entry -> {
            if (CATEGORY.equals(entry.category()))
                Logger.Error(CATEGORY, "again");
        };
        add(relogging);

        String output = OutputCapture.errorsOf(() -> Logger.Error(CATEGORY, "once"));

        assertEquals(1, recorder.entries().size());
        // Printed, never sent
        assertTrue(output.contains("--again"));
    }

    private static final class Recorder implements ILogListener {
        private final ConcurrentLinkedQueue<LogEntry> entries = new ConcurrentLinkedQueue<>();

        @Override
        public void onLog(LogEntry entry) {
            entries.add(entry);
        }

        List<LogEntry> all() {
            return new ArrayList<>(entries);
        }

        List<LogEntry> entries() {
            return entries.stream().filter(entry -> CATEGORY.equals(entry.category())).collect(Collectors.toList());
        }
    }
}
