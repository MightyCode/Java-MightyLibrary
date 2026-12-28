package io.github.mightycode.mightylib.inputs;

/**
 * What happens to an action whose input the player chooses for another one used at the same time ({@link ActionSet}).
 * The rule is that of the action that has the input already, not of the one it is chosen for. An action the player
 * cannot change keeps its inputs: it only follows {@link #SHARE}, given to it by name.
 */
public enum EConflictRule {
    /**
     * It gets the input the other action leaves, in the same place. When the other one leaves nothing, it loses its input
     * if it has another one in that group; else the choice is refused.
     */
    SWAP,
    /** It keeps its input: both actions answer to it. */
    SHARE,
    /** The choice is refused. */
    REFUSE
}
