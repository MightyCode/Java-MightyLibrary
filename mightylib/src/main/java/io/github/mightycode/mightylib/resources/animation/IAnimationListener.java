package io.github.mightycode.mightylib.resources.animation;

/**
 * Told of what an {@link Animation} plays, during its update (the thread that updates it): the events of each frame
 * entered, in order, the frames crossed by a long step included, and the end of a clip that does not loop. An
 * exception thrown is an ERROR of the log: the play goes on.
 */
public interface IAnimationListener {
    /**
     * An event of a frame just entered: the first frame at the start and at each turn, every frame crossed.
     * @param event the interned name of the event
     * @param frame the index of the frame in its clip
     */
    void onAnimationEvent(Animation animation, String event, int frame);

    /** The last turn of a clip that does not loop is over (once per play). Nothing by default. */
    default void onAnimationEnd(Animation animation) {}
}
