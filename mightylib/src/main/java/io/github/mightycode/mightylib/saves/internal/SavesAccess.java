package io.github.mightycode.mightylib.saves.internal;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.ProjectVersion;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveDeclaration;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/** The access of the engine to the package-private members of the saves (AccessSlot). */
public final class SavesAccess {
    private SavesAccess() {}

    public interface ISavesAccess {
        // The slots in this folder of the player; declarations: of every plugin, in their order; version: of the game,
        // for the summaries; workers: read the lists of the slots; beforeWrite: what puts its last values in the save
        // played, called before each write, nothing is written when it throws
        GameSaves create(PlayerData data, List<SaveDeclaration> declarations, ProjectVersion version,
                         Executor workers, Consumer<GameSave> beforeWrite);

        // A tick of the engine, the clock of the game not paused, that lasted these real seconds: the time played
        void tick(GameSaves saves, double realSeconds);

        // The engine stops without failure, nothing is unloaded yet: the save played written if the game asked for it
        void writeOnExit(GameSaves saves);

        // The game failed, for good: the save played, maybe half changed, is written no more, whoever asks for it
        void fail(GameSaves saves);

        // The JSON text of the save played as it is, without completing it; null when none is played
        String playedText(GameSaves saves);

        // A save plays in place of the one played (null text: none), nothing written: the replay of a scene. Returns
        // the one it replaced, for restore
        Object replace(GameSaves saves, String slot, String text);

        void restore(GameSaves saves, Object replaced);

        // The test kit: the content of the file of a save, read as a slot that holds it would be
        SaveResult read(GameSaves saves, String content);
    }

    private static final AccessSlot<ISavesAccess> SAVES = new AccessSlot<>(GameSaves.class);

    public static ISavesAccess saves() { return SAVES.get(); }

    public static void setSaves(ISavesAccess access) { SAVES.set(access); }
}
