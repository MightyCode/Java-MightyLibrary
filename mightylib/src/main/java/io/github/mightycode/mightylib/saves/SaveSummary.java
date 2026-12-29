package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.saves.internal.SavedJson;
import org.json.JSONObject;

import java.time.DateTimeException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What a menu shows of a save without playing it ({@link GameSave#summary}): when, where and by which version of the
 * game it was written, how long it was played, and the values the game puts there (the name of the room, the number of
 * hearts). Nothing of the game played depends on it: what is wrong in the file is left out, the save stays whole.
 *
 * <p>The slot, the date and the version are filled at each write, before Scene.onSaving and the plugins, which may
 * change them for this write. One thread, as its save.
 */
public final class SaveSummary {
    // Of the game played, the same in all its copies: never written over by another one that is resumed
    private UUID id = UUID.randomUUID();
    // The three null when unknown
    private String slot;
    private Instant date;
    private String gameVersion;
    private double playTime;
    private final Map<String, SavedValues> values = new LinkedHashMap<>();
    // What the file had wrong, left out; null for nothing
    private String problem;

    SaveSummary() {}

    UUID id() {
        return id;
    }

    /**
     * The slot the save was played in when it was written: not always the one that holds it, for a copy
     * ({@link GameSaves#writeCopy}) or the write at the exit in a slot apart ({@link GameSaves#setExitSlot}).
     * {@code null} when unknown: before the first write, or if the file does not tell it.
     */
    public String slot() {
        return slot;
    }

    void setSlot(String slot) {
        this.slot = slot;
    }

    /** When the save was last written; {@code null} before the first write, or when the game took it out. */
    public Instant date() {
        return date;
    }

    /** Replaces the date of the write in progress (Scene.onSaving); {@code null} takes it out. */
    public SaveSummary setDate(Instant date) {
        this.date = date;
        return this;
    }

    /** The version of the game that last wrote the save (Engine.projectVersion); {@code null} when unknown. */
    public String gameVersion() {
        return gameVersion;
    }

    /** Replaces the version of the write in progress (Scene.onSaving); {@code null} takes it out. */
    public SaveSummary setGameVersion(String gameVersion) {
        this.gameVersion = gameVersion;
        return this;
    }

    /**
     * How long the save was played, in seconds of real time, the pauses of the game left out: it advances at each tick
     * while the save is played ({@link GameSaves#setPlayTimeCounted}).
     */
    public double playTime() {
        return playTime;
    }

    /**
     * Corrects the time played, in seconds: it goes on from there.
     *
     * @throws IllegalArgumentException for a negative or infinite time, or NaN
     */
    public SaveSummary setPlayTime(double seconds) {
        if (!isTime(seconds))
            throw new IllegalArgumentException("A time played is finite and not negative: " + seconds);
        playTime = seconds;
        return this;
    }

    private static boolean isTime(double seconds) {
        return Double.isFinite(seconds) && seconds >= 0;
    }

    /**
     * The values that the game, or one of its mods, shows of the save: those of a namespace, made at the first call. A
     * mod that is no longer there keeps its own.
     *
     * @throws IllegalArgumentException for a name that is not a namespace (a-z 0-9 _ . -)
     */
    public SavedValues values(String namespace) {
        return values.computeIfAbsent(GameSave.checked(namespace), name -> new SavedValues());
    }

    /** The values by namespace, in their order of creation, read-only. */
    public Map<String, SavedValues> values() {
        return Collections.unmodifiableMap(values);
    }

    // ---- JSON ----

    JSONObject toJson() {
        JSONObject json = new JSONObject().put("id", id.toString()).put("playTime", playTime);
        json.putOpt("slot", slot);
        json.putOpt("date", date == null ? null : date.toString());
        json.putOpt("version", gameVersion);
        JSONObject valuesJson = new JSONObject();
        for (Map.Entry<String, SavedValues> entry : values.entrySet()) {
            if (!entry.getValue().isEmpty())
                valuesJson.put(entry.getKey(), SavedJson.ToJson(entry.getValue()));
        }
        if (!valuesJson.isEmpty())
            json.put("values", valuesJson);
        return json;
    }

    // Never fails: a field of another type is left out, and told by problem. Called at each check of a file, so that it
    // logs nothing itself
    static SaveSummary FromJson(Object read) {
        SaveSummary summary = new SaveSummary();
        if (!(read instanceof JSONObject)) {
            summary.problem = "summary";
            return summary;
        }
        JSONObject json = (JSONObject) read;
        List<String> wrong = new ArrayList<>();
        summary.readFields(json, wrong);
        summary.readValues(json.opt("values"), wrong);
        summary.problem = wrong.isEmpty() ? null : String.join(", ", wrong);
        return summary;
    }

    private void readFields(JSONObject json, List<String> wrong) {
        String idText = Text(json, "id", wrong);
        if (idText != null) {
            try {
                id = UUID.fromString(idText);
            } catch (IllegalArgumentException e) {
                wrong.add("id");
            }
        }
        String slotName = Text(json, "slot", wrong);
        // Given to GameSaves.load by a menu
        if (slotName != null && !GameSaves.isSlot(slotName))
            wrong.add("slot");
        else
            slot = slotName;
        String dateText = Text(json, "date", wrong);
        if (dateText != null) {
            try {
                date = Instant.parse(dateText);
            } catch (DateTimeException e) {
                wrong.add("date");
            }
        }
        gameVersion = Text(json, "version", wrong);

        Object time = json.opt("playTime");
        if (time instanceof Number && isTime(((Number) time).doubleValue()))
            playTime = ((Number) time).doubleValue();
        else if (time != null)
            wrong.add("playTime");
    }

    // Null when absent, or of another type
    private static String Text(JSONObject json, String key, List<String> wrong) {
        Object value = json.opt(key);
        if (value == null || value instanceof String)
            return (String) value;
        wrong.add(key);
        return null;
    }

    private void readValues(Object read, List<String> wrong) {
        if (read == null)
            return;
        if (!(read instanceof JSONObject)) {
            wrong.add("values");
            return;
        }
        JSONObject json = (JSONObject) read;
        for (String namespace : json.keySet()) {
            JSONObject ofNamespace = json.optJSONObject(namespace);
            if (ofNamespace == null || !GameSave.isNamespace(namespace)) {
                wrong.add("values." + namespace);
                continue;
            }
            for (String key : ofNamespace.keySet()) {
                try {
                    SavedJson.Read(key, ofNamespace.get(key), values(namespace));
                } catch (IllegalArgumentException e) {
                    wrong.add("values." + namespace + "." + key);
                }
            }
        }
    }

    // The names of the fields of the file left out, null for none
    String problem() {
        return problem;
    }

    @Override
    public String toString() {
        return "SaveSummary (slot " + slot + ", " + date + ", version " + gameVersion + ", " + playTime + " s, values "
                + values + ")";
    }
}
