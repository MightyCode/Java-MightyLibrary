package io.github.mightycode.mightylib.main;

import java.nio.file.Path;
import java.util.concurrent.Executor;

// Gives tests access to the package-private parts of PlayerData
public final class PlayerDataTestAccess {
    private PlayerDataTestAccess() {}

    // The operations run by this executor (a ManualExecutor: when the test says)
    public static PlayerData withExecutor(Path folder, Executor executor) {
        return new PlayerData(folder, executor);
    }
}
