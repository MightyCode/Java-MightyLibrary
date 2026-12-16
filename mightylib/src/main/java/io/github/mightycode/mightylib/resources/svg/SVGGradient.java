package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/**
 * Immutable linear or radial gradient of an SVG file, with the attributes and stops inherited through {@code href}
 * already resolved. Its geometry is in user units ({@link ESVGUnits#USER_SPACE_ON_USE}) or in fractions of the
 * bounding box of the painted shape ({@link ESVGUnits#OBJECT_BOUNDING_BOX}), then moved by {@link #transform()}.
 * Stops are sorted by offset (each at least the previous one), from 0 to 1.
 */
public final class SVGGradient {
    private final String id;
    private final ESVGGradientType type;
    private final ESVGUnits units;
    private final Matrix3x2f transform;
    private final ESVGSpread spread;
    // Linear: x1, y1, x2, y2; radial: cx, cy, r, fx, fy, fr
    private final float[] geometry;
    private final float[] offsets;
    private final int[] colors;
    private final float[] opacities;

    SVGGradient(String id, ESVGGradientType type, ESVGUnits units, Matrix3x2f transform, ESVGSpread spread,
                float[] geometry, float[] offsets, int[] colors, float[] opacities) {
        this.id = id;
        this.type = type;
        this.units = units;
        this.transform = transform;
        this.spread = spread;
        this.geometry = geometry;
        this.offsets = offsets;
        this.colors = colors;
        this.opacities = opacities;
    }

    public String id() {
        return id;
    }

    public ESVGGradientType type() {
        return type;
    }

    public ESVGUnits units() {
        return units;
    }

    /** The {@code gradientTransform}, applied after the units (read only). */
    public Matrix3x2fc transform() {
        return transform;
    }

    public ESVGSpread spread() {
        return spread;
    }

    /** Start of a linear gradient (0 for a radial one). */
    public float x1() {
        return type == ESVGGradientType.LINEAR ? geometry[0] : 0;
    }

    public float y1() {
        return type == ESVGGradientType.LINEAR ? geometry[1] : 0;
    }

    /** End of a linear gradient (0 for a radial one). */
    public float x2() {
        return type == ESVGGradientType.LINEAR ? geometry[2] : 0;
    }

    public float y2() {
        return type == ESVGGradientType.LINEAR ? geometry[3] : 0;
    }

    /** Center of the end circle of a radial gradient (0 for a linear one). */
    public float cx() {
        return type == ESVGGradientType.RADIAL ? geometry[0] : 0;
    }

    public float cy() {
        return type == ESVGGradientType.RADIAL ? geometry[1] : 0;
    }

    /** Radius of the end circle of a radial gradient (0 for a linear one). */
    public float r() {
        return type == ESVGGradientType.RADIAL ? geometry[2] : 0;
    }

    /** Center of the focal (start) circle of a radial gradient: the center when not written. */
    public float fx() {
        return type == ESVGGradientType.RADIAL ? geometry[3] : 0;
    }

    public float fy() {
        return type == ESVGGradientType.RADIAL ? geometry[4] : 0;
    }

    /** Radius of the focal circle of a radial gradient, 0 when not written. */
    public float fr() {
        return type == ESVGGradientType.RADIAL ? geometry[5] : 0;
    }

    /**
     * Number of stops. A paint refers only to gradients of at least 2 stops: with one, it is that color, with none,
     * nothing ({@link SVGDocument#gradients()} lists them all).
     */
    public int stopCount() {
        return offsets.length;
    }

    /** Position of the stop, from 0 to 1. */
    public float stopOffset(int index) {
        return offsets[index];
    }

    /** Color of the stop as {@code 0xRRGGBBAA}, its own alpha included, {@code stop-opacity} apart. */
    public int stopColor(int index) {
        return colors[index];
    }

    /** The {@code stop-opacity} of the stop, from 0 to 1. */
    public float stopOpacity(int index) {
        return opacities[index];
    }

    long estimatedBytes() {
        return 96L + geometry.length * 4L + offsets.length * 12L;
    }

    @Override
    public String toString() {
        return (type == ESVGGradientType.LINEAR ? "linearGradient #" : "radialGradient #") + id + " (" + offsets.length
                + " stops)";
    }
}
