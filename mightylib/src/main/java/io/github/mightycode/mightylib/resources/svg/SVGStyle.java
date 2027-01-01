package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;

import java.util.Arrays;

/**
 * Immutable computed style of an SVG node: the presentation attributes, the {@code <style>} rules and the
 * {@code style} attribute in the order of CSS, with the inherited properties taken from the parent. Lengths are in
 * user units of the node.
 */
public final class SVGStyle {
    private final SVGPaint fill;
    private final float fillOpacity;
    private final EFillRule fillRule;
    private final SVGPaint stroke;
    private final float strokeOpacity;
    private final float strokeWidth;
    private final EStrokeJoin strokeLineJoin;
    private final EStrokeCap strokeLineCap;
    private final float strokeMiterLimit;
    // null: no dashes; even length otherwise
    private final float[] strokeDashArray;
    private final float strokeDashOffset;
    private final boolean nonScalingStroke;
    private final int color;
    private final SVGClipPath clipPath;
    private final EFillRule clipRule;
    private final boolean strokeBeforeFill;
    private final float opacity;
    private final boolean displayed;
    private final boolean visible;
    private final float fontSize;
    // Not inherited, kept for "inherit" in a <stop>: its color (currentColor resolved) and opacity
    private final int stopColor;
    private final float stopOpacity;
    // The inherited properties an animation may change that this node declares itself (DECLARED_* bits)
    private final int declared;

    static final int DECLARED_FILL = 1;
    static final int DECLARED_STROKE = 1 << 1;
    static final int DECLARED_FILL_OPACITY = 1 << 2;
    static final int DECLARED_STROKE_OPACITY = 1 << 3;
    static final int DECLARED_VISIBILITY = 1 << 4;
    static final int DECLARED_STROKE_DASHOFFSET = 1 << 5;
    static final int DECLARED_STROKE_WIDTH = 1 << 6;
    static final int DECLARED_STROKE_DASHARRAY = 1 << 7;

    SVGStyle(SVGPaint fill, float fillOpacity, EFillRule fillRule, SVGPaint stroke, float strokeOpacity,
             float strokeWidth, EStrokeJoin strokeLineJoin, EStrokeCap strokeLineCap, float strokeMiterLimit,
             float[] strokeDashArray, float strokeDashOffset, boolean nonScalingStroke, int color,
             SVGClipPath clipPath, EFillRule clipRule, boolean strokeBeforeFill, float opacity, boolean displayed,
             boolean visible, float fontSize, int stopColor, float stopOpacity, int declared) {
        this.fill = fill;
        this.fillOpacity = fillOpacity;
        this.fillRule = fillRule;
        this.stroke = stroke;
        this.strokeOpacity = strokeOpacity;
        this.strokeWidth = strokeWidth;
        this.strokeLineJoin = strokeLineJoin;
        this.strokeLineCap = strokeLineCap;
        this.strokeMiterLimit = strokeMiterLimit;
        this.strokeDashArray = strokeDashArray;
        this.strokeDashOffset = strokeDashOffset;
        this.nonScalingStroke = nonScalingStroke;
        this.color = color;
        this.clipPath = clipPath;
        this.clipRule = clipRule;
        this.strokeBeforeFill = strokeBeforeFill;
        this.opacity = opacity;
        this.displayed = displayed;
        this.visible = visible;
        this.fontSize = fontSize;
        this.stopColor = stopColor;
        this.stopOpacity = stopOpacity;
        this.declared = declared;
    }

    // Initial values of every property, the parent style of the root
    static final SVGStyle INITIAL = new SVGStyle(SVGPaint.BLACK, 1, EFillRule.NON_ZERO, SVGPaint.NONE, 1, 1,
            EStrokeJoin.MITER, EStrokeCap.BUTT, 4, null, 0, false, 0x000000FF, null, EFillRule.NON_ZERO,
            false, 1, true, true, 16, 0x000000FF, 1, 0);

    // The same style without its clip path (a clip path that cuts nothing)
    SVGStyle withoutClipPath() {
        return new SVGStyle(fill, fillOpacity, fillRule, stroke, strokeOpacity, strokeWidth, strokeLineJoin,
                strokeLineCap, strokeMiterLimit, strokeDashArray, strokeDashOffset, nonScalingStroke, color, null,
                clipRule, strokeBeforeFill, opacity, displayed, visible, fontSize, stopColor, stopOpacity, declared);
    }

    /** Paint inside the shape, black by default. */
    public SVGPaint fill() {
        return fill;
    }

    /** From 0 to 1. */
    public float fillOpacity() {
        return fillOpacity;
    }

    public EFillRule fillRule() {
        return fillRule;
    }

    /** Paint of the outline, none by default. */
    public SVGPaint stroke() {
        return stroke;
    }

    /** From 0 to 1. */
    public float strokeOpacity() {
        return strokeOpacity;
    }

    /** Width of the outline, centered on the path, in user units. */
    public float strokeWidth() {
        return strokeWidth;
    }

    public EStrokeJoin strokeLineJoin() {
        return strokeLineJoin;
    }

    public EStrokeCap strokeLineCap() {
        return strokeLineCap;
    }

    /** Ratio of the miter length to the stroke width beyond which a miter join becomes a bevel, at least 1. */
    public float strokeMiterLimit() {
        return strokeMiterLimit;
    }

    /** True when the outline is dashed. */
    public boolean dashed() {
        return strokeDashArray != null;
    }

    /** Number of dash and gap lengths: even, 0 when not dashed. */
    public int dashCount() {
        return strokeDashArray == null ? 0 : strokeDashArray.length;
    }

    /** Length of a dash (even index) or a gap (odd index), in user units. */
    public float dash(int index) {
        return strokeDashArray[index];
    }

    /** Copy of the dash and gap lengths, empty when not dashed. */
    public float[] dashArray() {
        return strokeDashArray == null ? new float[0] : Arrays.copyOf(strokeDashArray, strokeDashArray.length);
    }

    /** Distance into the dash pattern at the start of the path, in user units. */
    public float strokeDashOffset() {
        return strokeDashOffset;
    }

    /** True for {@code vector-effect: non-scaling-stroke}: the stroke width is in virtual pixels, not scaled. */
    public boolean nonScalingStroke() {
        return nonScalingStroke;
    }

    /** The {@code color} property as {@code 0xRRGGBBAA}: the current color when the renderer gives none. */
    public int color() {
        return color;
    }

    /** Clip path of the node, null when it has none (or one that cuts nothing). */
    public SVGClipPath clipPath() {
        return clipPath;
    }

    public EFillRule clipRule() {
        return clipRule;
    }

    /** True when the stroke is painted before the fill ({@code paint-order}), false by default. */
    public boolean strokeBeforeFill() {
        return strokeBeforeFill;
    }

    /** Opacity of the node and its content as a whole, from 0 to 1 (not inherited). */
    public float opacity() {
        return opacity;
    }

    /** False for {@code display: none}: the node and its content are not drawn. */
    public boolean displayed() {
        return displayed;
    }

    /** False for {@code visibility: hidden} (or collapse): this shape is not drawn, a child may be visible again. */
    public boolean visible() {
        return visible;
    }

    /**
     * For an inherited property an animation may change ({@link ESVGAnimatedAttribute#inherited()}): true when this
     * node declares it (attribute, style rule or {@code style}; not {@code inherit}), false when it takes the value of
     * its parent, so that an animation of the parent changes it. Always true for the properties that are not inherited.
     */
    public boolean declares(ESVGAnimatedAttribute attribute) {
        switch (attribute) {
            case FILL:
                return (declared & DECLARED_FILL) != 0;
            case STROKE:
                return (declared & DECLARED_STROKE) != 0;
            case FILL_OPACITY:
                return (declared & DECLARED_FILL_OPACITY) != 0;
            case STROKE_OPACITY:
                return (declared & DECLARED_STROKE_OPACITY) != 0;
            case VISIBILITY:
                return (declared & DECLARED_VISIBILITY) != 0;
            case STROKE_DASHOFFSET:
                return (declared & DECLARED_STROKE_DASHOFFSET) != 0;
            case STROKE_WIDTH:
                return (declared & DECLARED_STROKE_WIDTH) != 0;
            case STROKE_DASHARRAY:
                return (declared & DECLARED_STROKE_DASHARRAY) != 0;
            default:
                return true;
        }
    }

    // Computed font size, for the em and ex units of the children
    float fontSize() {
        return fontSize;
    }

    // Computed stop-color and stop-opacity, for a <stop> child that inherits them
    int stopColor() {
        return stopColor;
    }

    float stopOpacity() {
        return stopOpacity;
    }

    /** The properties that differ from their initial value, as in CSS ("fill: #ff0000ff; stroke-width: 2"). */
    @Override
    public String toString() {
        StringBuilder builder = new StringBuilder();
        SVGStyle i = INITIAL;
        append(builder, "fill", fill.toString(), !fill.toString().equals(i.fill.toString()));
        append(builder, "fill-opacity", fillOpacity, fillOpacity != i.fillOpacity);
        append(builder, "fill-rule", "evenodd", fillRule != i.fillRule);
        append(builder, "stroke", stroke.toString(), !stroke.isNone());
        if (!stroke.isNone()) {
            append(builder, "stroke-opacity", strokeOpacity, strokeOpacity != i.strokeOpacity);
            append(builder, "stroke-width", strokeWidth, strokeWidth != i.strokeWidth);
            append(builder, "stroke-linejoin", strokeLineJoin.name().toLowerCase(java.util.Locale.ROOT),
                    strokeLineJoin != i.strokeLineJoin);
            append(builder, "stroke-linecap", strokeLineCap.name().toLowerCase(java.util.Locale.ROOT),
                    strokeLineCap != i.strokeLineCap);
            append(builder, "stroke-miterlimit", strokeMiterLimit, strokeMiterLimit != i.strokeMiterLimit);
            append(builder, "stroke-dasharray", Arrays.toString(strokeDashArray), strokeDashArray != null);
            append(builder, "stroke-dashoffset", strokeDashOffset, strokeDashOffset != 0);
            append(builder, "vector-effect", "non-scaling-stroke", nonScalingStroke);
            append(builder, "paint-order", "stroke", strokeBeforeFill);
        }
        append(builder, "color", String.format(java.util.Locale.ROOT, "#%08x", color), color != i.color);
        append(builder, "clip-path", clipPath == null ? "" : "url(#" + clipPath.id() + ")", clipPath != null);
        append(builder, "opacity", opacity, opacity != 1);
        append(builder, "display", "none", !displayed);
        append(builder, "visibility", "hidden", !visible);
        return builder.toString();
    }

    private static void append(StringBuilder builder, String name, Object value, boolean written) {
        if (!written)
            return;
        if (builder.length() > 0)
            builder.append("; ");
        builder.append(name).append(": ").append(value);
    }
}
