package io.github.mightycode.mightylib.saves;

/**
 * What a slot held when it was read ({@link GameSaves#read}): its state, for VALID and BACKUP its save, for the others
 * what is wrong.
 */
public final class SaveResult {
    private final ESaveState state;
    // Null without save
    private final GameSave save;
    // Both may be null
    private final String namespace;
    private final String problem;
    // The content of the file, when the save was converted from it; null otherwise. Never changed
    private final byte[] original;

    private SaveResult(ESaveState state, GameSave save, String namespace, String problem, byte[] original) {
        this.state = state;
        this.save = save;
        this.namespace = namespace;
        this.problem = problem;
        this.original = original;
    }

    static SaveResult Without(ESaveState state, String namespace, String problem) {
        return new SaveResult(state, null, namespace, problem, null);
    }

    // Original: null for a save that was not converted
    static SaveResult With(ESaveState state, GameSave save, byte[] original) {
        return new SaveResult(state, save, null, state == ESaveState.BACKUP
                ? "The file is damaged or missing: the save is the one of its copy, the version before the last write"
                : null, original);
    }

    // What the file held before the conversion of the save, to keep at its first write; null without conversion
    byte[] original() {
        return original;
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
            throw new IllegalStateException("No save was read: the slot is " + state
                    + (problem == null ? "" : " (" + problem + ")"));
        return save;
    }

    /**
     * The namespace of the section that refuses the save, for TOO_RECENT and FAILED: the one of the game, or of the mod
     * to update or to take out. {@code null} when it is the file itself, or without problem.
     */
    public String namespace() {
        return namespace;
    }

    /**
     * What is wrong, in English, for a log or a report: the text for the player is chosen by the state. {@code null}
     * without problem (VALID, ABSENT).
     */
    public String problem() {
        return problem;
    }

    @Override
    public String toString() {
        return state + (save == null ? "" : " " + save) + (problem == null ? "" : " (" + problem + ")");
    }
}
