package io.github.mightycode.mightylib.resources.svg;

/**
 * Alignment of a {@code viewBox} in its viewport ({@code preserveAspectRatio}): where the box goes on each axis when
 * its aspect ratio is kept, or {@link #NONE} to stretch it.
 */
public enum ESVGAlign {
    /** Stretched to the viewport, aspect ratio not kept. */
    NONE(0, 0),
    X_MIN_Y_MIN(0, 0), X_MID_Y_MIN(0.5f, 0), X_MAX_Y_MIN(1, 0),
    X_MIN_Y_MID(0, 0.5f), X_MID_Y_MID(0.5f, 0.5f), X_MAX_Y_MID(1, 0.5f),
    X_MIN_Y_MAX(0, 1), X_MID_Y_MAX(0.5f, 1), X_MAX_Y_MAX(1, 1);

    private final float x;
    private final float y;

    ESVGAlign(float x, float y) {
        this.x = x;
        this.y = y;
    }

    /** Part of the free horizontal space left of the box: 0 (min), 0.5 (mid) or 1 (max). */
    public float x() {
        return x;
    }

    /** Part of the free vertical space above the box: 0 (min), 0.5 (mid) or 1 (max). */
    public float y() {
        return y;
    }
}
