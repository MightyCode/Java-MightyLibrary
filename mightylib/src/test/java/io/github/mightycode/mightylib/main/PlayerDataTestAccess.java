package io.github.mightycode.mightylib.main;

import java.io.IOException;
import java.nio.file.CopyOption;
import java.nio.file.Path;
import java.util.concurrent.Executor;
import java.util.function.BooleanSupplier;

// Gives tests access to the package-private parts of PlayerData
public final class PlayerDataTestAccess {
    private PlayerDataTestAccess() {}

    // The operations run by this executor (a ManualExecutor: when the test says)
    public static PlayerData withExecutor(Path folder, Executor executor) {
        return new PlayerData(folder, executor);
    }

    // The same, on a disk that fails to put a file in its place while refused is true
    public static PlayerData withDisk(Path folder, Executor executor, BooleanSupplier refused) {
        return new PlayerData(folder, executor, new PlayerFiles(new PlayerFiles.Disk() {
            @Override
            void move(Path source, Path target, CopyOption... options) throws IOException {
                if (refused.getAsBoolean())
                    throw new IOException("Refused on purpose (test)");
                super.move(source, target, options);
            }
        }));
    }
}
