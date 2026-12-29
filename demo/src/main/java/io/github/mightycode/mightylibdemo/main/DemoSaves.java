package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/** The save of a sample game that has a single slot and no menu for it: played as its scene starts. */
public final class DemoSaves {
    private DemoSaves() {}

    /**
     * Plays the save of a slot, a new one if it is empty. A slot that can't be read (damaged, of a later version) is
     * kept: the game starts a new save that is not the one played, so {@link #write} writes nothing.
     */
    public static GameSave play(GameSaves saves, String slot) {
        saves.close();
        String problem;
        try {
            SaveResult result = saves.load(slot);
            if (result.hasSave())
                return result.save();
            if (result.state() == ESaveState.ABSENT)
                return saves.create(slot);
            problem = result.state().toString();
        } catch (IOException e) {
            problem = e.toString();
        }
        Logger.Warn(DemoPlugin.CATEGORY, "The slot " + slot + " can't be played (" + problem
                + "): this game will not be written. 'saves delete " + slot + "' empties it");
        return new GameSave();
    }

    /** Writes the save played, if there is one. */
    public static void write(GameSaves saves) {
        if (!saves.hasCurrent())
            return;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = saves.write();
    }
}
