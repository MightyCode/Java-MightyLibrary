package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.JsonFile;
import io.github.mightycode.mightylib.main.PlayerData;
import org.json.JSONObject;

import java.util.Set;
import java.util.TreeSet;

/**
 * The example of the page about the saves, for what does not belong to one of them: the levels the player has won, in a
 * file of their own. The first version of the game kept the last one only.
 */
public final class LevelProgress {
    // @start region=progress
    private static final int FORMAT = 2;

    private final JsonFile file;
    private final Set<String> won = new TreeSet<>();

    /** Reads the progress of the player: {@code new LevelProgress(engine().playerData())}. */
    public LevelProgress(PlayerData data) {
        file = data.jsonFile("progress.json", FORMAT);
        file.read().ifPresent(this::fill);
    }

    private void fill(JSONObject json) {
        if (json.getInt(JsonFile.FORMAT) == 1) {
            // The first version of the game kept the last level won
            won.add(json.getString("last"));
            return;
        }
        for (Object level : json.getJSONArray("won"))
            won.add((String) level);
    }

    /** Counts a level won, and writes the file if it is the first time. */
    public void win(String level) {
        if (won.add(level))
            file.write(new JSONObject().put("won", won));
    }
    // @end

    public boolean isWon(String level) {
        return won.contains(level);
    }

    /** False when the file is one this game must not write over: the player may be told that this run is not kept. */
    public boolean isKept() {
        return !file.isLocked();
    }
}
