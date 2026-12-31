package io.github.mightycode.mightylib.graphics.internal;

/** A framebuffer of a context whose draws can glow, in a second image beside its colors (GlowImage). Main thread. */
public interface IGlowSurface {
    /** True while the draws go to its framebuffer. */
    boolean isBound();

    /**
     * Before a draw into its framebuffer, its program in use: opens the glow image at the first draw that glows, and
     * chooses the images the draw writes. writes: its program writes a glow, and its blend mode keeps it right.
     * @return the glow to send to the program: 0 while the image is not open
     */
    float beforeDraw(boolean writes, float glow);

    /** The color of its framebuffer was cleared (within the scissor): nothing glows there anymore. */
    void cleared();

    /** Its framebuffer, bound, takes another size: its image is taken off, made again at the next draw that glows. */
    void resizing();
}
