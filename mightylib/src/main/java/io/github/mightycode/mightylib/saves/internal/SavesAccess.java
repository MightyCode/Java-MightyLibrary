package io.github.mightycode.mightylib.saves.internal;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.function.Consumer;

/** The access of the engine to the package-private members of the saves (AccessSlot). */
public final class SavesAccess {
    private SavesAccess() {}

    public interface ISavesAccess {
        // The slots in this folder of the player; beforeWrite: what puts its last values in the save played, called
        // before each write, nothing is written when it throws
        GameSaves create(PlayerData data, Consumer<GameSave> beforeWrite);

        // The engine stops without failure, nothing is unloaded yet: the save played written if the game asked for it
        void writeOnExit(GameSaves saves);

        // The JSON text of the save played as it is, without completing it; null when none is played
        String playedText(GameSaves saves);

        // A save plays in place of the one played (null text: none), nothing written: the replay of a scene. Returns
        // the one it replaced, for restore
        Object replace(GameSaves saves, String slot, String text);

        void restore(GameSaves saves, Object replaced);
    }

    private static final AccessSlot<ISavesAccess> SAVES = new AccessSlot<>(GameSaves.class);

    public static ISavesAccess saves() { return SAVES.get(); }

    public static void setSaves(ISavesAccess access) { SAVES.set(access); }
}
