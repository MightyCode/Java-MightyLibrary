package io.github.mightycode.mightylib.main.internal;

// Gives tests access to the package-private parts of BuildVersions
public final class BuildVersionsTestAccess {
    private BuildVersionsTestAccess() {}

    // The file of the version of a game, as this loader finds it
    public static BuildVersions.Found readGame(ClassLoader loader) {
        return BuildVersions.Read(loader, BuildVersions.GAME_FILE);
    }
}
