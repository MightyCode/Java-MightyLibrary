package io.github.mightycode.mightylib.replay;

/**
 * What a scene adds to the state compared at each tick of a replay ({@link Replays#addCheck}): the values of its own
 * rules that the engine does not know (a score, the phase of a boss, the cells of a puzzle).
 */
@FunctionalInterface
public interface IReplayCheck {
    /** Adds the values to the hash, in the same order at each tick; reads the scene, changes nothing. */
    void check(StateHash hash);
}
