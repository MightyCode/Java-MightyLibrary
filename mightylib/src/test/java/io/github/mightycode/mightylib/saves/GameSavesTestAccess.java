package io.github.mightycode.mightylib.saves;

import io.github.mightycode.mightylib.main.PlayerData;

// Gives tests the slots of a folder, without engine
public final class GameSavesTestAccess {
    private GameSavesTestAccess() {}

    public static GameSaves of(PlayerData data) {
        return new GameSaves(data, save -> {});
    }
}
