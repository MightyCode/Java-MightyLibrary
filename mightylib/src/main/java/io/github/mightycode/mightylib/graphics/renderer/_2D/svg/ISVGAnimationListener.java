package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.resources.svg.SVGAnimation;

/**
 * Told the events of the animations of an SVG file as a renderer plays them ({@link SVGAnimationPlayer}): on the
 * main thread, while the renderer is drawn, in the order of their times (a draw that passes several of them tells
 * them all). Each method does nothing by default; an exception thrown is logged and the play goes on.
 */
public interface ISVGAnimationListener {
    /** An interval of the animation begins ({@link SVGAnimation#id()} names it, null when it has no id). */
    default void onBegin(SVGAnimation animation) {
    }

    /** The animation begins its repetition {@code iteration} (1 for the second one). */
    default void onRepeat(SVGAnimation animation, int iteration) {
    }

    /** An interval of the animation ends. */
    default void onEnd(SVGAnimation animation) {
    }
}
