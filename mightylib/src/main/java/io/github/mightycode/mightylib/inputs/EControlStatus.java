package io.github.mightycode.mightylib.inputs;

/** What became of a choice of the player ({@link ControlChange}): only {@link #DONE} changed something. */
public enum EControlStatus {
    /** Applied, or possible for a check. */
    DONE,
    /** The action has this input already, or its defaults. */
    UNCHANGED,
    /** The game, or the engine, keeps this input from being chosen. */
    FORBIDDEN,
    /** The input is one of an action or an axis that the player cannot change. */
    FIXED,
    /** The action that has the input refuses to give it ({@link EConflictRule#REFUSE}). */
    REFUSED,
    /** An action would have no input left in a group where the game gives it one. */
    ONLY_INPUT,
    /** The other action cannot take the input it would get in exchange: forbidden to it, or taken by a third one. */
    NO_SWAP
}
