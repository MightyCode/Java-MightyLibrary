package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.ProjectVersion;

import java.util.List;

// Gives tests the slots of a folder, without engine
public final class GameSavesTestAccess {
    private GameSavesTestAccess() {}

    public static GameSaves of(PlayerData data) {
        return of(data, List.of());
    }

    public static GameSaves of(PlayerData data, List<SaveDeclaration> declarations) {
        return new GameSaves(data, declarations, ProjectVersion.unknown(), Runnable::run, save -> {});
    }
}
