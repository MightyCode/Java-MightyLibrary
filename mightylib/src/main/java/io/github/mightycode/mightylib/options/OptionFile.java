package io.github.mightycode.mightylib.options;

import io.github.mightycode.mightylib.main.ESafeState;
import io.github.mightycode.mightylib.main.IContentCheck;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.SafeContent;
import io.github.mightycode.mightylib.main.SafeFile;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONObject;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

// The values of the options of a namespace and a scope that differ from their default, by the path of the identifier:
// options/player/game.json. A key of no option (of an older version of the game) stays in it. Damaged, the values before
// the last change are read again (SafeFile). Main thread
final class OptionFile {
    private static final int INDENT = 4;

    // Null: neither read nor written
    private final SafeFile file;
    private JSONObject values = new JSONObject();
    // The system refuses to read the file: what it holds is unknown, so it is not written during this run
    private boolean refused;
    // The end of the last write asked; failed when the file is refused
    private CompletableFuture<Void> written = CompletableFuture.completedFuture(null);

    OptionFile(PlayerData playerData, EOptionScope scope, String namespace) {
        file = playerData.safeFile(scope.folder + namespace + ".json", IContentCheck.JSON);
        read();
    }

    private OptionFile() {
        file = null;
        refused = true;
    }

    // Neither read nor written: the values of one run
    static OptionFile Forgotten() { return new OptionFile(); }

    private void read() {
        SafeContent content;
        try {
            content = file.read();
        } catch (IOException e) {
            refused = true;
            Logger.Warn(Logger.CATEGORY_CONFIG, "The options " + path() + " can't be read (" + e + "): defaults used, the "
                    + "changes of this run are not kept");
            return;
        }

        if (content.state() == ESafeState.BACKUP) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "The options " + path() + " are damaged or missing: the ones before their "
                    + "last change are used");
        } else if (content.state() == ESafeState.DAMAGED) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "The options " + path() + " are damaged and have no valid copy: defaults "
                    + "used");
        }
        // Checked: it is a JSON object
        content.text().ifPresent(text -> values = new JSONObject(text));
    }

    String path() { return file == null ? "" : file.path(); }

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
        written = file.write(values.toString(INDENT));
    }

    // Completes once the values are on the disk, on a worker; fails if they are not
    CompletableFuture<Void> written() {
        return refused ? CompletableFuture.failedFuture(new IOException("Never written: " + path())) : written;
    }
}
