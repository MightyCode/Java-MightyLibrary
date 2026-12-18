package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.ESVGGradientType;
import io.github.mightycode.mightylib.resources.svg.ESVGUnits;
import io.github.mightycode.mightylib.resources.svg.SVGGradient;
import org.joml.Matrix3x2f;

/*
 * The data of a painted gradient as the gradient table stores it, and the same computations as 2D/svg/svg2DF.glsl, on
 * the CPU (without GL: the reference of the tests and what the workers compute).
 *
 * Ramp: RAMP_TEXELS colors 0xRR, 0xGG, 0xBB, 0xAA (texel i at the offset i / (RAMP_TEXELS - 1)), interpolated between
 * the stops on the sRGB values premultiplied by their alpha (no grey toward a transparent stop), stored with a straight
 * alpha; the first and last stops extend to the ends.
 *
 * Parameters: PARAM_FLOATS floats, three RGBA texels:
 *  0: m00, m01, m10, m11 and 1: m20, m21, type, spread - the matrix from the space of the shape to the space of the
 *     gradient (units, bounding box, inverse gradientTransform), moved so that a linear gradient reads its offset t as
 *     x, and a radial one has its focal center at the origin; type TYPE_*, spread the ordinal of ESVGSpread;
 *  2: for a radial gradient, the center of the end circle (from the focal center), the focal radius fr, and r - fr.
 */
public final class SVGGradientMath {
    public static final int RAMP_TEXELS = 256;
    public static final int RAMP_BYTES = RAMP_TEXELS * 4;
    public static final int PARAM_FLOATS = 12;

    public static final float TYPE_LINEAR = 0f;
    public static final float TYPE_RADIAL = 1f;
    // A gradient of no length, of radius 0 or of a matrix that can't be inverted: its last stop everywhere
    public static final float TYPE_LAST_STOP = 2f;

    private static final int SPREAD_PAD = 0;
    private static final int SPREAD_REFLECT = 1;

    private SVGGradientMath() {
    }

    // What Params computes with, one by thread (the builder of a worker, the main thread)
    public static final class Scratch {
        private final Matrix3x2f matrix = new Matrix3x2f();
        private final Matrix3x2f other = new Matrix3x2f();
        private final float[] extra = new float[4];
    }

    // The floats of a gradient of the file (layout SVGTimeline.GRADIENT_*)
    private static float[] Pose(SVGGradient gradient) {
        float[] pose = new float[SVGTimeline.GRADIENT_STOPS + gradient.stopCount() * SVGTimeline.GRADIENT_STOP_STRIDE];
        SVGTimeline.BaseGradientPose(gradient, pose, 0);
        return pose;
    }

    /* Writes the RAMP_BYTES bytes of the ramp of the gradient into out from offset */
    public static void Ramp(SVGGradient gradient, byte[] out, int offset) {
        Ramp(gradient.stopCount(), Pose(gradient), 0, out, offset);
    }

    /*
     * The same from the floats of a gradient read in pose at at (layout SVGTimeline.GRADIENT_*: the pose of the file
     * or an animated one, its stops in order): the same ramp as the gradient written with these values. Allocates
     * nothing.
     */
    public static void Ramp(int count, float[] pose, int at, byte[] out, int offset) {
        int stops = at + SVGTimeline.GRADIENT_STOPS;
        int stride = SVGTimeline.GRADIENT_STOP_STRIDE;
        for (int i = 0; i < RAMP_TEXELS; ++i) {
            int texel = offset + i * 4;
            if (count == 0) {
                out[texel] = out[texel + 1] = out[texel + 2] = out[texel + 3] = 0;
                continue;
            }
            float t = i / (float) (RAMP_TEXELS - 1);
            // The last stop at or before t (the later one of stops at the same offset), the next one after it
            int from = -1;
            while (from + 1 < count && pose[stops + (from + 1) * stride + SVGTimeline.STOP_OFFSET] <= t)
                ++from;
            int to = Math.min(from + 1, count - 1);
            from = Math.max(from, 0);
            int s0 = stops + from * stride, s1 = stops + to * stride;
            float start = pose[s0 + SVGTimeline.STOP_OFFSET], end = pose[s1 + SVGTimeline.STOP_OFFSET];
            float f = end > start ? Math.max(0f, Math.min(1f, (t - start) / (end - start))) : 0f;
            if (t < pose[stops + SVGTimeline.STOP_OFFSET])
                f = 0f;

            float a0 = pose[s0 + SVGTimeline.STOP_COLOR + 3] * pose[s0 + SVGTimeline.STOP_OPACITY];
            float a1 = pose[s1 + SVGTimeline.STOP_COLOR + 3] * pose[s1 + SVGTimeline.STOP_OPACITY];
            float alpha = a0 + (a1 - a0) * f;
            for (int channel = 0; channel < 3; ++channel) {
                float v0 = pose[s0 + SVGTimeline.STOP_COLOR + channel];
                float v1 = pose[s1 + SVGTimeline.STOP_COLOR + channel];
                float value = alpha > 0f ? (v0 * a0 + (v1 * a1 - v0 * a0) * f) / alpha : v0 + (v1 - v0) * f;
                out[texel + channel] = (byte) Byte(value);
            }
            out[texel + 3] = (byte) Byte(alpha);
        }
    }

    /*
     * Writes the PARAM_FLOATS parameters of the gradient painted on a shape whose fill has the box (min x, min y,
     * max x, max y) in the space of the shape; false when the paint is ignored (objectBoundingBox on a box of no width
     * or no height), nothing written then
     */
    public static boolean Params(SVGGradient gradient, float minX, float minY, float maxX, float maxY, float[] out,
                                 int offset) {
        return Params(gradient, Pose(gradient), 0, minX, minY, maxX, maxY, out, offset, new Scratch());
    }

    /*
     * The same with the lengths and the gradientTransform of the gradient read in pose at at (layout
     * SVGTimeline.GRADIENT_*: the pose of the file or an animated one); its type, units and spread are those of the
     * gradient. Allocates nothing.
     */
    public static boolean Params(SVGGradient gradient, float[] pose, int at, float minX, float minY, float maxX,
                                 float maxY, float[] out, int offset, Scratch scratch) {
        Matrix3x2f matrix = scratch.matrix.identity();
        if (gradient.units() == ESVGUnits.OBJECT_BOUNDING_BOX) {
            float width = maxX - minX, height = maxY - minY;
            if (!(width > 0f) || !(height > 0f) || !Float.isFinite(width) || !Float.isFinite(height))
                return false;
            matrix.translate(minX, minY).scale(width, height);
        }
        // From the gradient space into the shape space, then its inverse
        int t = at + SVGTimeline.GRADIENT_TRANSFORM;
        matrix.mul(scratch.other.set(pose[t], pose[t + 1], pose[t + 2], pose[t + 3], pose[t + 4], pose[t + 5]));
        float determinant = matrix.determinant();
        boolean lastStop = determinant == 0f || !Float.isFinite(determinant);
        if (!lastStop)
            matrix.invert();

        float[] extra = scratch.extra;
        extra[0] = extra[1] = extra[2] = extra[3] = 0f;
        int g = at + SVGTimeline.GRADIENT_GEOMETRY;
        float type;
        if (lastStop) {
            type = TYPE_LAST_STOP;
        } else if (gradient.type() == ESVGGradientType.LINEAR) {
            float x1 = pose[g], y1 = pose[g + 1];
            float dx = pose[g + 2] - x1, dy = pose[g + 3] - y1;
            float length2 = dx * dx + dy * dy;
            if (length2 > 0f && Float.isFinite(length2)) {
                type = TYPE_LINEAR;
                // x: the projection on the vector, divided by its length squared; y: across it
                scratch.other.set(dx / length2, -dy / length2, dy / length2, dx / length2,
                        -(dx * x1 + dy * y1) / length2, (dy * x1 - dx * y1) / length2).mul(matrix, matrix);
            } else {
                type = TYPE_LAST_STOP;
            }
        } else {
            float cx = pose[g], cy = pose[g + 1], r = pose[g + 2], fx = pose[g + 3], fy = pose[g + 4];
            float fr = pose[g + 5];
            if (r > 0f && Float.isFinite(r)) {
                type = TYPE_RADIAL;
                scratch.other.translation(-fx, -fy).mul(matrix, matrix);
                extra[0] = cx - fx;
                extra[1] = cy - fy;
                extra[2] = fr;
                extra[3] = r - fr;
            } else {
                type = TYPE_LAST_STOP;
            }
        }
        if (type == TYPE_LAST_STOP)
            matrix.identity();

        out[offset] = matrix.m00();
        out[offset + 1] = matrix.m01();
        out[offset + 2] = matrix.m10();
        out[offset + 3] = matrix.m11();
        out[offset + 4] = matrix.m20();
        out[offset + 5] = matrix.m21();
        out[offset + 6] = type;
        out[offset + 7] = gradient.spread().ordinal();
        System.arraycopy(extra, 0, out, offset + 8, 4);
        return true;
    }

    /*
     * The offset t of the gradient at the point (x, y) of the space of the shape, before the spread: NaN where a
     * radial gradient paints nothing (no circle of radius 0 or more goes through the point: outside the cone of a
     * focal circle outside the end circle); 1 for TYPE_LAST_STOP
     */
    public static float T(float[] params, int offset, float x, float y) {
        float type = params[offset + 6];
        if (type == TYPE_LAST_STOP)
            return 1f;
        float ux = params[offset] * x + params[offset + 2] * y + params[offset + 4];
        if (type == TYPE_LINEAR)
            return ux;
        float uy = params[offset + 1] * x + params[offset + 3] * y + params[offset + 5];
        return RadialT(ux, uy, params[offset + 8], params[offset + 9], params[offset + 10], params[offset + 11]);
    }

    /*
     * The largest t whose circle (center t * (cdx, cdy), radius fr + t * dr, from the focal circle at t = 0 to the end
     * circle at t = 1) goes through (x, y) with a radius of 0 or more; NaN when none
     */
    static float RadialT(float x, float y, float cdx, float cdy, float fr, float dr) {
        float a = cdx * cdx + cdy * cdy - dr * dr;
        float b = x * cdx + y * cdy + fr * dr;
        float c = x * x + y * y - fr * fr;
        if (Math.abs(a) <= 1e-6f * (cdx * cdx + cdy * cdy + dr * dr)) {
            // The focal circle touches the end circle from inside: one root
            if (b == 0f)
                return Float.NaN;
            float t = c / (2f * b);
            return fr + t * dr >= 0f ? t : Float.NaN;
        }
        float discriminant = b * b - a * c;
        if (discriminant < 0f)
            return Float.NaN;
        float root = (float) Math.sqrt(discriminant);
        float t1 = (b + root) / a, t2 = (b - root) / a;
        float larger = Math.max(t1, t2), smaller = Math.min(t1, t2);
        if (fr + larger * dr >= 0f)
            return larger;
        if (fr + smaller * dr >= 0f)
            return smaller;
        return Float.NaN;
    }

    /* The offset t brought into [0, 1] by the spread (the ordinal of ESVGSpread): pad, reflect, repeat */
    public static float Spread(float t, int spread) {
        if (spread == SPREAD_PAD)
            return Math.max(0f, Math.min(1f, t));
        if (spread == SPREAD_REFLECT) {
            float m = t - 2f * (float) Math.floor(t * 0.5f);
            return m > 1f ? 2f - m : m;
        }
        return t - (float) Math.floor(t);
    }

    /*
     * The position in the ramp of the point (x, y) of the space of the shape, from 0 to 1: T then the spread of the
     * parameters; NaN where nothing is painted
     */
    public static float RampPosition(float[] params, int offset, float x, float y) {
        if (params[offset + 6] == TYPE_LAST_STOP)
            return 1f;
        float t = T(params, offset, x, y);
        return Float.isNaN(t) ? t : Spread(t, (int) params[offset + 7]);
    }

    /*
     * The color of the ramp at the position u (0 to 1), as a texture of linear filtering reads it at
     * (u * (RAMP_TEXELS - 1) + 0.5) / RAMP_TEXELS: red, green, blue (sRGB values) and straight alpha, from 0 to 1
     */
    public static void SampleRamp(byte[] ramp, int offset, float u, float[] rgba) {
        float position = Math.max(0f, Math.min(1f, u)) * (RAMP_TEXELS - 1);
        int i = Math.min((int) Math.floor(position), RAMP_TEXELS - 2);
        float f = position - i;
        for (int channel = 0; channel < 4; ++channel) {
            float v0 = (ramp[offset + i * 4 + channel] & 0xFF) / 255f;
            float v1 = (ramp[offset + (i + 1) * 4 + channel] & 0xFF) / 255f;
            rgba[channel] = v0 + (v1 - v0) * f;
        }
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }
}
