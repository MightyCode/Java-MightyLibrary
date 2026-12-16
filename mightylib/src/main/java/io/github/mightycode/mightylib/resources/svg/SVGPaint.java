package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Immutable paint of a fill or a stroke: nothing, a color, the current color (chosen when drawing), or a gradient with
 * the paint to use when the gradient cannot be drawn. Colors are packed as {@code 0xRRGGBBAA}, not premultiplied, in
 * the sRGB space of the file.
 */
public final class SVGPaint {
    /** Nothing painted. */
    public static final SVGPaint NONE = new SVGPaint(ESVGPaintType.NONE, 0, null, null);
    /** The color given to the renderer, else the {@code color} property of the node. */
    public static final SVGPaint CURRENT_COLOR = new SVGPaint(ESVGPaintType.CURRENT_COLOR, 0, null, null);
    static final SVGPaint BLACK = color(0x000000FF);

    private final ESVGPaintType type;
    private final int rgba;
    private final SVGGradient gradient;
    private final SVGPaint fallback;

    private SVGPaint(ESVGPaintType type, int rgba, SVGGradient gradient, SVGPaint fallback) {
        this.type = type;
        this.rgba = rgba;
        this.gradient = gradient;
        this.fallback = fallback;
    }

    static SVGPaint color(int rgba) {
        return new SVGPaint(ESVGPaintType.COLOR, rgba, null, null);
    }

    static SVGPaint gradient(SVGGradient gradient, SVGPaint fallback) {
        return new SVGPaint(ESVGPaintType.GRADIENT, 0, gradient, fallback == null ? NONE : fallback);
    }

    public ESVGPaintType type() {
        return type;
    }

    public boolean isNone() {
        return type == ESVGPaintType.NONE;
    }

    /** The color as {@code 0xRRGGBBAA}; 0 unless {@link ESVGPaintType#COLOR}. */
    public int rgba() {
        return rgba;
    }

    /** Red of the color, from 0 to 1. */
    public float red() {
        return ((rgba >>> 24) & 0xFF) / 255f;
    }

    public float green() {
        return ((rgba >>> 16) & 0xFF) / 255f;
    }

    public float blue() {
        return ((rgba >>> 8) & 0xFF) / 255f;
    }

    /** Alpha of the color itself (as in {@code rgba()}), from 0 to 1, without the fill or stroke opacity. */
    public float alpha() {
        return (rgba & 0xFF) / 255f;
    }

    /** Writes the color into dest (components from 0 to 1) and returns dest. */
    public Color4f color(Color4f dest) {
        dest.set(red(), green(), blue(), alpha());
        return dest;
    }

    /** The gradient of a {@link ESVGPaintType#GRADIENT} paint, null otherwise. */
    public SVGGradient gradient() {
        return gradient;
    }

    /**
     * Paint of the file to use when the gradient is not drawn ({@code url(#id) fallback}): never a gradient,
     * {@link #NONE} when none was written. Null unless {@link ESVGPaintType#GRADIENT}.
     */
    public SVGPaint fallback() {
        return fallback;
    }

    /** "none", "#rrggbbaa", "currentColor" or "url(#id)". */
    @Override
    public String toString() {
        switch (type) {
            case NONE:
                return "none";
            case COLOR:
                return String.format(java.util.Locale.ROOT, "#%08x", rgba);
            case CURRENT_COLOR:
                return "currentColor";
            default:
                return "url(#" + gradient.id() + ")";
        }
    }
}
