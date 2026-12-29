package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;


/**
 * The changes PlayerData makes on the disk, on a worker. Windows refuses to replace or delete a file that another
 * program holds open (an antivirus, a synchronization, a read of the game): such a refusal is tried again, for
 * MAX_WAIT at most for a whole operation. Another failure (disk full, folder missing) is not.
 */
final class PlayerFiles {
    // Milliseconds: 10, 20, 40... until the total
    static final long FIRST_PAUSE = 10;
    static final long MAX_WAIT = 1000;

    // <file>.<digits>.tmp, the digits at random: two engines may share the folder
    private static final String TEMPORARY_SUFFIX = ".tmp";
    private static final Pattern TEMPORARY = Pattern.compile(".+\\.[0-9]+\\.tmp", Pattern.DOTALL);
    // A younger one may be the write of another engine
    private static final Duration ABANDONED = Duration.ofDays(1);

    // The calls tried again and the wait between two tries; the tests replace them
    static class Disk {
        void move(Path source, Path target, CopyOption... options) throws IOException {
            Files.move(source, target, options);
        }

        void delete(Path file) throws IOException {
            Files.deleteIfExists(file);
        }

        void pause(long milliseconds) throws InterruptedException {
            Thread.sleep(milliseconds);
        }
    }

    private final Disk disk;
    // The folders whose abandoned temporary files were deleted, one time each
    private final Set<Path> cleaned = ConcurrentHashMap.newKeySet();

    PlayerFiles() {
        this(new Disk());
    }

    PlayerFiles(Disk disk) {
        this.disk = disk;
    }

    // The name of a file that a write renames at its end; a game gives none like it
    static boolean IsTemporary(Path file) {
        return file.getFileName() != null && TEMPORARY.matcher(file.getFileName().toString()).matches();
    }

    /**
     * A temporary file next to it, forced to the disk, then renamed: the file is never half written, even when the
     * system stops (a power cut) right after. Its folders are created.
     * @throws IOException if it can't be written (a root, a file in the place of a folder, no right, disk full)
     */
    void write(Path file, byte[] content) throws IOException {
        run(tries -> writeAtomically(tries, file, content));
    }

    // Nothing to delete: returns normally
    void delete(Path file) throws IOException {
        run(tries -> delete(tries, file));
    }

    private void run(IOperation operation) throws IOException {
        Tries tries = new Tries();
        try {
            operation.run(tries);
        } finally {
            tries.giveInterruptionBack();
        }
    }

    private void delete(Tries tries, Path file) throws IOException {
        tries.run(file, () -> disk.delete(file));
    }

    private void writeAtomically(Tries tries, Path file, byte[] content) throws IOException {
        Path absolute = file.toAbsolutePath();
        Path parent = absolute.getParent();
        Path name = absolute.getFileName();
        if (parent == null || name == null)
            throw new IOException("A root is not a file: " + file);
        Files.createDirectories(parent);
        if (cleaned.add(parent))
            DeleteAbandoned(parent);
        Path temporary = Files.createTempFile(parent, name + ".", TEMPORARY_SUFFIX);
        try {
            // The content on the disk before the renaming: else the system may keep the new name with no content
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining())
                    channel.write(buffer);
                channel.force(true);
            }
            tries.run(absolute, () -> replace(temporary, absolute));
        } catch (IOException | RuntimeException e) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException notDeleted) {
                // The failure to report is the one of the write
                e.addSuppressed(notDeleted);
            }
            throw e;
        }
    }

    // The temporary files of the runs that stopped in the middle of a write. A failure is not the one of the write
    private static void DeleteAbandoned(Path folder) {
        Instant limit = Instant.now().minus(ABANDONED);
        try (DirectoryStream<Path> files = Files.newDirectoryStream(folder, PlayerFiles::IsTemporary)) {
            for (Path file : files) {
                if (Files.isRegularFile(file) && Files.getLastModifiedTime(file).toInstant().isBefore(limit))
                    Files.deleteIfExists(file);
            }
        } catch (IOException | DirectoryIteratorException e) {
            Logger.Debug(Logger.CATEGORY_PLAYER_DATA, "Player data: the abandoned temporary files of " + folder
                    + " can't be deleted: " + e);
        }
    }

    private void replace(Path temporary, Path file) throws IOException {
        try {
            disk.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            disk.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private interface IOperation {
        void run(Tries tries) throws IOException;
    }

    private interface IDiskCall {
        void run() throws IOException;
    }

    /**
     * The tries of one operation, which share the longest wait. An interruption never cuts them (the write would be
     * lost): it is noted, then given back to the thread at the end of the operation.
     */
    private final class Tries {
        private long waited;
        private boolean interrupted = Thread.interrupted();

        void run(Path file, IDiskCall call) throws IOException {
            long next = FIRST_PAUSE;
            while (true) {
                try {
                    call.run();
                    return;
                } catch (FileSystemException e) {
                    long pause = Math.min(next, MAX_WAIT - waited);
                    if (pause <= 0 || !MayBeHeld(e, file))
                        throw e;
                    pause(pause);
                    waited += pause;
                    next *= 2;
                }
            }
        }

        private void pause(long milliseconds) {
            while (true) {
                try {
                    disk.pause(milliseconds);
                    return;
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
        }

        void giveInterruptionBack() {
            if (interrupted)
                Thread.currentThread().interrupt();
        }
    }

    // What Windows answers for a file held open: access denied, or a sharing violation, which has no class of its own
    private static boolean MayBeHeld(FileSystemException failure, Path file) {
        return (failure instanceof AccessDeniedException || failure.getClass() == FileSystemException.class)
                // The same answer, which no wait changes
                && !Files.isDirectory(file);
    }
}
