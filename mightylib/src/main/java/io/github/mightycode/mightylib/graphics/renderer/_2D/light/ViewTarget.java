package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;

/*
 * The viewport and the scissor of the target a lighting leaves to draw an image, given back after. The scissor is taken
 * off once the first image is bound: the draws asked before were sent with it. Main thread.
 */
final class ViewTarget {
    private int x;
    private int y;
    private int width;
    private int height;
    private boolean scissor;

    void save() {
        GLContext context = GLContext.current();
        x = context.viewportX();
        y = context.viewportY();
        width = context.viewportWidth();
        height = context.viewportHeight();
        scissor = context.state().isEnabled(GLStateCache.SCISSOR_TEST);
    }

    // The image bound is drawn whole
    void drawInto(int imageWidth, int imageHeight) {
        if (scissor)
            GLContext.currentState().capability(GLStateCache.SCISSOR_TEST, false);
        GLContext.setViewport(0, 0, imageWidth, imageHeight);
    }

    // The target of the view bound again
    void giveBack() {
        if (scissor)
            GLContext.currentState().capability(GLStateCache.SCISSOR_TEST, true);
        GLContext.setViewport(x, y, width, height);
    }
}
