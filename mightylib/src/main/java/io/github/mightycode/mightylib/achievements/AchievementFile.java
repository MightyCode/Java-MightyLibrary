package io.github.mightycode.mightylib.achievements;

import io.github.mightycode.mightylib.main.JsonFile;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.concurrent.CompletableFuture;

// What the player has of a namespace, by the path of the identifier: achievements/game.json. An entry of nothing
// declared (a mod removed) stays in it, as one that can't be read. Damaged, the version before is read again; of a later
// format or refused by the system, it is never written (JsonFile). Main thread
final class AchievementFile {
    static final String FOLDER = "achievements/";

    private static final int FORMAT = 1;
    private static final String UNLOCKED = "unlocked";
    private static final String COUNTERS = "counters";

    private final JsonFile file;
    private final JSONObject content;
    private final JSONObject unlocked;
    private final JSONObject counters;
    // The end of the last write asked; failed when the file is not to be written
    private CompletableFuture<Void> written = CompletableFuture.completedFuture(null);

    AchievementFile(PlayerData playerData, String namespace) {
        file = playerData.jsonFile(FOLDER + namespace + ".json", FORMAT);
        content = file.read().orElseGet(JSONObject::new);
        unlocked = section(UNLOCKED);
        counters = section(COUNTERS);
    }

    private JSONObject section(String name) {
        Object section = content.opt(name);
        if (section instanceof JSONObject)
            return (JSONObject) section;
        if (section != null)
            warn(name, section);
        JSONObject empty = new JSONObject();
        content.put(name, empty);
        return empty;
    }

    private void warn(String what, Object value) {
        Logger.Warn(Logger.CATEGORY_PLAYER_DATA, "Achievements: " + what + " in " + file.path() + " can't be "
                + JSONObject.valueToString(value) + ", ignored");
    }

    boolean isLocked() { return file.isLocked(); }

    // By kind: the achievements, else the counters
    JSONObject entries(boolean ofCounters) { return ofCounters ? counters : unlocked; }

    // Null when it is not unlocked
    Instant unlockedAt(String key) {
        Object value = unlocked.opt(key);
        if (value == null)
            return null;
        Instant date = Date(value);
        if (date == null)
            warn(UNLOCKED + " " + key, value);
        return date;
    }

    // Null for what is not a date
    static Instant Date(Object value) {
        if (!(value instanceof String))
            return null;
        try {
            return Instant.parse((String) value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    long counter(String key) {
        Object value = counters.opt(key);
        if (value == null)
            return 0;
        long count = Count(value);
        if (count < 0)
            warn(COUNTERS + " " + key, value);
        return Math.max(0, count);
    }

    // Negative for what is not a count
    static long Count(Object value) {
        return value instanceof Integer || value instanceof Long ? ((Number) value).longValue() : -1;
    }

    // Null or 0 removes the entry. Written by write only
    void setUnlocked(String key, Instant date) { unlocked.put(key, date == null ? null : date.toString()); }

    void setCounter(String key, long value) { counters.put(key, value == 0 ? null : (Object) value); }

    // Only the latest version is written (PlayerData), which reports a failure
    void write() {
        written = file.isLocked() ? CompletableFuture.failedFuture(new IOException("Never written: " + file.path()))
                : file.write(content);
    }

    // Completes once what was asked is on the disk, on a worker; fails if it is not
    CompletableFuture<Void> written() { return written; }
}
