package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

/*
 * The size of the image of an SVG drawn into a texture, on each axis: steps of ceil(2^(k/2)) pixels (1, 2, 2, 3, 4, 6,
 * 8, 12, 16, 23, 32...), the smallest step at least the size wanted (the size drawn on screen), so the image is never
 * enlarged and shrunk at most by sqrt(2) at the right step. The step changes rarely (a new image costs a rendering):
 * it goes up as soon as the size wanted is over it, and down only once the size wanted is at or below the step two
 * below (then to the smallest step that covers it): shrunk at most by 2 while kept. A size fixed by the game replaces
 * the steps. The steps are bounded by MAX_STEPPED_SIZE (isBounded: the renderer then draws in vector, or stretches the
 * image of a nine-slice), both by the largest texture (beyond: the image is stretched). Without GL; main thread.
 */
public final class SVGTextureSteps {
    // ceil(2^(k/2)) stays an int up to k = 61
    public static final int MAX_STEP = 61;
    // The largest side of an image whose size follows the screen: 64 MiB for a square one, the default budget
    public static final int MAX_STEPPED_SIZE = 4096;
    private static final double SQRT_2 = Math.sqrt(2.0);

    private final int maxSize, maxSteppedSize;
    private int stepX = -1, stepY = -1;
    private float wantedX, wantedY;
    private int fixedWidth, fixedHeight;

    // maxSize: the largest size of an image on an axis (GL_MAX_TEXTURE_SIZE), at least 1
    public SVGTextureSteps(int maxSize) {
        if (maxSize < 1)
            throw new IllegalArgumentException("The largest size of an SVG texture must be at least 1: " + maxSize);
        this.maxSize = maxSize;
        maxSteppedSize = Math.min(maxSize, MAX_STEPPED_SIZE);
    }

    // The pixels of a step: ceil(2^(step/2)), exact (an odd step is never an int before ceil)
    public static int Size(int step) {
        if (step < 0 || step > MAX_STEP)
            throw new IllegalArgumentException("No SVG texture step " + step);
        long even = 1L << (step / 2);
        return (step & 1) == 0 ? (int) even : (int) Math.ceil(even * SQRT_2);
    }

    // The smallest step whose size covers the size wanted (step 0 for a size of 1 or less, NaN included)
    public static int StepFor(float wanted) {
        if (!(wanted > 1f))
            return 0;
        int step = 0;
        while (step < MAX_STEP && Size(step) < wanted)
            ++step;
        return step;
    }

    /*
     * The step kept for the size wanted from the current one (-1: none yet): kept while the size wanted is in
     * ]Size(current - 2), Size(current)], else the smallest step that covers it
     */
    public static int Next(int current, float wanted) {
        if (current < 0)
            return StepFor(wanted);
        boolean over = !(wanted <= Size(current));
        boolean under = current >= 2 && wanted <= Size(current - 2);
        return over || under ? StepFor(wanted) : current;
    }

    /*
     * Updates the steps from the size wanted on each axis (pixels of the screen); true when the size of the image
     * changes. A fixed size ignores it.
     */
    public boolean update(float wantedWidth, float wantedHeight) {
        int oldWidth = width(), oldHeight = height();
        wantedX = wantedWidth;
        wantedY = wantedHeight;
        stepX = Next(stepX, wantedWidth);
        stepY = Next(stepY, wantedHeight);
        return width() != oldWidth || height() != oldHeight;
    }

    // A size fixed by the game, in pixels of the image (both at least 1), until clearFixedSize
    public void setFixedSize(int width, int height) {
        if (width < 1 || height < 1)
            throw new IllegalArgumentException("The size of an SVG texture must be at least 1 x 1: " + width + " x "
                    + height);
        fixedWidth = width;
        fixedHeight = height;
    }

    public void clearFixedSize() {
        fixedWidth = fixedHeight = 0;
    }

    public boolean isFixed() {
        return fixedWidth > 0;
    }

    // The width of the image in pixels: the fixed one, else the one of the step, bounded by the largest texture; 0
    // before any update without a fixed size
    public int width() {
        return isFixed() ? Math.min(fixedWidth, maxSize) : stepX < 0 ? 0 : Math.min(Size(stepX), maxSteppedSize);
    }

    public int height() {
        return isFixed() ? Math.min(fixedHeight, maxSize) : stepY < 0 ? 0 : Math.min(Size(stepY), maxSteppedSize);
    }

    // Whether the size wanted is over the largest image of the steps (whatever the step kept); never with a fixed size
    public boolean isBounded() {
        return !isFixed() && (wantedX > maxSteppedSize || wantedY > maxSteppedSize);
    }
}
