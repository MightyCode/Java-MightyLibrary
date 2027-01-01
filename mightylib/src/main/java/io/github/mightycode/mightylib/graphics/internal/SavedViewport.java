package io.github.mightycode.mightylib.graphics.internal;

/*
 * The viewport of the current context with its pixels per virtual pixel (GLContext.setViewport), saved before drawing
 * into another target and given back together: number by number, the scale would be forgotten. Kept by its owner and
 * reused (no allocation); a save forgets the one before. Main thread.
 */
public final class SavedViewport {
    private int x;
    private int y;
    private int width;
    private int height;
    private int scale = 1;

    public void save() {
        GLContext context = GLContext.current();
        x = context.viewportX();
        y = context.viewportY();
        width = context.viewportWidth();
        height = context.viewportHeight();
        scale = context.viewportScale();
    }

    public void giveBack() {
        GLContext.setViewport(x, y, width, height, scale);
    }
}
