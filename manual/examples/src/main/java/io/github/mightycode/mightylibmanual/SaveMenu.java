package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SaveSummary;
import io.github.mightycode.mightylib.saves.SlotEntry;
import io.github.mightycode.mightylib.saves.SlotList;

import java.io.IOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The menu of the saves of a game: its slots with their date, their time played and the name of their room, "Continue",
 * a new game, a game deleted. The buttons and the texts are those of the game: this class gives them what they show and
 * what they do.
 */
public final class SaveMenu {
    static final String GAME = "mygame";
    static final String EXIT = "-exit";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
            .withZone(ZoneId.systemDefault());

    private final GameSaves saves;
    private SlotList slots;

    // @start region=exit
    // At each game played: closing the window writes it in a slot apart, the one of the player keeps what they wrote
    // themselves. One by game ("slot1-exit"): the exit of a game never writes over the one of another game
    private void writeAtTheExit() {
        saves.setWriteOnExit(true).setExitSlot(saves.currentSlot() + EXIT);
    }

    // The slot of the player: "slot1" for "slot1-exit"
    private static String playedSlot(String slot) {
        return slot.endsWith(EXIT) ? slot.substring(0, slot.length() - EXIT.length()) : slot;
    }
    // @end

    // @start region=summary
    // From Scene.onSaving: the engine has already filled the date, the version of the game and the slot
    static void summarize(GameSave save, String room) {
        save.summary().values(GAME).setString("room", room);
    }
    // @end

    // @start region=list
    // The files are read by the workers: the menu is shown at once, its lines appear as they are read
    SaveMenu(GameSaves saves) {
        this.saves = saves;
        slots = saves.readList();
    }

    // At each frame, nothing is read here
    List<String> lines() {
        List<String> lines = new ArrayList<>();
        // The one of an exit has its line: it may be all there is of a game the player never wrote
        for (SlotEntry slot : slots.entries())
            lines.add(slot.name() + ": " + describe(slot));
        return lines;
    }

    private static String describe(SlotEntry slot) {
        if (!slot.isReady())
            return "...";
        if (slot.failure() != null)
            return "can't be read";
        // A save of a later version of the game has a summary too: its line says why it can't be played
        String state = "";
        switch (slot.state()) {
            case DAMAGED:
                return "damaged";
            case TOO_RECENT:
                state = " (update the game to play it)";
                break;
            default:
                break;
        }
        // Mods taken out that left something in this save: it can be played, and keeps what they left
        if (!slot.missingPlugins().isEmpty())
            state += " (without " + String.join(", ", slot.missingPlugins()) + ")";
        return slot.hasSummary() ? describe(slot.summary()) + state : "unknown" + state;
    }

    private static String describe(SaveSummary summary) {
        long minutes = (long) summary.playTime() / 60;
        return summary.values(GAME).getString("room", "?") + ", "
                + (summary.date() == null ? "?" : DATE.format(summary.date())) + ", "
                + String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }
    // @end

    // @start region=continue
    // The button "Continue" is there once the list is done, if there is a save to go on with
    boolean canContinue() {
        return slots.isDone() && slots.latest().isPresent();
    }

    boolean continueLatest() throws IOException {
        return play(slots.latest().orElseThrow().name());
    }

    // The button of a line too. The save written at the exit goes on in the slot of the player, any other in the slot
    // that holds it. False when it can't be played: the menu stays
    boolean play(String slot) throws IOException {
        try {
            SaveResult result = saves.load(slot, playedSlot(slot));
            if (result.hasSave())
                writeAtTheExit();
            return result.hasSave();
        } catch (IllegalStateException e) {
            // Another game took the slot since: it is not written over
            return false;
        }
    }
    // @end

    boolean isReading() {
        return !slots.isDone();
    }

    // @start region=new
    // The first slot that is free, for its exit too; empty when the player must delete a game first
    Optional<GameSave> newGame(int count) {
        for (int i = 1; i <= count; ++i) {
            String slot = "slot" + i;
            if (!saves.exists(slot) && !saves.exists(slot + EXIT)) {
                GameSave save = saves.create(slot);
                writeAtTheExit();
                return Optional.of(save);
            }
        }
        return Optional.empty();
    }
    // @end

    // @start region=delete
    // Once the player agreed. The save of its exit goes with a game, or "Continue" would bring it back
    void delete(String slot) {
        saves.delete(playedSlot(slot));
        saves.delete(playedSlot(slot) + EXIT);
        // The deletions asked are seen, even if the disk has not done them yet
        slots = saves.readList();
    }
    // @end
}
