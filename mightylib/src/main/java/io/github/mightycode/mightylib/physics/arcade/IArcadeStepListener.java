package io.github.mightycode.mightylib.physics.arcade;

/**
 * Called by an {@link ArcadeWorld2D} before each of its steps ({@link ArcadeWorld2D#addStepListener}), on the thread
 * of the step: the place of a scripted move of the code for that step ({@link ArcadeBody#moveTo} of a platform on a
 * path), at the time of the physics: as many calls as steps, none while its clock is paused.
 */
@FunctionalInterface
public interface IArcadeStepListener {
    /**
     * The world is about to run a step: the bodies are still at their place of the end of the previous one. The
     * method may give the moves of the kinematic solids for this step; it may not step the world nor move an actor.
     *
     * @param world   the world stepped
     * @param seconds duration of the step
     */
    void beforeStep(ArcadeWorld2D world, float seconds);
}
