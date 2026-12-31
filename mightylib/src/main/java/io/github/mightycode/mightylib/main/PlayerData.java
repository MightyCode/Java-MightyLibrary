package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.internal.SeenFiles;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.internal.LogFile;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Collectors;


/**
 * The data of the player (saves, screenshots, the player's layer of the configurations): one folder
 * (EngineConfig.setPlayerDataFolder) and its files, named by a path relative to it with "/" ("saves/slot1.json").
 * A path that leaves the folder is refused: the game writes nowhere else.
 *
 * <p>write and delete run on a worker; a file is written atomically (a temporary file next to it, then renamed), so
 * it is never half written; one that another program holds open is tried again, for one second at most. For each file
 * the operations keep their order and only the latest one requested is done: the futures of the operations it replaced
 * complete with it. Two files are independent. read and exists answer at once and see an operation still waiting (its
 * content, or no file for a delete). Any thread.
 *
 * <p>A file whose loss matters (a save) is better kept by {@link #safeFile}: its last valid version stays next to it.
 * {@link #jsonFile} adds the format of its content.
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
    private final PlayerFiles disk;

    private final Object lock = new Object();
    // Guarded by lock: the files with an operation waiting or being done
    private final Map<Path, FileQueue> files = new HashMap<>();
    // Guarded by lock: the latest failures, the oldest first
    private final Deque<JSONObject> failures = new ArrayDeque<>();
    // Guarded by lock: what a replay asked, never done on the disk; null when attached (setDetached)
    private Map<Path, FileQueue> detached;
    // Guarded by lock: what the replay reads in place of the disk; null when attached
    private SeenFiles given;
    // Guarded by lock: what the scene recorded reads (null: nothing is noted)
    private SeenFiles seen;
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
        this(folder, executor, new PlayerFiles());
    }

    // Tests: a disk that refuses what the test wants
    PlayerData(Path folder, Executor executor, PlayerFiles disk) {
        this.folder = Objects.requireNonNull(folder, "folder").toAbsolutePath().normalize();
        this.executor = Objects.requireNonNull(executor, "executor");
        this.disk = Objects.requireNonNull(disk, "disk");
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
     * Writes this text (UTF-8) in the file, its folders created. A name like "x.12.tmp" (digits, then .tmp) is refused
     * (IllegalArgumentException): the one of the temporary files. The future completes once the file holds this
     * content or a newer one; it fails with the IOException (and a WARNING) if the file can't be written. It
     * completes on a worker: go back to the main thread (MainThread.Execute) for the scene or OpenGL.
     */
    public CompletableFuture<Void> write(String path, String content) {
        Objects.requireNonNull(content, "content");
        return requestWrite(path, content.getBytes(StandardCharsets.UTF_8));
    }

    // The same with bytes, copied at the call
    public CompletableFuture<Void> write(String path, byte[] content) {
        Objects.requireNonNull(content, "content");
        return requestWrite(path, content.clone());
    }

    // Deletes the file (nothing to delete: completes normally); fails and completes on a worker like write
    public CompletableFuture<Void> delete(String path) {
        return request(resolve(path), null, null);
    }

    /**
     * This file with its last valid version kept next to it ("slot1.json.bak"), the check saying what is valid
     * ({@link IContentCheck#JSON}). Nothing is read nor written here. For a same file, always the same check.
     * @throws IllegalArgumentException for a path that {@link #resolve} or write refuses, or that ends with ".bak" or
     *                                  ".invalid", the files kept next to another one
     */
    public SafeFile safeFile(String path, IContentCheck check) {
        Objects.requireNonNull(check, "check");
        Path file = resolve(path);
        refuseTemporary(file);
        // Windows ignores the case
        String name = PlayerFiles.Name(file).toLowerCase(Locale.ROOT);
        if (name.endsWith(PlayerFiles.BACKUP) || name.endsWith(PlayerFiles.INVALID))
            throw new IllegalArgumentException("The path of a safe file can't end with " + PlayerFiles.BACKUP + " or "
                    + PlayerFiles.INVALID + " ->" + path + "<-");

        return new SafeFile(this, file, logical(file), check);
    }

    /**
     * A JSON object kept from one launch to the next (a progress, a history): a {@link #safeFile} with the format of
     * its content. Nothing is read nor written here.
     *
     * @param format the one the game writes, and the last one it reads: from 1, one more when what it keeps changes its
     *               form
     * @throws IllegalArgumentException for a format under 1, or a path that safeFile refuses
     */
    public JsonFile jsonFile(String path, int format) {
        return new JsonFile(safeFile(path, IContentCheck.JSON), format);
    }

    private CompletableFuture<Void> requestWrite(String path, byte[] content) {
        Path file = resolve(path);
        refuseTemporary(file);
        return request(file, content, null);
    }

    // A null content: a delete. The check: of a SafeFile, whose copies follow the file; null for the file alone
    CompletableFuture<Void> request(Path file, byte[] content, IContentCheck check) {
        return request(file, new Operation(logical(file), content, check));
    }

    // Of a SafeFile: a content that is not the next version of the file, whose copies are deleted
    CompletableFuture<Void> requestReplacement(Path file, byte[] content, IContentCheck check) {
        Operation operation = new Operation(logical(file), content, check);
        operation.copiesFirst = true;
        return request(file, operation);
    }

    private CompletableFuture<Void> request(Path file, Operation operation) {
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
        boolean kept = false;
        synchronized (lock) {
            if (detached != null) {
                kept = true;
                keep(file, operation);
            } else if (!closed) {
                noteWrite(file);
                queue = files.computeIfAbsent(file, key -> new FileQueue());
                // The replaced operation is never done: its futures complete with this one
                if (queue.next != null) {
                    operation.futures.addAll(queue.next.futures);
                    // Except the copies of a deleted SafeFile: they would become the ones of the new file
                    operation.copiesFirst |= queue.next.deletesCopies();
                }
                operation.futures.add(future);
                queue.next = operation;

                schedule = !queue.draining;
                queue.draining = true;
            }
        }

        if (kept) {
            // On a worker, as after a write
            executor.execute(() -> future.complete(null));
            return future;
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

    // Under lock, detached: the latest operation of the file, that the reads find
    private void keep(Path file, Operation operation) {
        FileQueue queue = detached.computeIfAbsent(file, key -> new FileQueue());
        operation.copiesFirst |= queue.next != null && queue.next.deletesCopies();
        queue.next = operation;
    }

    // It would be hidden, then deleted with the abandoned ones
    private void refuseTemporary(Path file) {
        if (PlayerFiles.IsTemporary(file))
            throw new IllegalArgumentException("A path of the player data can't be the one of a temporary file "
                    + "(<name>.<digits>.tmp) ->" + logical(file) + "<-");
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
                execute(file, operation);
            } catch (IOException | RuntimeException e) {
                failure = e;
            }

            synchronized (lock) {
                queue.running = null;
                if (failure != null) {
                    addFailure(operation, failure);
                    // What it had to remove may still be there, and would become the copy of the next content
                    if (operation.deletesCopies() && queue.next != null)
                        queue.next.copiesFirst = true;
                }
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

    private void execute(Path file, Operation operation) throws IOException {
        if (operation.content == null) {
            if (operation.deletesCopies())
                disk.deleteSafe(file);
            else
                disk.delete(file);
        } else if (operation.copiesFirst) {
            disk.replaceSafe(file, operation.content);
        } else if (operation.check == null) {
            disk.write(file, operation.content);
        } else {
            disk.writeSafe(file, operation.content, operation.check);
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

        return readDisk(file);
    }

    // The disk alone; empty if there is no file
    static Optional<byte[]> ReadFile(Path file) throws IOException {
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

        return isOnDisk(file);
    }

    // The disk, or the one a replay gives
    Optional<byte[]> readDisk(Path file) throws IOException {
        String name = logical(file);
        synchronized (lock) {
            if (given != null && given.hasContent(name))
                return Optional.ofNullable(given.content(name));
            if (given != null && Boolean.FALSE.equals(given.exists(name)))
                return Optional.empty();
        }

        Optional<byte[]> content = ReadFile(file);
        synchronized (lock) {
            noteContent(file, content.orElse(null));
        }
        return content;
    }

    boolean isOnDisk(Path file) {
        synchronized (lock) {
            Boolean known = given == null ? null : given.exists(logical(file));
            if (known != null)
                return known;
        }

        boolean exists = Files.isRegularFile(file);
        synchronized (lock) {
            if (seen != null)
                seen.noteExists(logical(file), exists);
        }
        return exists;
    }

    private String folderName(Path listed) { return listed.equals(folder) ? "" : logical(listed); }

    // Under lock
    private void noteContent(Path file, byte[] content) {
        if (seen != null)
            seen.noteContent(logical(file), content);
    }

    // Under lock
    private void noteWrite(Path file) {
        if (seen != null && !seen.isWritten(logical(file)))
            seen.noteWrite(logical(file), Files.isRegularFile(file), logical(PlayerFiles.Backup(file)),
                    logical(PlayerFiles.Invalid(file)));
    }

    /**
     * The paths of the files directly in this folder ("saves", or "" for the folder of the player), sorted, for the
     * other methods: the file an operation waiting will write is there, the one a delete waiting will remove is not.
     * Neither the folders nor the temporary files of the writes. Empty if the folder does not exist.
     * @throws IOException if it can't be read, or is a file
     * @throws IllegalArgumentException for a path that {@link #resolve} refuses
     */
    public List<String> list(String folder) throws IOException {
        Objects.requireNonNull(folder, "folder");
        Path listed = folder.isEmpty() ? this.folder : resolve(folder);

        // Before the disk: an operation finished between the two is then seen in both, never in none
        Set<Path> written = new HashSet<>();
        Set<Path> deleted = new HashSet<>();
        synchronized (lock) {
            boolean known = given != null && given.files(folderName(listed)) != null;
            Map<Path, FileQueue> asked = known ? new HashMap<>() : new HashMap<>(files);
            if (detached != null)
                asked.putAll(detached);
            for (Map.Entry<Path, FileQueue> entry : asked.entrySet()) {
                Path file = entry.getKey();
                if (!listed.equals(file.getParent()))
                    continue;

                Operation waiting = latest(file);
                if (waiting != null)
                    (waiting.content == null ? deleted : written).add(file);
                if (entry.getValue().deletesCopies()) {
                    deleted.add(PlayerFiles.Backup(file));
                    deleted.add(PlayerFiles.Invalid(file));
                }
            }
        }

        // Paths, not names: Windows ignores the case. The name on the disk is the one kept
        Set<Path> found = listDisk(listed);
        found.removeAll(deleted);
        found.addAll(written);
        synchronized (lock) {
            if (seen != null)
                seen.noteFolder(folderName(listed), found.stream().map(this::logical).collect(Collectors.toSet()));
        }

        return found.stream().map(this::logical).sorted().collect(Collectors.toList());
    }

    private Set<Path> listDisk(Path listed) throws IOException {
        synchronized (lock) {
            Collection<String> names = given == null ? null : given.files(folderName(listed));
            if (names != null)
                return names.stream().map(folder::resolve).collect(Collectors.toCollection(HashSet::new));
        }

        Set<Path> found = new HashSet<>();
        try (DirectoryStream<Path> entries = Files.newDirectoryStream(listed)) {
            for (Path entry : entries) {
                if (!PlayerFiles.IsTemporary(entry) && Files.isRegularFile(entry))
                    found.add(entry);
            }
        } catch (NoSuchFileException e) {
            // No folder yet: only what a write waiting will create
            found.clear();
        } catch (DirectoryIteratorException e) {
            throw e.getCause();
        }
        return found;
    }

    // Of SafeFile: what is asked on this file and not finished
    Waiting waiting(Path file) {
        synchronized (lock) {
            FileQueue queue = queue(file);
            return new Waiting(latest(file), queue != null && queue.deletesCopies());
        }
    }

    // Under lock: what a replay asked wins, then what its scene had read, not the writes of the player that still wait
    private FileQueue queue(Path file) {
        FileQueue kept = detached == null ? null : detached.get(file);
        if (kept != null)
            return kept;
        return given != null && given.exists(logical(file)) != null ? null : files.get(file);
    }

    // Under lock: the latest operation requested on the file and not finished, null if none
    private Operation latest(Path file) {
        FileQueue queue = queue(file);
        if (queue == null)
            return null;

        Operation latest = queue.next != null ? queue.next : queue.running;
        // Done, its future completes: the disk holds it
        if (latest == null)
            return null;

        // Asked before the scene: it finds it there
        noteContent(file, latest.content);
        if (queue.deletesCopies()) {
            noteContent(PlayerFiles.Backup(file), null);
            noteContent(PlayerFiles.Invalid(file), null);
        }
        return latest;
    }

    // ---- Engine and commands ----

    /**
     * Waits until no operation waits or runs, at most this long. An interruption does not cut the wait short, the
     * writes it would give up would be lost: the flag is set again at the end.
     * @return the paths of the files whose operations are not finished, sorted (empty: everything is done)
     */
    List<String> awaitPending(long timeout, TimeUnit unit) {
        long deadline = System.nanoTime() + unit.toNanos(timeout);
        boolean interrupted = false;
        try {
            synchronized (lock) {
                long remaining;
                while (!files.isEmpty() && (remaining = deadline - System.nanoTime()) > 0) {
                    try {
                        TimeUnit.NANOSECONDS.timedWait(lock, remaining);
                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }

                return new ArrayList<>(pendingLocked().keySet());
            }
        } finally {
            if (interrupted)
                Thread.currentThread().interrupt();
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

        @Override
        public void note(PlayerData data, SeenFiles seen) {
            synchronized (data.lock) {
                data.seen = seen;
            }
        }

        @Override
        public void detach(PlayerData data, SeenFiles given) {
            synchronized (data.lock) {
                data.given = given;
                data.detached = given == null ? null : new HashMap<>();
            }
        }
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

    static final class Waiting {
        // An operation waits or runs: the file will hold the content, or be deleted if it is null
        final boolean asked;
        // Never changed: not copied
        final byte[] content;
        // The one that accepted the content, null for a write without check
        final IContentCheck check;
        // The files kept next to it are deleted, even if they are still on the disk
        final boolean deletesCopies;

        private Waiting(Operation latest, boolean deletesCopies) {
            asked = latest != null;
            content = latest == null ? null : latest.content;
            check = latest == null ? null : latest.check;
            this.deletesCopies = deletesCopies;
        }
    }

    private static final class FileQueue {
        // The latest operation requested, not started; null if none
        Operation next;
        // The operation a worker does; null if none
        Operation running;
        // A task of a worker does the operations of the file, or will
        boolean draining;

        boolean deletesCopies() {
            return (next != null && next.deletesCopies()) || (running != null && running.deletesCopies());
        }
    }

    private static final class Operation {
        final String path;
        // Null: delete
        final byte[] content;
        // Of the SafeFile that asked it, null for PlayerData
        final IContentCheck check;
        // The copies are deleted before it: it takes the place of another content (SafeFile.replace), or of a delete of
        // a SafeFile that was not done
        boolean copiesFirst;
        // Of this operation and of the ones it replaced
        final List<CompletableFuture<Void>> futures = new ArrayList<>(1);

        Operation(String path, byte[] content, IContentCheck check) {
            this.path = path;
            this.content = content;
            this.check = check;
        }

        boolean deletesCopies() {
            return copiesFirst || (check != null && content == null);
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
