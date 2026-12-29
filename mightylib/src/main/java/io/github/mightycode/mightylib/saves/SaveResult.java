package io.github.mightycode.mightylib.saves;

/** What a slot held when it was read ({@link GameSaves#read}): its state and, for VALID and BACKUP, its save. */
public final class SaveResult {
    private final ESaveState state;
    // Null without save
    private final GameSave save;

    SaveResult(ESaveState state, GameSave save) {
        this.state = state;
        this.save = save;
    }

    public ESaveState state() {
        return state;
    }

    /** True for VALID and BACKUP. */
    public boolean hasSave() {
        return save != null;
    }

    /** @throws IllegalStateException without save ({@link #hasSave}) */
    public GameSave save() {
        if (save == null)
            throw new IllegalStateException("No save was read: the slot is " + state);
        return save;
    }

    @Override
    public String toString() {
        return save == null ? state.toString() : state + " " + save;
    }
}
