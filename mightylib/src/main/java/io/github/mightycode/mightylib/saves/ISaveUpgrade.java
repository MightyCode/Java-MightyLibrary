package io.github.mightycode.mightylib.saves;

/**
 * Converts the section of a plugin from a version to the next one, in a save read from an older game
 * (EngineRegistry.saves). It stays in the game as it was published: it uses the data it is given, not the classes of
 * the game, which will change again.
 */
@FunctionalInterface
public interface ISaveUpgrade {
    /**
     * Called on the thread that reads the save, which may be a worker, before any object is read. An exception refuses
     * the save (ESaveState.FAILED), whose file stays as it is.
     */
    void upgrade(SaveUpgrade save);
}
