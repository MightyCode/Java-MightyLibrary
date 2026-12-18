package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;

import java.util.Arrays;

/**
 * Immutable basic shape a {@link SVGShape} was written as, with its lengths as written (in user units): what an
 * animation of {@code r}, {@code width}... starts from, the path of the shape being made again from them.
 */
public final class SVGBasicShape {
    /** Number of lengths of {@link #values(float[], int)}: one by {@link ESVGAnimatedAttribute#geometry()}. */
    public static final int VALUE_COUNT = ESVGAnimatedAttribute.FY.ordinal() - ESVGAnimatedAttribute.CX.ordinal() + 1;

    private final ESVGBasicShape kind;
    private final float[] values;

    // values: by geometryIndex(), NaN for a length the shape does not have or left to auto
    SVGBasicShape(ESVGBasicShape kind, float[] values) {
        this.kind = kind;
        this.values = values;
    }

    static float[] noValues() {
        float[] values = new float[VALUE_COUNT];
        Arrays.fill(values, Float.NaN);
        return values;
    }

    public ESVGBasicShape kind() {
        return kind;
    }

    /** True when the shape is written with this length ({@code r} for a circle, not for a rectangle). */
    public boolean has(ESVGAnimatedAttribute attribute) {
        return Has(kind, attribute);
    }

    /** True when a basic shape of this kind is written with this length. */
    public static boolean Has(ESVGBasicShape kind, ESVGAnimatedAttribute attribute) {
        switch (kind) {
            case RECT:
                return attribute == ESVGAnimatedAttribute.X || attribute == ESVGAnimatedAttribute.Y
                        || attribute == ESVGAnimatedAttribute.WIDTH || attribute == ESVGAnimatedAttribute.HEIGHT
                        || attribute == ESVGAnimatedAttribute.RX || attribute == ESVGAnimatedAttribute.RY;
            case CIRCLE:
                return attribute == ESVGAnimatedAttribute.CX || attribute == ESVGAnimatedAttribute.CY
                        || attribute == ESVGAnimatedAttribute.R;
            case ELLIPSE:
                return attribute == ESVGAnimatedAttribute.CX || attribute == ESVGAnimatedAttribute.CY
                        || attribute == ESVGAnimatedAttribute.RX || attribute == ESVGAnimatedAttribute.RY;
            case LINE:
                return attribute == ESVGAnimatedAttribute.X1 || attribute == ESVGAnimatedAttribute.Y1
                        || attribute == ESVGAnimatedAttribute.X2 || attribute == ESVGAnimatedAttribute.Y2;
            default:
                return false;
        }
    }

    /**
     * A length of the shape in user units; NaN for one it does not have ({@link #has(ESVGAnimatedAttribute)}) or left
     * to auto ({@code rx}, {@code ry}).
     */
    public float value(ESVGAnimatedAttribute attribute) {
        int index = attribute.geometryIndex();
        return index < 0 ? Float.NaN : values[index];
    }

    /** Copies the {@link #VALUE_COUNT} lengths, in the order of {@link ESVGAnimatedAttribute#geometryIndex()}. */
    public void values(float[] into, int at) {
        System.arraycopy(values, 0, into, at, VALUE_COUNT);
    }

    /**
     * Appends to a builder the path of a basic shape of a kind (not a polyline nor a polygon, which have no length)
     * with the {@link #VALUE_COUNT} lengths read at {@code at}, as the file is read: nothing for a size that is zero,
     * negative or NaN. Allocates nothing once the builder has grown.
     */
    public static void AppendPath(ESVGBasicShape kind, float[] values, int at, VectorPath.Builder into) {
        int cx = at + ESVGAnimatedAttribute.CX.geometryIndex();
        int rx = at + ESVGAnimatedAttribute.RX.geometryIndex();
        int x = at + ESVGAnimatedAttribute.X.geometryIndex();
        int x1 = at + ESVGAnimatedAttribute.X1.geometryIndex();
        switch (kind) {
            case RECT:
                SVGBasicShapes.rect(into, values[x], values[x + 1], values[x + 2], values[x + 3], values[rx],
                        values[rx + 1], null);
                break;
            case CIRCLE:
                SVGBasicShapes.circle(into, values[cx], values[cx + 1], values[cx + 2], null);
                break;
            case ELLIPSE:
                SVGBasicShapes.ellipse(into, values[cx], values[cx + 1], values[rx], values[rx + 1], null);
                break;
            case LINE:
                SVGBasicShapes.line(into, values[x1], values[x1 + 1], values[x1 + 2], values[x1 + 3]);
                break;
            default:
                break;
        }
    }

    long estimatedBytes() {
        return 32L + values.length * 4L;
    }
}
