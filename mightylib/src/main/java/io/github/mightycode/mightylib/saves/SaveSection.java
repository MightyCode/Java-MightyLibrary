package io.github.mightycode.mightylib.saves;

/**
 * The part of a save that belongs to one namespace, the game or one of its mods ({@link GameSave#section}): its values
 * and the version of their layout.
 */
public final class SaveSection {
    static final int FIRST_VERSION = 1;

    private final int version;
    private final SavedValues values = new SavedValues();

    SaveSection(int version) {
        this.version = version;
    }

    /** The version of the layout of its values, written in the file: 1 for a new section. */
    public int version() {
        return version;
    }

    public SavedValues values() {
        return values;
    }

    @Override
    public String toString() {
        return "version " + version + " " + values;
    }
}
