package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The engine starts the pool with its maxThreads: a pool of another size made before (first use without engine) is an
// ERROR, the same size nothing
class WorkersStartTest {
    private final List<LogEntry> entries = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entries::add;

    @BeforeEach
    void noPool() {
        Workers.stop();
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopPool() {
        Logger.RemoveListener(listener);
        Workers.stop();
    }

    private List<LogEntry> workerErrors() {
        return entries.stream().filter(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().startsWith("Workers:")).collect(Collectors.toList());
    }

    @Test
    void aLazyPoolThenAStartOfAnotherSizeIsAnError() throws Exception {
        Workers.run(() -> { }).get();
        int lazy = Workers.getThreadCount();
        assertTrue(lazy >= 1);

        OutputCapture.errorsOf(() -> Workers.start(lazy + 3));
        List<LogEntry> errors = workerErrors();
        assertEquals(1, errors.size(), entries.toString());
        assertTrue(errors.get(0).message().contains(lazy + " thread(s) already exists, " + (lazy + 3) + " asked"),
                errors.get(0).message());
        // Kept
        assertEquals(lazy, Workers.getThreadCount());
    }

    @Test
    void theSameSizeOrAFirstStartIsNothing() {
        Workers.start(3);
        assertEquals(3, Workers.getThreadCount());
        Workers.start(3);
        // 0 or less counts as 1
        Workers.stop();
        Workers.start(0);
        Workers.start(1);
        assertEquals(1, Workers.getThreadCount());
        assertTrue(workerErrors().isEmpty(), entries.toString());
    }
}
