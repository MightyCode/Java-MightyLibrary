package io.github.mightycode.mightylib.replay;

import io.github.mightycode.mightylib.main.internal.SeenFiles;
import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;

// What a replay needs before its first tick, and what tells it apart from the others
final class ReplayHeader {
    String project = "";
    // Empty when unknown
    String gameVersion = "";
    String engineVersion = "";
    Instant date = Instant.EPOCH;
    // Its identifier, null for a scene that is not registered
    String sceneId;
    String sceneClass = "";
    String[] args = {};
    // Seconds of a tick and longest delta of the game (GameTime)
    float tick;
    float maxGameDelta;
    // Before init, before launch and before the first tick; the last two null when the recording ended earlier
    Moment beforeInit;
    Moment beforeLaunch;
    Moment beforeTicks;
    // The save played (its JSON text) and its slot, both null without any
    String saveSlot;
    String save;
    // Identifier of the option to its JSON value, and of the scheme to its player
    JSONObject options = new JSONObject();
    JSONObject schemes = new JSONObject();
    // What the player had unlocked and counted, and the suspension; null in a replay made before the achievements
    JSONObject achievements;
    // What it read of the folder of the player
    SeenFiles files = new SeenFiles();
    boolean consoleOpen;
    int ticks;
    long nanos;
    // The exception that ended it, null without any
    String failure;

    JSONObject toJson() {
        JSONObject json = new JSONObject().put("project", project).put("gameVersion", gameVersion)
                .put("engineVersion", engineVersion).put("date", date.toString()).put("sceneClass", sceneClass)
                .put("args", new JSONArray(args)).put("tick", Float.floatToIntBits(tick))
                .put("maxGameDelta", Float.floatToIntBits(maxGameDelta)).put("beforeInit", beforeInit.toJson())
                .put("options", options).put("schemes", schemes).put("consoleOpen", consoleOpen)
                .put("ticks", ticks).put("nanos", nanos).put("files", files.toJson());
        // Absent when null
        json.putOpt("scene", sceneId);
        json.putOpt("saveSlot", saveSlot);
        json.putOpt("save", save);
        json.putOpt("failure", failure);
        json.putOpt("achievements", achievements);
        if (beforeLaunch != null)
            json.put("beforeLaunch", beforeLaunch.toJson());
        if (beforeTicks != null)
            json.put("beforeTicks", beforeTicks.toJson());
        return json;
    }

    // throws RuntimeException (JSONException, IllegalArgumentException, DateTimeParseException) for what is not a header
    static ReplayHeader FromJson(JSONObject json) {
        ReplayHeader header = new ReplayHeader();
        header.project = json.getString("project");
        header.gameVersion = json.getString("gameVersion");
        header.engineVersion = json.getString("engineVersion");
        header.date = Instant.parse(json.getString("date"));
        header.sceneId = json.optString("scene", null);
        header.sceneClass = json.getString("sceneClass");
        JSONArray args = json.getJSONArray("args");
        header.args = new String[args.length()];
        for (int i = 0; i < header.args.length; ++i)
            header.args[i] = args.getString(i);
        header.tick = Float.intBitsToFloat(json.getInt("tick"));
        header.maxGameDelta = Float.intBitsToFloat(json.getInt("maxGameDelta"));
        header.beforeInit = Moment.FromJson(json.getJSONObject("beforeInit"));
        header.beforeLaunch = json.has("beforeLaunch") ? Moment.FromJson(json.getJSONObject("beforeLaunch")) : null;
        header.beforeTicks = json.has("beforeTicks") ? Moment.FromJson(json.getJSONObject("beforeTicks")) : null;
        header.saveSlot = json.optString("saveSlot", null);
        header.save = json.optString("save", null);
        header.options = json.getJSONObject("options");
        header.schemes = json.getJSONObject("schemes");
        header.achievements = json.optJSONObject("achievements");
        header.files = SeenFiles.FromJson(json.getJSONObject("files"));
        header.consoleOpen = json.getBoolean("consoleOpen");
        header.ticks = json.getInt("ticks");
        header.nanos = json.getLong("nanos");
        header.failure = json.optString("failure", null);
        if (header.ticks < 0 || (header.ticks > 0 && header.beforeTicks == null))
            throw new IllegalArgumentException("ticks without the state before them");
        return header;
    }
}
