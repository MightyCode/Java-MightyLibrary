package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * A JSON object the game keeps for the player from one launch to the next, whatever the save played: a progress, a
 * history. It is a {@link SafeFile} (damaged, its last valid version is read) that also holds the format of its
 * content, in "format". A file that the system refuses to read, or of a later format, is locked: this object never
 * writes over it. Got from {@link PlayerData#jsonFile}; any thread.
 */
public final class JsonFile {
    /** The property that holds the format, written by the engine. */
    public static final String FORMAT = "format";

    private static final int FIRST_FORMAT = 1;

    private final SafeFile file;
    private final int format;
    // Guarded by this: whether the file was looked at, and whether it must not be written
    private boolean looked, locked;

    JsonFile(SafeFile file, int format) {
        if (format < FIRST_FORMAT)
            throw new IllegalArgumentException("The format of " + file.path() + " is " + format + ", not one from "
                    + FIRST_FORMAT);

        this.file = file;
        this.format = format;
    }

    /** The path of the file in the folder of the player, normalized: "progress.json". */
    public String path() {
        return file.path();
    }

    /**
     * What the file or its copy holds, a new object at each call; empty without file, and with a WARNING for a damaged
     * one without valid copy or for one that is then locked. Its {@link #FORMAT} says what the game has to convert: 1
     * when the file has none, never more than the format of the game. It blocks for the time of the reading.
     */
    public synchronized Optional<JSONObject> read() {
        looked = true;
        SafeContent content;
        try {
            content = file.read();
        } catch (IOException e) {
            lock("can't be read (" + e + ")");
            return Optional.empty();
        }

        // Checked by the file: one JSON object
        Optional<JSONObject> json = content.text().map(JSONObject::new);
        if (json.isEmpty())
            return json;

        Object written = json.get().opt(FORMAT);
        if (written == null) {
            json.get().put(FORMAT, FIRST_FORMAT);
            return json;
        }
        if (written instanceof Integer && (Integer) written >= FIRST_FORMAT && (Integer) written <= format)
            return json;

        lock("has the format " + written + ", which this game does not know (its own is " + format + ")");
        return Optional.empty();
    }

    // For the life of this object: what the game keeps from now on did not start from what the file holds
    private void lock(String why) {
        locked = true;
        Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "Player data: " + path() + " " + why
                + ": it stays as it is, nothing is written in it");
    }

    /**
     * True once the file was found to be one not to write over: what the game keeps from now on is lost when it stops,
     * which the player may be told. It stays so for the life of this object.
     */
    public synchronized boolean isLocked() {
        return locked;
    }

    /**
     * Writes this object with the format of the game, whatever its own {@link #FORMAT} says; the object is not changed,
     * nor used after the call. A file not read yet is read first, to know whether it is locked. The text is made and
     * checked on the calling thread, as by {@link SafeFile#write(String)}.
     *
     * @return done once the file is written, on a worker, or at once for a locked file, which is not written; failed
     *         with the IOException of the disk
     */
    public synchronized CompletableFuture<Void> write(JSONObject json) {
        Objects.requireNonNull(json, "json");
        if (!looked)
            read();
        if (locked)
            return CompletableFuture.completedFuture(null);

        JSONObject written = new JSONObject();
        for (String key : json.keySet())
            written.put(key, json.get(key));
        return file.write(written.put(FORMAT, format).toString());
    }
}
