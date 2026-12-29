package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

// The changes of PlayerData on the disk: what is tried again, for how long, and what is not
class PlayerFilesTest {
    @TempDir
    Path folder;

    // Refuses the first moves and deletes with these failures, then does them; the pauses are noted, never waited
    private static class RefusingDisk extends PlayerFiles.Disk {
        private final List<IOException> refusals;
        final List<Long> pauses = new ArrayList<>();
        int calls;

        RefusingDisk(IOException... refusals) {
            this.refusals = new ArrayList<>(List.of(refusals));
        }

        private void refuse() throws IOException {
            ++calls;
            if (!refusals.isEmpty())
                throw refusals.remove(0);
        }

        @Override
        void move(Path source, Path target, CopyOption... options) throws IOException {
            refuse();
            super.move(source, target, options);
        }

        @Override
        void delete(Path file) throws IOException {
            refuse();
            super.delete(file);
        }

        @Override
        void pause(long milliseconds) throws InterruptedException {
            pauses.add(milliseconds);
        }

        long waited() {
            return pauses.stream().mapToLong(Long::longValue).sum();
        }
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private List<String> names() throws IOException {
        try (Stream<Path> files = Files.list(folder)) {
            return files.map(file -> file.getFileName().toString()).sorted().collect(Collectors.toList());
        }
    }

    @Test
    void aRefusalOfTheSystemIsTriedAgain() throws IOException {
        Path file = folder.resolve("a.txt");
        Files.writeString(file, "old");
        RefusingDisk disk = new RefusingDisk(new AccessDeniedException("a.txt"), new FileSystemException("a.txt"));
        new PlayerFiles(disk).write(file, bytes("new"));
        assertEquals("new", Files.readString(file));
        assertEquals(List.of(10L, 20L), disk.pauses);

        disk = new RefusingDisk(new FileSystemException("a.txt"), new AccessDeniedException("a.txt"));
        new PlayerFiles(disk).delete(file);
        assertEquals(List.of(10L, 20L), disk.pauses);
        assertEquals(List.of(), names());
    }

    @Test
    void aFileHeldForEverFailsAfterOneSecond() throws IOException {
        Path file = folder.resolve("a.txt");
        Files.writeString(file, "old");
        IOException[] refusals = new IOException[100];
        Arrays.setAll(refusals, i -> new AccessDeniedException("a.txt"));

        RefusingDisk disk = new RefusingDisk(refusals);
        assertThrows(AccessDeniedException.class, () -> new PlayerFiles(disk).write(file, bytes("new")));
        assertEquals(PlayerFiles.MAX_WAIT, disk.waited());
        // The old version and no temporary file
        assertEquals("old", Files.readString(file));
        assertEquals(List.of("a.txt"), names());
    }

    @Test
    void anotherFailureIsNotTriedAgain() {
        Path file = folder.resolve("a.txt");
        for (IOException failure : List.of(new IOException("No space left"), new NoSuchFileException("a.txt"))) {
            RefusingDisk disk = new RefusingDisk(failure);
            assertSame(failure, assertThrows(IOException.class, () -> new PlayerFiles(disk).write(file, bytes("x"))));
            assertEquals(1, disk.calls);
            assertEquals(List.of(), disk.pauses);
        }
    }

    // Windows answers "access denied" for it too
    @Test
    void aFolderInThePlaceOfTheFileIsNotTriedAgain() throws IOException {
        Path file = Files.createDirectories(folder.resolve("a.txt").resolve("deeper")).getParent();
        RefusingDisk disk = new RefusingDisk();
        assertThrows(IOException.class, () -> new PlayerFiles(disk).write(file, bytes("x")));
        assertEquals(List.of(), disk.pauses);
        assertEquals(List.of("a.txt"), names());
    }

    @Test
    void aDiskWithoutAtomicMoveReplacesTheFile() throws IOException {
        Path file = folder.resolve("a.txt");
        Files.writeString(file, "old");
        List<List<CopyOption>> moves = new ArrayList<>();
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            @Override
            void move(Path source, Path target, CopyOption... options) throws IOException {
                moves.add(List.of(options));
                if (List.of(options).contains(StandardCopyOption.ATOMIC_MOVE))
                    throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "test");
                super.move(source, target, options);
            }
        };
        new PlayerFiles(disk).write(file, bytes("new"));
        assertEquals("new", Files.readString(file));
        assertEquals(2, moves.size());
        assertEquals(List.of(StandardCopyOption.REPLACE_EXISTING), moves.get(1));
    }

    @Test
    void anInterruptionIsKeptAndTheWriteDone() throws IOException {
        Path file = folder.resolve("a.txt");
        RefusingDisk disk = new RefusingDisk(new AccessDeniedException("a.txt"), new AccessDeniedException("a.txt")) {
            @Override
            void pause(long milliseconds) throws InterruptedException {
                super.pause(milliseconds);
                if (pauses.size() == 1)
                    throw new InterruptedException();
            }
        };
        new PlayerFiles(disk).write(file, bytes("new"));
        // The pause interrupted is done again
        assertEquals(List.of(10L, 10L, 20L), disk.pauses);
        assertTrue(Thread.interrupted());
        assertEquals("new", Files.readString(file));

        // Interrupted before the write
        Thread.currentThread().interrupt();
        new PlayerFiles().write(file, bytes("newer"));
        assertTrue(Thread.interrupted());
        assertEquals("newer", Files.readString(file));
    }

    // The bug: the stop of the workers between the copy and the file closed the channel, and the write was lost
    @Test
    void anInterruptionBetweenTwoStepsDoesNotLoseTheWrite() throws IOException {
        Path file = folder.resolve("a.json");
        Files.writeString(file, "{\"v\": 1}");
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            @Override
            void move(Path source, Path target, CopyOption... options) throws IOException {
                super.move(source, target, options);
                Thread.currentThread().interrupt();
            }
        };
        try {
            new PlayerFiles(disk).writeSafe(file, bytes("{\"v\": 2}"), IContentCheck.JSON);
        } finally {
            // Given back, and cleared for the next test
            assertTrue(Thread.interrupted());
        }
        assertEquals("{\"v\": 2}", Files.readString(file));
        assertEquals("{\"v\": 1}", Files.readString(PlayerFiles.Backup(file)));
        assertEquals(List.of("a.json", "a.json.bak"), names());
    }

    // The bug: a reader was enough to lose the write
    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aFileHeldOpenThenReleasedIsWritten() throws IOException {
        Path file = folder.resolve("a.txt");
        Files.writeString(file, "old");
        InputStream reader = Files.newInputStream(file);
        List<Long> pauses = new ArrayList<>();
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            @Override
            void pause(long milliseconds) {
                pauses.add(milliseconds);
                if (pauses.size() < 3)
                    return;
                try {
                    reader.close();
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            }
        };
        try (reader) {
            new PlayerFiles(disk).write(file, bytes("new"));
        }
        assertEquals(3, pauses.size());
        assertEquals("new", Files.readString(file));
    }

    private void create(String name, Duration age) throws IOException {
        Path file = Files.writeString(folder.resolve(name), "x");
        Files.setLastModifiedTime(file, FileTime.from(Instant.now().minus(age)));
    }

    @Test
    void theAbandonedTemporaryFilesAreDeletedOnce() throws IOException {
        create("slot1.json.123456.tmp", Duration.ofDays(2));
        create("slot1.json.99.tmp", Duration.ofHours(1));
        // The ones of the game
        create("x.tmp", Duration.ofDays(2));
        create("slot1.json.12a.tmp", Duration.ofDays(2));
        create("slot1.json.12.tmp.old", Duration.ofDays(2));
        PlayerFiles files = new PlayerFiles();
        files.write(folder.resolve("a.txt"), bytes("a"));
        List<String> kept = List.of("a.txt", "slot1.json.12.tmp.old", "slot1.json.12a.tmp", "slot1.json.99.tmp", "x.tmp");
        assertEquals(kept, names());

        // One time by folder
        create("slot2.json.7.tmp", Duration.ofDays(2));
        files.write(folder.resolve("a.txt"), bytes("b"));
        assertTrue(names().contains("slot2.json.7.tmp"));
        files.write(folder.resolve("deeper").resolve("a.txt"), bytes("b"));
        assertTrue(names().contains("slot2.json.7.tmp"));
        new PlayerFiles().write(folder.resolve("a.txt"), bytes("c"));
        assertFalse(names().contains("slot2.json.7.tmp"));
    }

    @Test
    void aWriteStoppedLeavesATemporaryFileOfThisName() throws IOException {
        List<Path> temporaries = new ArrayList<>();
        PlayerFiles.Disk disk = new PlayerFiles.Disk() {
            @Override
            void move(Path source, Path target, CopyOption... options) throws IOException {
                temporaries.add(source);
                super.move(source, target, options);
            }
        };
        new PlayerFiles(disk).write(folder.resolve("slot1.json"), bytes("{}"));
        String name = temporaries.get(0).getFileName().toString();
        assertTrue(name.matches("slot1\\.json\\.[0-9]+\\.tmp"), name);
        assertTrue(PlayerFiles.IsTemporary(temporaries.get(0)));
    }

    @Test
    void aRootIsNotAFile() {
        Path root = Path.of("").toAbsolutePath().getRoot();
        assertThrows(IOException.class, () -> new PlayerFiles().write(root, new byte[0]));
    }
}
