package io.github.mightycode.mightylib.console;

import io.github.mightycode.mightylib.inputs.text.CommandLineEditor;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

// The history of the console (lines typed in the in-game console only) in console-history.txt of the player folder,
// UTF-8, one line per command, the oldest first: read once when the console is created, written at each line that
// enters the history (nothing lost on a crash; PlayerData keeps only the last version, the stop of the engine waits
// for it). Several engines on one player folder: the last one that writes wins
final class ConsoleHistory {
    static final String PATH = "console-history.txt";

    private final PlayerData playerData;
    // The text written last: a history unchanged is not written again
    private String written;

    private ConsoleHistory(PlayerData playerData) {
        this.playerData = playerData;
    }

    // The store of the console, null for a size 0 or without player data: nothing read nor written
    static ConsoleHistory Of(int size, PlayerData playerData) {
        return size > 0 && playerData != null ? new ConsoleHistory(playerData) : null;
    }

    // Takes back the lines of the file in the editor (the last ones that fit its size); a file unreadable is reported
    // (WARNING), the history kept empty and the file written again at the next line
    void load(CommandLineEditor editor) {
        Optional<String> text;
        try {
            text = playerData.readString(PATH);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_PLAYER_DATA, PATH + " can't be read, the history of the console starts empty: "
                    + e);
            return;
        }
        if (text.isEmpty())
            return;

        editor.setHistory(Arrays.asList(text.get().split("\r?\n")));
        written = Text(editor.getHistory());
    }

    // Writes the history of the editor when it changed since the last write
    void save(CommandLineEditor editor) {
        String text = Text(editor.getHistory());
        if (text.equals(written))
            return;
        written = text;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = playerData.write(PATH, text);
    }

    private static String Text(List<String> lines) {
        StringBuilder builder = new StringBuilder();
        for (String line : lines)
            builder.append(line).append('\n');
        return builder.toString();
    }
}
