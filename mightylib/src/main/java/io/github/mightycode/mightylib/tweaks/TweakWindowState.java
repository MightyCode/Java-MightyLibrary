package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.EEngineMode;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.Logger;
import org.json.JSONException;

import java.io.IOException;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

// The state of the debug window of the tweaks (node chosen, folds, search, separator) in tweaks-window.json of the
// player folder: read when the window opens, written at each change of that state (rare). Debug mode only: never read
// nor written in release
final class TweakWindowState {
    static final String PATH = "tweaks-window.json";

    private final PlayerData playerData;
    // The text written last: a state unchanged is not written again
    private String written;

    private TweakWindowState(PlayerData playerData) {
        this.playerData = playerData;
    }

    // The store of the engine, null in release or without player data: nothing read nor written
    static TweakWindowState Of(EEngineMode mode, PlayerData playerData) {
        return mode == EEngineMode.DEBUG && playerData != null ? new TweakWindowState(playerData) : null;
    }

    // Takes back the state of the file in the model; a file unreadable is reported (WARNING), the model kept new
    void load(TweakInspectorModel model) {
        Optional<String> text;
        try {
            text = playerData.readString(PATH);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + " can't be read, the window of the tweaks starts new: " + e);
            return;
        }
        if (text.isEmpty())
            return;
        try {
            model.read(text.get());
            written = model.toJson().toString(2);
        } catch (JSONException e) {
            Logger.Warn(Logger.CATEGORY_TWEAKS, PATH + " is not a state of the window of the tweaks, it starts new: "
                    + e.getMessage());
        }
    }

    // Writes the state of the model when it changed since the last write
    void save(TweakInspectorModel model) {
        String text = model.toJson().toString(2);
        if (text.equals(written))
            return;
        written = text;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = playerData.write(PATH, text);
    }
}
