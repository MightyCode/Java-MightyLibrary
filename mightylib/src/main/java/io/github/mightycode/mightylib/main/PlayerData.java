package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;


/**
 * The data of the player (saves, screenshots, the player's layer of the configurations): one folder
 * (EngineConfig.setPlayerDataFolder) and its files, named by a path relative to it with "/" ("saves/slot1.json").
 * A path that leaves the folder is refused: the game writes nowhere else.
 *
 * <p>write and delete run on a worker; a file is written atomically (a temporary file next to it, then renamed), so
 * it is never half written. For each file the operations keep their order and only the latest one requested is
 * done: the futures of the operations it replaced complete with it. Two files are independent. read and exists
 * answer at once and see an operation still waiting (its content, or no file for a delete). Any thread.
 *
 * <p>The futures complete on a worker: what the game chains to them (thenRun, whenComplete…) runs there, or at once
 * on the calling thread if the future is already done. To touch the scene or OpenGL, go back to the main thread
 * (MainThread.Execute), or check isDone in update.
 *
 * <p>The engine has one, Engine.playerData(), and waits for its operations when it stops, after the scenes, the
 * services and the hooks of the plugins (they may still write): an operation asked later is refused. Another one on
 * the same folder would not keep the order of the engine's one.
 */
public final class PlayerData {
    private static final int MAX_FAILURES = 20;
    // "C:" and the like: a drive, never a relative path
    private static final Pattern DRIVE = Pattern.compile("^[A-Za-z]:.*");

    private final Path folder;
    private final Executor executor;

    private final Object lock = new Object();
    // Guarded by lock: the files with an operation waiting or being done
    private final Map<Path, FileQueue> files = new HashMap<>();
    // Guarded by lock: the latest failures, the oldest first
    private final Deque<JSONObject> failures = new ArrayDeque<>();
    // Guarded by lock: the engine stops, no operation is accepted any more
    private boolean closed;

    /**
     * The data of the player in this folder (relative to the working folder, or absolute), written by the workers of
     * the engine of the caller ({@link Workers#Executor()}). The engine creates its own: Engine.playerData().
     */
    public PlayerData(Path folder) {
        this(folder, Workers.Executor());
    }

    // The engine: its own workers. Tests: an executor that runs the operations when the test wants
    PlayerData(Path folder, Executor executor) {
        this.folder = Objects.requireNonNull(folder, "folder").toAbsolutePath().normalize();
        this.executor = Objects.requireNonNull(executor, "executor");
    }

    // The folder, absolute and normalized (it may not exist yet)
    public Path folder() {
        return folder;
    }

    /**
     * The file of this path in the folder, absolute and normalized.
     * @throws IllegalArgumentException for an empty or absolute path, a drive ("C:"), a "\", or a path that leaves
     *                                  the folder ("../x", "a/../../x") or is the folder itself
     */
    public Path resolve(String path) {
        if (path == null || path.isEmpty())
            throw new IllegalArgumentException("A path of the player data can't be empty");
        if (path.startsWith("/") || DRIVE.matcher(path).matches())
            throw new IllegalArgumentException("A path of the player data is relative to its folder ->" + path + "<-");
        if (path.indexOf('\\') >= 0)
            throw new IllegalArgumentException("A path of the player data separates its folders with \"/\" ->" + path + "<-");

        Path relative;
        try {
            relative = Path.of(path);
        } catch (InvalidPathException e) {
            throw new IllegalArgumentException("Invalid path of the player data ->" + path + "<-: " + e.getReason(), e);
        }
        if (relative.isAbsolute())
            throw new IllegalArgumentException("A path of the player data is relative to its folder ->" + path + "<-");

        Path file = folder.resolve(relative).normalize();
        if (!file.startsWith(folder) || file.equals(folder))
            throw new IllegalArgumentException("A path of the player data stays in its folder ->" + path + "<-");

        return file;
    }

    // ---- Writing ----

    /**
     * Writes this text (UTF-8) in the file, its folders created. The future completes once the file holds this
     * content or a newer one; it fails with the IOException (and a WARNING) if the file can't be written. It
     * completes on a worker: go back to the main thread (MainThread.Execute) for the scene or OpenGL.
     */
    public CompletableFuture<Void> write(String path, String content) {
        Objects.requireNonNull(content, "content");
        return request(path, content.getBytes(StandardCharsets.UTF_8));
    }

    // The same with bytes, copied at the call
    public CompletableFuture<Void> write(String path, byte[] content) {
        Objects.requireNonNull(content, "content");
        return request(path, content.clone());
    }

    // Deletes the file (nothing to delete: completes normally); fails and completes on a worker like write
    public CompletableFuture<Void> delete(String path) {
        return request(path, null);
    }

    private CompletableFuture<Void> request(String path, byte[] content) {
        Path file = resolve(path);
        Operation operation = new Operation(logical(file), content);
        CompletableFuture<Void> future = new CompletableFuture<>();

        // The log of the engine is written there (LogFile): a write of the game would mix with it or be rotated away
        if (file.startsWith(folder.resolve(LogFile.FOLDER))) {
            IllegalArgumentException refusal = new IllegalArgumentException("Player data: " + operation.name() + " "
                    + operation.path + " in " + LogFile.FOLDER + "/, the folder of the log of the engine");
            Logger.Error(Logger.CATEGORY_PLAYER_DATA, refusal.getMessage() + ", refused");
            future.completeExceptionally(refusal);
            return future;
        }

        FileQueue queue = null;
        boolean schedule = false;
        synchronized (lock) {
            if (!closed) {
                queue = files.computeIfAbsent(file, key -> new FileQueue());
                // The replaced operation is never done: its futures complete with this one
                if (queue.next != null)
                    operation.futures.addAll(queue.next.futures);
                operation.futures.add(future);
                queue.next = operation;

                schedule = !queue.draining;
                queue.draining = true;
            }
        }

        // A mistake of the game: everything that writes is released before the shutdown of the player data
        if (queue == null) {
            IllegalStateException failure = new IllegalStateException("Player data: " + operation.name() + " "
                    + operation.path + " asked after the shutdown of the engine");
            Logger.Error(Logger.CATEGORY_PLAYER_DATA, failure.getMessage() + ", refused");
            future.completeExceptionally(failure);
            return future;
        }

        if (schedule) {
            FileQueue drained = queue;
            try {
                executor.execute(() -> drain(file, drained));
            } catch (RuntimeException e) {
                abandon(file, queue, e);
            }
        }

        return future;
    }

    // The executor refused the task: nothing will do the operations of the file
    private void abandon(Path file, FileQueue queue, RuntimeException cause) {
        Operation operation;
        synchronized (lock) {
            operation = queue.next;
            queue.next = null;
            queue.draining = false;
            files.remove(file, queue);
            lock.notifyAll();
        }
        Logger.Error(Logger.CATEGORY_PLAYER_DATA, "Player data: no worker to write " + logical(file), cause);
        if (operation != null)
            operation.fail(cause);
    }

    // On a worker: the operations of this file, the latest one each time, until none waits
    private void drain(Path file, FileQueue queue) {
        while (true) {
            Operation operation;
            synchronized (lock) {
                operation = queue.next;
                queue.next = null;
                queue.running = operation;
                if (operation == null) {
                    queue.draining = false;
                    files.remove(file, queue);
                    lock.notifyAll();
                    return;
                }
            }

            Exception failure = null;
            try {
                if (operation.content == null)
                    Files.deleteIfExists(file);
                else
                    WriteAtomically(file, operation.content);
            } catch (IOException | RuntimeException e) {
                failure = e;
            }

            synchronized (lock) {
                queue.running = null;
                if (failure != null)
                    addFailure(operation, failure);
            }

            if (failure == null) {
                operation.complete();
            } else {
                Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "Player data: can't " + (operation.content == null ? "delete " : "write ")
                        + operation.path + ": " + Describe(failure));
                operation.fail(failure);
            }
        }
    }

    // Under lock
    private void addFailure(Operation operation, Exception failure) {
        JSONObject entry = new JSONObject();
        entry.put("path", operation.path);
        entry.put("operation", operation.name());
        entry.put("message", Describe(failure));
        entry.put("date", Instant.now().toString());
        failures.addLast(entry);
        while (failures.size() > MAX_FAILURES)
            failures.removeFirst();
    }

    private static String Describe(Exception failure) {
        return failure.getClass().getSimpleName() + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
    }

    /**
     * A temporary file next to it, forced to the disk, then renamed: the file is never half written, even when the
     * system stops (a power cut) right after. Its folders are created.
     * @throws IOException if it can't be written (a root, a file in the place of a folder, no right, disk full)
     */
    static void WriteAtomically(Path file, byte[] content) throws IOException {
        Path absolute = file.toAbsolutePath();
        Path parent = absolute.getParent();
        Path name = absolute.getFileName();
        if (parent == null || name == null)
            throw new IOException("A root is not a file: " + file);
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, name.toString(), ".tmp");
        try {
            // The content on the disk before the renaming: else the system may keep the new name with no content
            try (FileChannel channel = FileChannel.open(temporary, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                ByteBuffer buffer = ByteBuffer.wrap(content);
                while (buffer.hasRemaining())
                    channel.write(buffer);
                channel.force(true);
            }
            try {
                Files.move(temporary, absolute, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, absolute, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    // ---- Reading ----

    /**
     * The content of the file, or the content an operation waiting will write; empty if there is no file or a
     * delete waits.
     * @throws IOException if the file exists but can't be read (never empty in that case: a game must not take an
     *                     unreadable save for an absent one)
     */
    public Optional<byte[]> read(String path) throws IOException {
        Path file = resolve(path);
        synchronized (lock) {
            Operation waiting = latest(file);
            if (waiting != null)
                return waiting.content == null ? Optional.empty() : Optional.of(waiting.content.clone());
        }

        try {
            return Optional.of(Files.readAllBytes(file));
        } catch (NoSuchFileException e) {
            return Optional.empty();
        }
    }

    // read, as UTF-8 text
    public Optional<String> readString(String path) throws IOException {
        return read(path).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
    }

    // The file exists, or an operation waiting will write it (false if a delete waits)
    public boolean exists(String path) {
        Path file = resolve(path);
        synchronized (lock) {
            Operation waiting = latest(file);
            if (waiting != null)
                return waiting.content != null;
        }

        return Files.isRegularFile(file);
    }

    // Under lock: the latest operation requested on the file and not finished, null if none
    private Operation latest(Path file) {
        FileQueue queue = files.get(file);
        if (queue == null)
            return null;

        return queue.next != null ? queue.next : queue.running;
    }

    // ---- Engine and commands ----

    /**
     * Waits until no operation waits or runs, at most this long.
     * @return the paths of the files whose operations are not finished, sorted (empty: everything is done)
     */
    List<String> awaitPending(long timeout, TimeUnit unit) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        synchronized (lock) {
            try {
                long remaining;
                while (!files.isEmpty() && (remaining = deadline - System.nanoTime()) > 0)
                    TimeUnit.NANOSECONDS.timedWait(lock, remaining);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            return new ArrayList<>(pendingLocked().keySet());
        }
    }

    /**
     * The engine stops: refuses the operations asked from now on, then waits for the others, at most this long.
     * @return the paths of the files whose operations are not finished, sorted
     */
    List<String> shutdown(long timeout, TimeUnit unit) {
        synchronized (lock) {
            closed = true;
        }

        return awaitPending(timeout, unit);
    }

    // The operations waiting or running, by path, sorted: "write" or "delete"
    Map<String, String> pending() {
        synchronized (lock) {
            return pendingLocked();
        }
    }

    private Map<String, String> pendingLocked() {
        Map<String, String> pending = new TreeMap<>();
        for (Map.Entry<Path, FileQueue> entry : files.entrySet()) {
            Operation operation = entry.getValue().next != null ? entry.getValue().next : entry.getValue().running;
            // None: the last one is done, its worker completes its futures before the file leaves the queues
            if (operation != null)
                pending.put(logical(entry.getKey()), operation.name());
        }

        return pending;
    }

    // The other packages of the engine reach them through MainAccess
    static {
        MainAccess.setPlayerData(new Access());
    }

    private static final class Access implements MainAccess.IPlayerDataAccess {
        @Override
        public Map<String, String> pending(PlayerData data) { return data.pending(); }

        @Override
        public List<JSONObject> failures(PlayerData data) { return data.failures(); }
    }

    // The latest failures (at most 20), the oldest first: path, operation, message, date
    List<JSONObject> failures() {
        synchronized (lock) {
            List<JSONObject> copies = new ArrayList<>(failures.size());
            for (JSONObject failure : failures)
                copies.add(new JSONObject(failure.toMap()));
            return copies;
        }
    }

    // The path of a file of the folder, with "/"
    private String logical(Path file) {
        return folder.relativize(file).toString().replace(File.separatorChar, '/');
    }

    private static final class FileQueue {
        // The latest operation requested, not started; null if none
        Operation next;
        // The operation a worker does; null if none
        Operation running;
        // A task of a worker does the operations of the file, or will
        boolean draining;
    }

    private static final class Operation {
        final String path;
        // Null: delete
        final byte[] content;
        // Of this operation and of the ones it replaced
        final List<CompletableFuture<Void>> futures = new ArrayList<>(1);

        Operation(String path, byte[] content) {
            this.path = path;
            this.content = content;
        }

        String name() {
            return content == null ? "delete" : "write";
        }

        void complete() {
            for (CompletableFuture<Void> future : futures)
                future.complete(null);
        }

        void fail(Throwable failure) {
            for (CompletableFuture<Void> future : futures)
                future.completeExceptionally(failure);
        }
    }
}
