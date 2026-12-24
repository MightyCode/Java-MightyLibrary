package io.github.mightycode.mightylib.scheduling;

/**
 * What a phase does at each update ({@link Phase#onUpdate}).
 */
@FunctionalInterface
public interface IPhaseUpdate {
    /**
     * Called while the phase goes on.
     *
     * @param seconds the time passed since the last update
     */
    void update(float seconds);
}
