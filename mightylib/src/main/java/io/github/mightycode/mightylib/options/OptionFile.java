package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

// The values of the options of a namespace and a scope that differ from their default, by the path of the identifier:
// options/player/game.json. A key of no option (of an older version of the game) stays in it. Main thread
final class OptionFile {
    private static final int INDENT = 4;

    private final PlayerData playerData;
    private final String path;
    private JSONObject values = new JSONObject();
    // The system refuses to read the file: what it holds is unknown, so it is not written during this run
    private boolean refused;

    OptionFile(PlayerData playerData, EOptionScope scope, String namespace) {
        this.playerData = playerData;
        path = scope.folder + namespace + ".json";
        read();
    }

    private OptionFile() {
        playerData = null;
        path = "";
        refused = true;
    }

    // Neither read nor written: the values of one run
    static OptionFile Forgotten() { return new OptionFile(); }

    private void read() {
        Optional<byte[]> content;
        try {
            content = playerData.read(path);
        } catch (IOException e) {
            refused = true;
            Logger.Warn(Logger.CATEGORY_CONFIG, "The options " + path + " can't be read (" + e + "): defaults used, the "
                    + "changes of this run are not kept");
            return;
        }
        if (content.isEmpty())
            return;

        try {
            values = new JSONObject(new String(content.get(), StandardCharsets.UTF_8));
        } catch (JSONException e) {
            String copy = path + ".invalid";
            Logger.Warn(Logger.CATEGORY_CONFIG, "The options " + path + " are not valid JSON (" + e.getMessage()
                    + "): defaults used, the file is copied to " + copy + " and written again at the next change");
            // A failure is reported by the data of the player
            CompletableFuture<Void> ignored = playerData.write(copy, content.get());
        }
    }

    String path() { return path; }

    // Null without value
    Object get(String key) {
        Object value = values.opt(key);
        return value == JSONObject.NULL ? null : value;
    }

    // A null value removes the key; the file is written if it changes something
    void set(String key, Object value) {
        if (value == null && !values.has(key))
            return;
        values.put(key, value);
        if (refused)
            return;
        // Only the latest version is written (PlayerData), which reports a failure
        CompletableFuture<Void> ignored = playerData.write(path, values.toString(INDENT));
    }
}
