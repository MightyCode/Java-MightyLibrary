package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// The folder of the player: paths kept inside it, operations in order and latest only, reads that see them
class PlayerDataTest {
    @TempDir
    Path folder;

    private ExecutorService pool;

    @AfterEach
    void stopPool() throws InterruptedException {
        if (pool != null) {
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    private String content(String path) throws IOException {
        return Files.readString(folder.resolve(path), StandardCharsets.UTF_8);
    }

    @Test
    void pathsThatLeaveTheFolderAreRefused() {
        PlayerData data = new PlayerData(folder, Runnable::run);
        for (String path : new String[]{"", "/x", "/", "C:/x", "c:x", "C:", "../x", "..", ".", "a/..", "a/../../x",
                "a\\b", "..\\x"}) {
            IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> data.resolve(path), path);
            assertTrue(e.getMessage().contains(path), e.getMessage());
            assertThrows(IllegalArgumentException.class, () -> data.write(path, "x"), path);
        }
        assertThrows(IllegalArgumentException.class, () -> data.resolve(null));
    }

    @Test
    void theNameOfATemporaryFileIsRefused() {
        PlayerData data = new PlayerData(folder, Runnable::run);
        assertThrows(IllegalArgumentException.class, () -> data.write("saves/slot1.json.12.tmp", "x"));
        data.write("saves/x.tmp", "x").join();
        assertTrue(data.exists("saves/x.tmp"));
    }

    // The file has no operation left, its queue is not removed yet
    @Test
    void aFileIsReadWhenItsWriteCompletes() {
        PlayerData data = new PlayerData(folder, Runnable::run);
        List<String> read = new ArrayList<>();
        data.write("a.txt", "x").thenRun(() -> {
            try {
                read.add(data.readString("a.txt").orElse("nothing") + data.exists("a.txt"));
            } catch (IOException e) {
                read.add(e.toString());
            }
        }).join();
        assertEquals(List.of("xtrue"), read);
    }

    @Test
    void normalizedPathsAreAccepted() {
        PlayerData data = new PlayerData(folder, Runnable::run);
        Path root = folder.toAbsolutePath().normalize();
        assertEquals(root, data.folder());
        assertEquals(root.resolve("a").resolve("b"), data.resolve("a/./b"));
        assertEquals(root.resolve("b"), data.resolve("a/../b"));
        assertEquals(root.resolve("saves").resolve("slot1.json"), data.resolve("saves/slot1.json"));
    }

    @Test
    void writeReadExistsDelete() throws Exception {
        pool = Executors.newFixedThreadPool(2);
        PlayerData data = new PlayerData(folder, pool);

        assertFalse(data.exists("saves/slot1.json"));
        assertTrue(data.readString("saves/slot1.json").isEmpty());

        data.write("saves/slot1.json", "{\"count\": 3}").get(5, TimeUnit.SECONDS);
        assertEquals("{\"count\": 3}", content("saves/slot1.json"));
        assertTrue(data.exists("saves/slot1.json"));
        assertEquals("{\"count\": 3}", data.readString("saves/slot1.json").orElseThrow());

        byte[] bytes = {1, 2, 3};
        CompletableFuture<Void> written = data.write("raw.bin", bytes);
        // Copied at the call
        bytes[0] = 9;
        written.get(5, TimeUnit.SECONDS);
        assertArrayEquals(new byte[]{1, 2, 3}, data.read("raw.bin").orElseThrow());

        data.delete("saves/slot1.json").get(5, TimeUnit.SECONDS);
        assertFalse(Files.exists(folder.resolve("saves/slot1.json")));
        assertFalse(data.exists("saves/slot1.json"));
        // Nothing to delete: completes normally
        data.delete("saves/slot1.json").get(5, TimeUnit.SECONDS);
        data.delete("never/written.json").get(5, TimeUnit.SECONDS);

        // No temporary file left
        try (var files = Files.list(folder.resolve("saves"))) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void onlyTheLatestVersionIsWritten() throws Exception {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);

        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (int i = 1; i <= 3; ++i)
            futures.add(data.write("a.txt", "v" + i));

        // One task for the file, nothing written yet, the latest one seen by the reads
        assertEquals(1, executor.size());
        assertFalse(Files.exists(folder.resolve("a.txt")));
        assertEquals("v3", data.readString("a.txt").orElseThrow());
        assertTrue(data.exists("a.txt"));
        assertEquals(Map.of("a.txt", "write"), data.pending());
        for (CompletableFuture<Void> future : futures)
            assertFalse(future.isDone());

        executor.runAll();
        assertEquals("v3", content("a.txt"));
        for (CompletableFuture<Void> future : futures)
            assertTrue(future.isDone() && !future.isCompletedExceptionally());
        assertTrue(data.pending().isEmpty());
    }

    @Test
    void operationsOfAFileKeepTheirOrder() throws Exception {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        data.write("a.txt", "1");
        executor.runAll();
        assertEquals("1", content("a.txt"));

        // A delete waiting: the file is absent for the reads, even if it is still on the disk
        data.write("a.txt", "2");
        CompletableFuture<Void> deleted = data.delete("a.txt");
        assertFalse(data.exists("a.txt"));
        assertTrue(data.read("a.txt").isEmpty());
        assertEquals(Map.of("a.txt", "delete"), data.pending());
        executor.runAll();
        assertTrue(deleted.isDone());
        assertFalse(Files.exists(folder.resolve("a.txt")));

        // write, delete, write: the last one wins
        data.write("a.txt", "3");
        data.delete("a.txt");
        data.write("a.txt", "4");
        assertEquals("4", data.readString("a.txt").orElseThrow());
        executor.runAll();
        assertEquals("4", content("a.txt"));

        // write then delete: no file
        data.write("b.txt", "x");
        data.delete("b.txt");
        executor.runAll();
        assertFalse(Files.exists(folder.resolve("b.txt")));
    }

    @Test
    void twoFilesAreIndependent() throws Exception {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        data.write("a.txt", "a");
        data.write("dir/b.txt", "b");
        assertEquals(2, executor.size());
        assertEquals(Map.of("a.txt", "write", "dir/b.txt", "write"), data.pending());
        executor.runAll();
        assertEquals("a", content("a.txt"));
        assertEquals("b", content("dir/b.txt"));
    }

    @Test
    void theFilesOfAFolderAreListed() throws IOException {
        PlayerData data = new PlayerData(folder.resolve("player"), Runnable::run);
        // Neither the folder of the player nor this one exists yet
        assertEquals(List.of(), data.list(""));
        assertEquals(List.of(), data.list("saves"));

        for (String path : new String[]{"saves/b.json", "saves/a.json", "saves/B2.json", "saves/deeper/c.json", "root.txt"})
            data.write(path, "x").join();
        Files.writeString(data.resolve("saves/a.json.12.tmp"), "x");
        assertEquals(List.of("saves/B2.json", "saves/a.json", "saves/b.json"), data.list("saves"));
        assertEquals(data.list("saves"), data.list("saves/deeper/.."));
        assertEquals(List.of("saves/deeper/c.json"), data.list("saves/deeper"));
        assertEquals(List.of("root.txt"), data.list(""));

        assertThrows(IOException.class, () -> data.list("root.txt"));
        for (String path : new String[]{"..", "/", "C:/x", "a\\b", "."})
            assertThrows(IllegalArgumentException.class, () -> data.list(path), path);
    }

    @Test
    void theOperationsWaitingAreListed() throws IOException {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        data.write("saves/new.json", "x");
        data.write("saves/deeper/c.json", "x");
        data.write("root.txt", "x");
        // Before its folder exists
        assertEquals(List.of("saves/new.json"), data.list("saves"));
        executor.runAll();
        assertEquals(List.of("saves/new.json"), data.list("saves"));

        data.delete("saves/new.json");
        data.write("saves/other.json", "x");
        assertTrue(Files.exists(folder.resolve("saves/new.json")));
        assertEquals(List.of("saves/other.json"), data.list("saves"));
        // Written then deleted, and the reverse
        data.delete("saves/other.json");
        data.write("saves/new.json", "x");
        assertEquals(List.of("saves/new.json"), data.list("saves"));
        executor.runAll();
        assertEquals(List.of("saves/new.json"), data.list("saves"));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aFileIsListedOnceWhateverItsCase() throws IOException {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        data.write("saves/Slot.json", "x");
        executor.runAll();
        data.write("SAVES/slot.JSON", "y");
        assertEquals(List.of("saves/Slot.json"), data.list("saves"));
        data.delete("saves/SLOT.json");
        assertEquals(List.of(), data.list("saves"));
    }

    @Test
    void aFailureFailsTheFutureWithAWarning() throws Exception {
        Files.writeString(folder.resolve("blocker"), "a file, not a folder");
        PlayerData data = new PlayerData(folder, Runnable::run);

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        try {
            OutputCapture.errorsOf(() -> futures.add(data.write("blocker/x.json", "{}")));
        } finally {
            Logger.RemoveListener(listener);
        }

        CompletionException failure = assertThrows(CompletionException.class, () -> futures.get(0).join());
        assertInstanceOf(IOException.class, failure.getCause());
        assertEquals(1, entries.size());
        assertEquals(ELogLevel.WARNING, entries.get(0).level());
        assertEquals(Logger.CATEGORY_PLAYER_DATA, entries.get(0).category());
        assertTrue(entries.get(0).message().contains("blocker/x.json"), entries.get(0).message());

        List<JSONObject> failures = data.failures();
        assertEquals(1, failures.size());
        assertEquals("blocker/x.json", failures.get(0).getString("path"));
        assertEquals("write", failures.get(0).getString("operation"));
        assertTrue(failures.get(0).has("message") && failures.get(0).has("date"));
        assertTrue(data.pending().isEmpty());
    }

    @Test
    void onlyTheLatestFailuresAreKept() {
        PlayerData data = new PlayerData(folder, Runnable::run);
        OutputCapture.errorsOf(() -> {
            try {
                Files.writeString(folder.resolve("blocker"), "x");
            } catch (IOException e) {
                throw new AssertionError(e);
            }
            for (int i = 0; i < 25; ++i)
                data.write("blocker/" + i + ".json", "{}");
        });

        List<JSONObject> failures = data.failures();
        assertEquals(20, failures.size());
        assertEquals("blocker/5.json", failures.get(0).getString("path"));
        assertEquals("blocker/24.json", failures.get(19).getString("path"));
    }

    @Test
    void theFolderOfTheLogIsRefusedWithAnError() {
        PlayerData data = new PlayerData(folder, Runnable::run);

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        try {
            OutputCapture.errorsOf(() -> {
                futures.add(data.write("logs/latest.log", "x"));
                futures.add(data.delete("logs/2026-11-27_21-30-05.log"));
                futures.add(data.write("saves/../logs/a.txt", "x"));
            });
        } finally {
            Logger.RemoveListener(listener);
        }

        for (CompletableFuture<Void> future : futures)
            assertTrue(future.isCompletedExceptionally());
        assertEquals(3, entries.size(), entries.toString());
        assertTrue(entries.stream().allMatch(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().contains("logs/")), entries.toString());
        assertFalse(Files.exists(folder.resolve("logs")));

        // A file named like the folder, or the folder deeper, are the game's
        data.write("logs.txt", "x").join();
        data.write("saves/logs/a.txt", "x").join();
        assertTrue(data.exists("logs.txt"));
        assertTrue(data.exists("saves/logs/a.txt"));
    }

    @Test
    void aRefusedTaskFailsTheFutureWithAnError() {
        PlayerData data = new PlayerData(folder, task -> {
            throw new RejectedExecutionException("stopped");
        });

        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        try {
            OutputCapture.errorsOf(() -> futures.add(data.write("a.txt", "x")));
        } finally {
            Logger.RemoveListener(listener);
        }

        assertTrue(futures.get(0).isCompletedExceptionally());
        assertEquals(1, entries.size());
        assertEquals(ELogLevel.ERROR, entries.get(0).level());
        assertTrue(data.pending().isEmpty());
        assertFalse(data.exists("a.txt"));
    }

    @Test
    void manyThreads() throws Exception {
        pool = Executors.newFixedThreadPool(3);
        PlayerData data = new PlayerData(folder, pool);
        int threads = 6;
        int writes = 40;
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<Void>> futures = new CopyOnWriteArrayList<>();
        List<Thread> started = new ArrayList<>();
        for (int t = 0; t < threads; ++t) {
            int thread = t;
            Thread writer = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                for (int i = 0; i < writes; ++i) {
                    futures.add(data.write("own/" + thread + ".txt", Integer.toString(i)));
                    futures.add(data.write("shared.txt", thread + ":" + i));
                }
            });
            writer.start();
            started.add(writer);
        }
        start.countDown();
        for (Thread writer : started)
            writer.join(10_000);

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).get(10, TimeUnit.SECONDS);
        assertEquals(threads * writes * 2, futures.size());
        assertTrue(data.awaitPending(1, TimeUnit.SECONDS).isEmpty());
        for (int t = 0; t < threads; ++t)
            assertEquals(Integer.toString(writes - 1), content("own/" + t + ".txt"));
        // The last write of one of the threads
        String shared = content("shared.txt");
        assertTrue(shared.endsWith(":" + (writes - 1)), shared);
    }

    @Test
    void awaitPendingNamesTheFilesNotFinished() throws Exception {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        assertTrue(data.awaitPending(0, TimeUnit.MILLISECONDS).isEmpty());

        data.write("saves/b.json", "b");
        data.delete("a.json");
        assertEquals(List.of("a.json", "saves/b.json"), data.awaitPending(20, TimeUnit.MILLISECONDS));

        // Done by another thread while it waits
        Thread worker = new Thread(executor::runAll);
        worker.start();
        assertTrue(data.awaitPending(5, TimeUnit.SECONDS).isEmpty());
        worker.join(5_000);
        assertEquals("b", content("saves/b.json"));
    }

    @Test
    void anInterruptionDoesNotCutTheWaitShort() throws Exception {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        data.write("saves/slot1.json", "x");

        Thread waiting = Thread.currentThread();
        Thread worker = new Thread(() -> {
            // Received during the wait, then the write is done
            while (waiting.getState() != Thread.State.TIMED_WAITING)
                Thread.onSpinWait();
            waiting.interrupt();
            executor.runAll();
        });
        List<String> notFinished;
        boolean interruptedAfter;
        try {
            worker.start();
            notFinished = data.awaitPending(5, TimeUnit.SECONDS);
        } finally {
            // Never leaks to the next test of the thread
            interruptedAfter = Thread.interrupted();
        }
        worker.join(5_000);

        assertEquals(List.of(), notFinished);
        assertTrue(interruptedAfter);
        assertEquals("x", content("saves/slot1.json"));
    }

    @Test
    void anInterruptedWaitStillLastsItsDelay() {
        PlayerData data = new PlayerData(folder, new ManualExecutor());
        data.write("a.json", "a");

        List<String> notFinished;
        boolean interruptedAfter;
        long start = System.nanoTime();
        try {
            // Raised before the wait
            Thread.currentThread().interrupt();
            notFinished = data.awaitPending(20, TimeUnit.MILLISECONDS);
        } finally {
            interruptedAfter = Thread.interrupted();
        }

        assertTrue(System.nanoTime() - start >= TimeUnit.MILLISECONDS.toNanos(20));
        assertEquals(List.of("a.json"), notFinished);
        assertTrue(interruptedAfter);
    }

    @Test
    void aFinishedOperationIsNotPending() {
        ManualExecutor executor = new ManualExecutor();
        PlayerData data = new PlayerData(folder, executor);
        List<Map<String, String>> seen = new ArrayList<>();
        List<List<String>> notFinished = new ArrayList<>();

        // Its future completes on the worker before the file leaves the queues: the operation is done all the same
        data.delete("a.json").thenRun(() -> {
            seen.add(data.pending());
            notFinished.add(data.awaitPending(0, TimeUnit.MILLISECONDS));
        });
        executor.runAll();

        assertEquals(List.of(Map.of()), seen);
        assertEquals(List.of(List.of()), notFinished);
    }
}
