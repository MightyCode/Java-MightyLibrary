package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.CopyOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// A file with its last valid version: what is read whatever is damaged, missing or waiting, and a stop at any step
class SafeFileTest {
    private static final String PATH = "saves/slot1.json";
    private static final String BACKUP = PATH + ".bak";
    private static final String INVALID = PATH + ".invalid";
    private static final String V1 = "{\"v\": 1}";
    private static final String V2 = "{\"v\": 2}";
    private static final String V3 = "{\"v\": 3}";
    private static final String DAMAGED = "{\"v\": ";

    @TempDir
    Path folder;

    private final ManualExecutor executor = new ManualExecutor();

    private PlayerData data() {
        return new PlayerData(folder, executor);
    }

    private static SafeFile safe(PlayerData data) {
        return data.safeFile(PATH, IContentCheck.JSON);
    }

    // On the disk, by another program. Null: no file
    private void put(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        if (content == null)
            Files.deleteIfExists(file);
        else
            Files.writeString(file, content);
    }

    private String disk(String path) throws IOException {
        Path file = folder.resolve(path);
        return Files.exists(file) ? Files.readString(file) : null;
    }

    private void assertDisk(String content, String backup, String invalid) throws IOException {
        assertEquals(content, disk(PATH), "the file");
        assertEquals(backup, disk(BACKUP), "the backup");
        assertEquals(invalid, disk(INVALID), "the damaged content");
    }

    // Reads, the warnings kept out of the output: their number is the one expected
    private static void assertRead(ESafeState state, String text, int warnings, SafeFile file) {
        SafeContent[] content = new SafeContent[1];
        List<LogEntry> entries = logged(() -> {
            try {
                content[0] = file.read();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        assertEquals(state, content[0].state());
        assertEquals(Optional.ofNullable(text), content[0].text());
        assertEquals(text != null, content[0].bytes().isPresent());
        assertEquals(state != ESafeState.ABSENT, file.exists());
        assertEquals(warnings, entries.size(), entries.toString());
        assertTrue(entries.stream().allMatch(entry -> entry.level() == ELogLevel.WARNING), entries.toString());
    }

    private static List<LogEntry> logged(Runnable action) {
        List<LogEntry> entries = new CopyOnWriteArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(action);
        } finally {
            Logger.RemoveListener(listener);
        }

        return entries.stream().filter(entry -> Logger.CATEGORY_PLAYER_DATA.equals(entry.category()))
                .collect(Collectors.toList());
    }

    private void write(SafeFile file, String content) {
        CompletableFuture<Void> written = file.write(content);
        executor.runAll();
        written.join();
    }

    // ---- Reading ----

    @Test
    void theFileOrItsCopyIsRead() throws IOException {
        SafeFile file = safe(data());
        assertRead(ESafeState.ABSENT, null, 0, file);

        String[][] cases = {
                // The file, its copy, the state, the content
                {V2, null, "VALID", V2}, {V2, V1, "VALID", V2}, {V2, DAMAGED, "VALID", V2},
                {DAMAGED, V1, "BACKUP", V1}, {null, V1, "BACKUP", V1},
                {DAMAGED, null, "DAMAGED", null}, {DAMAGED, DAMAGED, "DAMAGED", null}, {null, DAMAGED, "DAMAGED", null},
                {null, null, "ABSENT", null}};
        for (String[] row : cases) {
            put(PATH, row[0]);
            put(BACKUP, row[1]);
            ESafeState state = ESafeState.valueOf(row[2]);
            assertRead(state, row[3], state == ESafeState.BACKUP || state == ESafeState.DAMAGED ? 1 : 0, file);
            // A reading changes nothing
            assertDisk(row[0], row[1], null);
        }
    }

    @Test
    void aFileTheSystemRefusesIsNeitherAbsentNorDamaged() throws IOException {
        SafeFile file = safe(data());
        // A folder in its place: refused, as without the rights
        Files.createDirectories(folder.resolve(PATH));
        put(BACKUP, V1);
        assertThrows(IOException.class, file::read);

        Files.delete(folder.resolve(PATH));
        Files.delete(folder.resolve(BACKUP));
        Files.createDirectories(folder.resolve(BACKUP));
        assertThrows(IOException.class, file::read);
        put(PATH, DAMAGED);
        assertThrows(IOException.class, file::read);
        // The copy is not needed
        put(PATH, V1);
        assertRead(ESafeState.VALID, V1, 0, file);
    }

    @Test
    void theOperationWaitingIsRead() throws IOException {
        put(PATH, V2);
        put(BACKUP, V1);
        PlayerData data = data();
        SafeFile file = safe(data);

        file.write(V3);
        assertRead(ESafeState.VALID, V3, 0, file);
        assertEquals(Map.of(PATH, "write"), data.pending());
        file.delete();
        assertRead(ESafeState.ABSENT, null, 0, file);
        assertEquals(Map.of(PATH, "delete"), data.pending());
        assertDisk(V2, V1, null);
        executor.runAll();
        assertRead(ESafeState.ABSENT, null, 0, file);
        assertDisk(null, null, null);
    }

    // The writes of PlayerData check nothing and leave the copy
    @Test
    void anOperationWithoutCheckIsReadAsTheFileItMakes() throws IOException {
        put(PATH, V2);
        put(BACKUP, V1);
        PlayerData data = data();
        SafeFile file = safe(data);

        data.write(PATH, V3);
        assertRead(ESafeState.VALID, V3, 0, file);
        data.write(PATH, DAMAGED);
        assertRead(ESafeState.BACKUP, V1, 1, file);
        executor.runAll();
        assertRead(ESafeState.BACKUP, V1, 1, file);
        data.delete(PATH);
        assertRead(ESafeState.BACKUP, V1, 1, file);
        executor.runAll();
        assertRead(ESafeState.BACKUP, V1, 1, file);

        // The copy that a delete waiting removes is not read
        file.delete();
        data.write(PATH, DAMAGED);
        assertRead(ESafeState.DAMAGED, null, 1, file);
        executor.runAll();
        assertRead(ESafeState.DAMAGED, null, 1, file);
        assertDisk(DAMAGED, null, null);
    }

    @Test
    void theContentReadIsACopy() throws IOException {
        SafeFile file = safe(data());
        file.write(V1);
        SafeContent content = file.read();
        content.bytes().orElseThrow()[0] = 'x';
        assertEquals(V1, content.text().orElseThrow());
        executor.runAll();
        assertEquals(V1, disk(PATH));
    }

    // ---- Writing ----

    @Test
    void theVersionBeforeIsKept() throws IOException {
        SafeFile file = safe(data());
        write(file, V1);
        assertDisk(V1, null, null);
        write(file, V2);
        assertDisk(V2, V1, null);
        write(file, V3);
        assertDisk(V3, V2, null);

        put(PATH, DAMAGED);
        assertRead(ESafeState.BACKUP, V2, 1, file);
    }

    @Test
    void aDamagedFileNeverReplacesTheCopy() throws IOException {
        SafeFile file = safe(data());
        write(file, V1);
        write(file, V2);
        for (String damaged : new String[]{DAMAGED, "", "\0\0\0\0\0\0\0\0"}) {
            put(PATH, damaged);
            assertRead(ESafeState.BACKUP, V1, 1, file);
            file.write(V3);
            List<LogEntry> entries = logged(executor::runAll);
            assertEquals(1, entries.size());
            assertEquals(ELogLevel.WARNING, entries.get(0).level());
            assertDisk(V3, V1, damaged);
        }
    }

    @Test
    void theSameContentKeepsTheVersionBefore() throws IOException {
        SafeFile file = safe(data());
        write(file, V1);
        write(file, V2);
        write(file, V2);
        assertDisk(V2, V1, null);
    }

    @Test
    void aContentNotValidIsRefusedAndTheWriteWaitingKept() throws IOException {
        SafeFile file = safe(data());
        CompletableFuture<Void> waiting = file.write(V1);
        List<CompletableFuture<Void>> refused = new CopyOnWriteArrayList<>();
        List<LogEntry> entries = logged(() -> refused.add(file.write(DAMAGED)));

        CompletionException failure = assertThrows(CompletionException.class, () -> refused.get(0).join());
        assertInstanceOf(IllegalArgumentException.class, failure.getCause());
        assertEquals(1, entries.size());
        assertEquals(ELogLevel.ERROR, entries.get(0).level());
        assertTrue(entries.get(0).message().contains(PATH), entries.get(0).message());

        assertRead(ESafeState.VALID, V1, 0, file);
        executor.runAll();
        assertTrue(waiting.isDone() && !waiting.isCompletedExceptionally());
        assertDisk(V1, null, null);
    }

    @Test
    void aFileTheSystemRefusesIsNotTouched() throws IOException {
        Files.createDirectories(folder.resolve(PATH));
        put(BACKUP, V1);
        CompletableFuture<Void> written = safe(data()).write(V2);
        logged(executor::runAll);
        assertInstanceOf(IOException.class, assertThrows(CompletionException.class, written::join).getCause());
        assertTrue(Files.isDirectory(folder.resolve(PATH)));
        assertEquals(V1, disk(BACKUP));
        assertNull(disk(INVALID));
    }

    // ---- Deleting ----

    @Test
    void aDeleteLeavesNothingToTheNextFile() throws IOException {
        SafeFile file = safe(data());
        // Merged in the write that follows, or not
        for (boolean merged : new boolean[]{true, false}) {
            put(PATH, V2);
            put(BACKUP, V1);
            put(INVALID, DAMAGED);
            CompletableFuture<Void> deleted = file.delete();
            if (!merged)
                executor.runAll();
            file.write(V3);
            assertRead(ESafeState.VALID, V3, 0, file);
            executor.runAll();
            assertTrue(deleted.isDone());
            assertDisk(V3, null, null);
        }

        // Carried from an operation to the next
        write(file, V2);
        PlayerData data = data();
        SafeFile other = safe(data);
        other.delete();
        other.write(V1);
        data.write(PATH, V3);
        other.write(V2);
        executor.runAll();
        assertDisk(V2, null, null);
    }

    @Test
    void aReplacementKeepsNothingOfWhatWasThere() throws IOException {
        put(PATH, V2);
        put(BACKUP, V1);
        put(INVALID, DAMAGED);
        PlayerData data = data();
        SafeFile file = safe(data);
        CompletableFuture<Void> replaced = file.replace(V3);
        assertEquals(List.of(PATH), data.list("saves"));
        assertRead(ESafeState.VALID, V3, 0, file);
        executor.runAll();
        replaced.join();
        assertDisk(V3, null, null);
        write(file, V1);
        assertDisk(V1, V3, null);
    }

    // The old content is still there when the next one, already asked, is written
    @Test
    void aDeleteThatFailsLeavesNothingToTheNextFileEither() throws IOException {
        put(PATH, V2);
        SafeFile[] file = new SafeFile[1];
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            private boolean failed;

            @Override
            void delete(Path deleted) throws IOException {
                if (!failed) {
                    failed = true;
                    file[0].write(V3);
                    throw new IOException("Refused on purpose (test)");
                }
                super.delete(deleted);
            }
        };
        file[0] = safe(new PlayerData(folder, executor, new PlayerFiles(disk)));
        CompletableFuture<Void> deleted = file[0].delete();
        logged(executor::runAll);
        assertTrue(deleted.isCompletedExceptionally());
        assertDisk(V3, null, null);
    }

    @Test
    void theListFollowsTheDelete() throws IOException {
        put(PATH, DAMAGED);
        put(BACKUP, V1);
        put(INVALID, DAMAGED);
        PlayerData data = data();
        SafeFile file = safe(data);
        assertEquals(List.of(PATH, BACKUP, INVALID), data.list("saves"));
        file.delete();
        assertEquals(List.of(), data.list("saves"));
        file.write(V1);
        assertEquals(List.of(PATH), data.list("saves"));
        executor.runAll();
        assertEquals(List.of(PATH), data.list("saves"));
    }

    // ---- A stop in the middle ----

    // The run stops before this change of the disk (the first is 0): nothing after it is done
    private static final class StoppingDisk extends PlayerFiles.Disk {
        private int left;

        StoppingDisk(int changes) {
            left = changes;
        }

        private void change() throws IOException {
            if (left-- <= 0)
                throw new IOException("Stopped");
        }

        @Override
        void move(Path source, Path target, CopyOption... options) throws IOException {
            change();
            super.move(source, target, options);
        }

        @Override
        void delete(Path file) throws IOException {
            change();
            super.delete(file);
        }
    }

    private SafeFile stoppingAfter(int changes) {
        return safe(new PlayerData(folder, executor, new PlayerFiles(new StoppingDisk(changes))));
    }

    @Test
    void aWriteStoppedLeavesTheOldVersionOrTheNewOne() throws IOException {
        // The copy, then the file
        for (int changes = 0; changes <= 2; ++changes) {
            put(PATH, V2);
            put(BACKUP, V1);
            CompletableFuture<Void> written = stoppingAfter(changes).write(V3);
            logged(executor::runAll);
            assertEquals(changes < 2, written.isCompletedExceptionally());
            assertRead(ESafeState.VALID, changes < 2 ? V2 : V3, 0, safe(data()));
        }

        // The damaged content put aside, then the file
        for (int changes = 0; changes <= 2; ++changes) {
            put(PATH, DAMAGED);
            put(BACKUP, V1);
            put(INVALID, null);
            stoppingAfter(changes).write(V3);
            logged(executor::runAll);
            if (changes < 2)
                assertRead(ESafeState.BACKUP, V1, 1, safe(data()));
            else
                assertRead(ESafeState.VALID, V3, 0, safe(data()));
            assertEquals(V1, disk(BACKUP));
        }
    }

    @Test
    void aReplacementStoppedLeavesTheWholeFile() throws IOException {
        for (int changes = 0; changes <= 3; ++changes) {
            put(PATH, V2);
            put(BACKUP, V1);
            put(INVALID, DAMAGED);
            CompletableFuture<Void> replaced = stoppingAfter(changes).replace(V3);
            logged(executor::runAll);
            assertEquals(changes < 3, replaced.isCompletedExceptionally());
            assertRead(ESafeState.VALID, changes < 3 ? V2 : V3, 0, safe(data()));
        }
        assertDisk(V3, null, null);
    }

    @Test
    void aDeleteStoppedLeavesTheWholeFile() throws IOException {
        for (int changes = 0; changes <= 3; ++changes) {
            put(PATH, V2);
            put(BACKUP, V1);
            put(INVALID, DAMAGED);
            stoppingAfter(changes).delete();
            logged(executor::runAll);
            if (changes < 3)
                assertRead(ESafeState.VALID, V2, 0, safe(data()));
            else
                assertRead(ESafeState.ABSENT, null, 0, safe(data()));
        }
        assertDisk(null, null, null);
    }

    @Test
    void theShutdownWaitsForTheWholeOperation() throws Exception {
        put(PATH, V1);
        CountDownLatch copied = new CountDownLatch(1);
        CountDownLatch goOn = new CountDownLatch(1);
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            @Override
            void move(Path source, Path target, CopyOption... options) throws IOException {
                super.move(source, target, options);
                if (!target.toString().endsWith(".bak"))
                    return;
                copied.countDown();
                try {
                    assertTrue(goOn.await(10, TimeUnit.SECONDS));
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        ExecutorService pool = Executors.newFixedThreadPool(1);
        try {
            PlayerData data = new PlayerData(folder, pool, new PlayerFiles(disk));
            safe(data).write(V2);
            assertTrue(copied.await(10, TimeUnit.SECONDS));
            // Between the copy and the file
            assertDisk(V1, V1, null);
            assertEquals(List.of(PATH), data.awaitPending(1, TimeUnit.MILLISECONDS));
            goOn.countDown();
            assertEquals(List.of(), data.shutdown(10, TimeUnit.SECONDS));
            assertDisk(V2, V1, null);
        } finally {
            goOn.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS));
        }
    }

    // ---- Paths and check ----

    @Test
    void thePathsOfTheFilesKeptAreRefused() {
        PlayerData data = data();
        assertEquals(PATH, data.safeFile("saves/./slot1.json", IContentCheck.JSON).path());
        for (String path : new String[]{BACKUP, INVALID, "a.BAK", ".bak", PATH + ".12.tmp", "../x", ""})
            assertThrows(IllegalArgumentException.class, () -> data.safeFile(path, IContentCheck.JSON), path);
        assertThrows(NullPointerException.class, () -> data.safeFile(PATH, null));
    }

    @Test
    void aJsonObjectIsWhole() {
        for (String valid : new String[]{"{}", V1, " \n{\"é\": [1, {\"a\": null}]}\r\n "})
            assertEquals(Optional.empty(), PlayerFiles.Damage(IContentCheck.JSON, valid.getBytes(StandardCharsets.UTF_8)), valid);
        for (String damaged : new String[]{"", " ", "[1]", "3", "{\"v\": 1", "{\"v\": \"a", "{} {}", "{}x", "{}\0\0",
                "{\"v\": 1\0\0\0", "\0\0"})
            assertTrue(PlayerFiles.Damage(IContentCheck.JSON, damaged.getBytes(StandardCharsets.UTF_8)).isPresent(), damaged);
    }

    @Test
    void anotherCheckThanJson() throws IOException {
        PlayerData data = data();
        SafeFile file = data.safeFile("raw.bin", content -> {
            if (content.length == 0 || content[0] != 7)
                throw new IllegalStateException();
        });
        file.write(new byte[]{7, 1});
        executor.runAll();
        file.write(new byte[]{7, 2});
        executor.runAll();
        Files.write(folder.resolve("raw.bin"), new byte[]{0, 2});
        SafeContent[] content = new SafeContent[1];
        logged(() -> {
            try {
                content[0] = file.read();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        assertEquals(ESafeState.BACKUP, content[0].state());
        assertArrayEquals(new byte[]{7, 1}, content[0].bytes().orElseThrow());
    }

    // A parser of the game that never ends: the worker goes on
    @Test
    void aCheckThatOverflowsTheStackFindsADamage() {
        IContentCheck deep = new IContentCheck() {
            @Override
            @SuppressWarnings("InfiniteRecursion")
            public void check(byte[] content) {
                check(content);
            }
        };
        assertEquals(Optional.of("StackOverflowError"), PlayerFiles.Damage(deep, new byte[0]));
    }
}
