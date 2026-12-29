package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * A file of the data of the player that survives a damage: its last valid version is kept next to it, "slot1.json.bak"
 * for "slot1.json", and read when the file is damaged or missing. A damaged file is never copied there: the next write
 * puts it aside in "slot1.json.invalid". Got from {@link PlayerData#safeFile}; any thread.
 *
 * <p>Its operations keep the order of the ones of PlayerData on the same file, their futures complete on a worker and
 * only the latest one requested is done.
 */
public final class SafeFile {
    private final PlayerData playerData;
    private final Path file;
    private final String path;
    private final IContentCheck check;

    SafeFile(PlayerData playerData, Path file, String path, IContentCheck check) {
        this.playerData = playerData;
        this.file = file;
        this.path = path;
        this.check = check;
    }

    /** The path of the file in the folder of the player, normalized: "saves/slot1.json". */
    public String path() {
        return path;
    }

    /**
     * Writes this text (UTF-8); the valid version it replaces becomes the copy. The text is checked before this method
     * returns (a few milliseconds for a JSON of 300 KiB: a bigger one is better written from a worker). Not valid, it
     * is refused: the future fails with an IllegalArgumentException, and what was asked before is still written. The
     * future also fails with the IOException of the disk; the version before is then still there.
     */
    public CompletableFuture<Void> write(String content) {
        Objects.requireNonNull(content, "content");
        return writeOwned(content.getBytes(StandardCharsets.UTF_8), false);
    }

    /** The same with bytes, copied at the call. */
    public CompletableFuture<Void> write(byte[] content) {
        Objects.requireNonNull(content, "content");
        return writeOwned(content.clone(), false);
    }

    /**
     * Writes this text (UTF-8) in the place of something else, not as its next version (another game in the same slot):
     * the copy is deleted, and what the file held does not become the new one. Checked and failing as {@link #write},
     * the file then still holds what it had.
     */
    public CompletableFuture<Void> replace(String content) {
        Objects.requireNonNull(content, "content");
        return writeOwned(content.getBytes(StandardCharsets.UTF_8), true);
    }

    private CompletableFuture<Void> writeOwned(byte[] content, boolean replaces) {
        // Here, not on the worker: a refused content must not replace the write that waits
        Optional<String> damage = PlayerFiles.Damage(check, content);
        if (damage.isEmpty())
            return replaces ? playerData.requestReplacement(file, content, check)
                    : playerData.request(file, content, check);

        IllegalArgumentException refusal = new IllegalArgumentException("Player data: the content to write in " + path
                + " is not valid (" + damage.get() + ")");
        Logger.Error(Logger.CATEGORY_PLAYER_DATA, refusal.getMessage() + ", refused");
        return CompletableFuture.failedFuture(refusal);
    }

    /** Deletes the file, its copy and the damaged content put aside; nothing to delete completes normally. */
    public CompletableFuture<Void> delete() {
        return playerData.request(file, null, check);
    }

    /**
     * The content of the file or, if it is damaged or missing, of its copy (with a WARNING); a write waiting is seen.
     * Nothing changes on the disk. It blocks for the time of the reading.
     * @throws IOException if the system refuses to read the file, or its copy when it is needed: neither absent nor
     *                     damaged, so not to be written over
     */
    public SafeContent read() throws IOException {
        PlayerData.Waiting waiting = playerData.waiting(file);
        // Checked by write
        if (waiting.content != null && waiting.check == check)
            return new SafeContent(ESafeState.VALID, waiting.content);

        Optional<byte[]> content = waiting.asked ? Optional.ofNullable(waiting.content) : playerData.readDisk(file);
        Optional<String> damage = content.flatMap(bytes -> PlayerFiles.Damage(check, bytes));
        if (content.isPresent() && damage.isEmpty())
            return new SafeContent(ESafeState.VALID, content.get());

        Optional<byte[]> copy = waiting.deletesCopies ? Optional.empty() : playerData.readDisk(PlayerFiles.Backup(file));
        if (content.isEmpty() && copy.isEmpty())
            return new SafeContent(ESafeState.ABSENT, null);

        String problem = "Player data: " + path + (damage.isPresent() ? " is damaged (" + damage.get() + ")" : " is missing");
        Optional<String> copyDamage = copy.flatMap(bytes -> PlayerFiles.Damage(check, bytes));
        if (copy.isPresent() && copyDamage.isEmpty()) {
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, problem + ", its copy " + path + PlayerFiles.BACKUP + " is read");
            return new SafeContent(ESafeState.BACKUP, copy.get());
        }

        Logger.Warn(Logger.CATEGORY_PLAYER_DATA, problem + ", its copy " + path + PlayerFiles.BACKUP
                + copyDamage.map(reason -> " too (" + reason + ")").orElse(" does not exist"));
        return new SafeContent(ESafeState.DAMAGED, null);
    }

    /** The file or its copy is there, damaged or not, or a write waits (false if a delete waits): read is not ABSENT. */
    public boolean exists() {
        PlayerData.Waiting waiting = playerData.waiting(file);
        return (waiting.asked ? waiting.content != null : playerData.isOnDisk(file))
                || (!waiting.deletesCopies && playerData.isOnDisk(PlayerFiles.Backup(file)));
    }
}
