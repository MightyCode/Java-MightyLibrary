package io.github.mightycode.mightylib.graphics.renderer._2D;

/**
 * Nine-slice of a texture region over a rectangle, without GL: the four corners keep their size, the four edges
 * stretch along their length, the center stretches both ways. Gives the destination rectangles of the parts and
 * their texture coordinates (drawn by DrawBatch2D.nineSlice in one draw); reused without allocation.
 *
 * <p>The destination is a rectangle with y going down (its top at y, as the screen camera); the margins are the size
 * the corners are drawn at, in destination units. When the rectangle is smaller than two margins, both margins are
 * reduced in proportion. The source is a region of the texture (u0, v0 at the top left corner of the destination,
 * u1, v1 at the bottom right: a flipped region works) and the slice lines inside it, in texture coordinates measured
 * from each side of the region, reduced in proportion when two of them are wider than the region. A part of zero
 * size is skipped: without margins, one part, the whole region.
 */
public final class NineSlice {
    /** Most parts of a nine-slice. */
    public static final int MAX_PARTS = 9;
    // Per part: left, top, right, bottom, u at left, v at top, u at right, v at bottom
    private static final int VALUES = 8;

    private float x, y, width, height;
    private float left, top, right, bottom;
    private float u0, v0, u1 = 1, v1 = 1;
    private float sourceLeft, sourceTop, sourceRight, sourceBottom;

    private final float[] parts = new float[MAX_PARTS * VALUES];
    // The lines of the grid, kept to compute without allocation
    private final float[] xs = new float[4], ys = new float[4], us = new float[4], vs = new float[4];
    private int count;
    private boolean dirty = true;

    /** The rectangle to fill: top left corner and size, in destination units (y down). */
    public NineSlice destination(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        dirty = true;
        return this;
    }

    /** Size the corners are drawn at, in destination units (negative values are taken as 0). */
    public NineSlice margins(float left, float top, float right, float bottom) {
        this.left = Math.max(0, left);
        this.top = Math.max(0, top);
        this.right = Math.max(0, right);
        this.bottom = Math.max(0, bottom);
        dirty = true;
        return this;
    }

    /** Region of the texture in texture coordinates, (u0, v0) at the top left of the destination; (0, 0, 1, 1) at first. */
    public NineSlice source(float u0, float v0, float u1, float v1) {
        this.u0 = u0;
        this.v0 = v0;
        this.u1 = u1;
        this.v1 = v1;
        dirty = true;
        return this;
    }

    /**
     * Slice lines inside the region, in texture coordinates measured from its left, top, right and bottom sides
     * (toward its center, whichever way the region goes; negative values are taken as 0).
     */
    public NineSlice sourceMargins(float left, float top, float right, float bottom) {
        this.sourceLeft = Math.max(0, left);
        this.sourceTop = Math.max(0, top);
        this.sourceRight = Math.max(0, right);
        this.sourceBottom = Math.max(0, bottom);
        dirty = true;
        return this;
    }

    /**
     * Source and slice lines from pixels of a texture: the region at (regionX, regionY) of size regionWidth by
     * regionHeight in a texture of textureWidth by textureHeight pixels, the margins in pixels of the region.
     */
    public NineSlice sourcePixels(float textureWidth, float textureHeight, float regionX, float regionY,
                                  float regionWidth, float regionHeight,
                                  float left, float top, float right, float bottom) {
        if (textureWidth <= 0 || textureHeight <= 0)
            throw new IllegalArgumentException("A texture of " + textureWidth + " x " + textureHeight + " pixels");

        source(regionX / textureWidth, regionY / textureHeight,
                (regionX + regionWidth) / textureWidth, (regionY + regionHeight) / textureHeight);
        return sourceMargins(left / textureWidth, top / textureHeight, right / textureWidth, bottom / textureHeight);
    }

    /** Number of parts to draw: 0 for an empty rectangle, 1 without margins, up to 9. */
    public int count() {
        compute();
        return count;
    }

    /** Destination of a part (0 to count() - 1): left, top, right, bottom. */
    public float left(int part) { return value(part, 0); }

    public float top(int part) { return value(part, 1); }

    public float right(int part) { return value(part, 2); }

    public float bottom(int part) { return value(part, 3); }

    /** Texture coordinates of a part: u at its left, v at its top, u at its right, v at its bottom. */
    public float uLeft(int part) { return value(part, 4); }

    public float vTop(int part) { return value(part, 5); }

    public float uRight(int part) { return value(part, 6); }

    public float vBottom(int part) { return value(part, 7); }

    /** The region of the texture read by the parts (min then max, for DrawBatch2D.textureRegion). */
    public float regionLeft() { return Math.min(u0, u1); }

    public float regionRight() { return Math.max(u0, u1); }

    public float regionTop() { return Math.min(v0, v1); }

    public float regionBottom() { return Math.max(v0, v1); }

    /** The destination rectangle: left, top, right, bottom. */
    public float destinationLeft() { return x; }

    public float destinationTop() { return y; }

    public float destinationRight() { return x + width; }

    public float destinationBottom() { return y + height; }

    private float value(int part, int at) {
        compute();
        if (part < 0 || part >= count)
            throw new IndexOutOfBoundsException("Part " + part + " of " + count);

        return parts[part * VALUES + at];
    }

    private void compute() {
        if (!dirty)
            return;

        dirty = false;
        count = 0;
        if (width <= 0 || height <= 0)
            return;

        // Margins reduced in proportion when the rectangle is smaller than both
        float scaleX = left + right > width ? width / (left + right) : 1f;
        float scaleY = top + bottom > height ? height / (top + bottom) : 1f;
        lines(xs, x, x + left * scaleX, x + width - right * scaleX, x + width);
        lines(ys, y, y + top * scaleY, y + height - bottom * scaleY, y + height);

        // The slice lines in the region, toward its center whichever way it goes; reduced in proportion when they
        // cross (margins wider than the region)
        float signU = u1 >= u0 ? 1f : -1f;
        float signV = v1 >= v0 ? 1f : -1f;
        float regionWidth = Math.abs(u1 - u0), regionHeight = Math.abs(v1 - v0);
        float scaleU = sourceLeft + sourceRight > regionWidth ? regionWidth / (sourceLeft + sourceRight) : 1f;
        float scaleV = sourceTop + sourceBottom > regionHeight ? regionHeight / (sourceTop + sourceBottom) : 1f;
        lines(us, u0, u0 + signU * sourceLeft * scaleU, u1 - signU * sourceRight * scaleU, u1);
        lines(vs, v0, v0 + signV * sourceTop * scaleV, v1 - signV * sourceBottom * scaleV, v1);

        for (int row = 0; row < 3; ++row) {
            if (ys[row + 1] - ys[row] <= 0)
                continue;
            for (int column = 0; column < 3; ++column) {
                if (xs[column + 1] - xs[column] <= 0)
                    continue;

                int at = count * VALUES;
                parts[at] = xs[column];
                parts[at + 1] = ys[row];
                parts[at + 2] = xs[column + 1];
                parts[at + 3] = ys[row + 1];
                parts[at + 4] = us[column];
                parts[at + 5] = vs[row];
                parts[at + 6] = us[column + 1];
                parts[at + 7] = vs[row + 1];
                ++count;
            }
        }
    }

    private static void lines(float[] lines, float first, float second, float third, float fourth) {
        lines[0] = first;
        lines[1] = second;
        lines[2] = third;
        lines[3] = fourth;
    }
}
