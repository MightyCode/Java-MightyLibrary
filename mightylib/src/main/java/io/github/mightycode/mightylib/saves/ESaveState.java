package io.github.mightycode.mightylib.saves;

/** What {@link GameSaves#read} found in a slot. */
public enum ESaveState {
    /** The save itself. */
    VALID,
    /** The file is damaged or missing: the save is the one of its copy, the version before the last write. */
    BACKUP,
    /** An empty slot. */
    ABSENT,
    /** Something was there, but neither the file nor its copy is a save. */
    DAMAGED,
    /**
     * A save written by a later version of the game or of one of its mods ({@link SaveResult#namespace}), which this one
     * can't read. Without the mod, the game reads it and keeps the section of the mod.
     */
    TOO_RECENT,
    /**
     * A whole save that the code of the game or of one of its mods ({@link SaveResult#namespace}) failed to read. The
     * file stays as it is: a corrected version may read it.
     */
    FAILED
}
