package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.ESVGCalcMode;
import io.github.mightycode.mightylib.resources.svg.ESVGTransformType;
import io.github.mightycode.mightylib.resources.svg.SVGAnimation;
import io.github.mightycode.mightylib.resources.svg.SVGTiming;

/**
 * Calculations of the SMIL animation functions, without state nor allocation: active duration, where a fraction of
 * the simple duration falls among the values ({@code keyTimes}, paced times, {@code keySplines}), distances of paced
 * animations, matrices of the transformations. Matrices are 6 floats (m00, m01, m10, m11, m20, m21) as JOML's
 * {@code Matrix3x2f}.
 */
public final class SVGAnimationMath {
    private SVGAnimationMath() {
    }

    /**
     * The intermediate active duration of a timing in seconds, before any end: the simple duration, else the repeats
     * ({@code dur × repeatCount}, {@code repeatDur}, the smallest); infinite when indefinite.
     */
    public static float IntermediateActiveDuration(SVGTiming timing) {
        float duration = timing.duration();
        float count = timing.repeatCount();
        float repeatDuration = timing.repeatDuration();
        if (Float.isNaN(count) && Float.isNaN(repeatDuration))
            return duration;
        float byCount = Float.isNaN(count) ? Float.POSITIVE_INFINITY : duration * count;
        float byDuration = Float.isNaN(repeatDuration) ? Float.POSITIVE_INFINITY : repeatDuration;
        return Math.min(byCount, byDuration);
    }

    /*
     * The segment of a fraction of the simple duration: out[0] = index of the first value of the segment, out[1] =
     * fraction inside it (0 to 1, eased for a spline; 0 for discrete). times: the key times of the points (count of
     * them), null for evenly spaced ones; splines: 4 floats by segment, null when not a spline
     */
    static void Segment(float fraction, int count, float[] times, ESVGCalcMode mode, SVGAnimation splines,
                        float[] out) {
        // Key times for fewer points than asked: never read beyond them
        if (times != null && times.length < count)
            count = times.length;
        if (count <= 1) {
            out[0] = 0;
            out[1] = 0;
            return;
        }
        if (mode == ESVGCalcMode.DISCRETE) {
            int index;
            if (times == null) {
                index = Math.min((int) Math.floor(fraction * count), count - 1);
            } else {
                index = 0;
                while (index + 1 < count && times[index + 1] <= fraction)
                    index++;
            }
            out[0] = Math.max(index, 0);
            out[1] = 0;
            return;
        }
        if (fraction >= 1) {
            out[0] = count - 2;
            out[1] = 1;
            return;
        }
        int index;
        float local;
        if (times == null) {
            float scaled = Math.max(fraction, 0) * (count - 1);
            index = Math.min((int) Math.floor(scaled), count - 2);
            local = scaled - index;
        } else {
            index = 0;
            while (index + 2 < count && times[index + 1] <= fraction)
                index++;
            float span = times[index + 1] - times[index];
            local = span > 0 ? (fraction - times[index]) / span : 1;
        }
        local = Math.max(0, Math.min(1, local));
        if (mode == ESVGCalcMode.SPLINE && splines != null && index < splines.keySplineCount())
            local = Spline(splines.keySpline(index, 0), splines.keySpline(index, 1), splines.keySpline(index, 2),
                    splines.keySpline(index, 3), local);
        out[0] = index;
        out[1] = local;
    }

    /*
     * The cubic Bézier easing (0,0) (x1,y1) (x2,y2) (1,1) at x: its parameter found by Newton steps, by bisection when
     * they fail, then its y
     */
    static float Spline(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0)
            return 0;
        if (x >= 1)
            return 1;
        double t = x;
        for (int i = 0; i < 8; i++) {
            double error = Bezier(x1, x2, t) - x;
            if (Math.abs(error) < 1e-7)
                return (float) Bezier(y1, y2, t);
            double slope = BezierSlope(x1, x2, t);
            if (Math.abs(slope) < 1e-6)
                break;
            t -= error / slope;
            if (t < 0 || t > 1)
                break;
        }
        double low = 0, high = 1;
        t = x;
        for (int i = 0; i < 64; i++) {
            double value = Bezier(x1, x2, t);
            if (Math.abs(value - x) < 1e-7)
                break;
            if (value < x)
                low = t;
            else
                high = t;
            t = (low + high) * 0.5;
        }
        return (float) Bezier(y1, y2, t);
    }

    // One coordinate of the curve from 0 to 1 through the control values a and b
    private static double Bezier(double a, double b, double t) {
        double u = 1 - t;
        return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t;
    }

    private static double BezierSlope(double a, double b, double t) {
        double u = 1 - t;
        return 3 * u * u * a + 6 * u * t * (b - a) + 3 * t * t * (1 - b);
    }

    /*
     * The key times of a paced animation: each point at the distance covered so far over the whole distance (count
     * points, the distance from each value to the next); null when the whole distance is 0 (then evenly spaced)
     */
    static float[] PacedTimes(SVGAnimation animation) {
        int count = animation.valueCount();
        if (count < 2)
            return null;
        float[] times = new float[count];
        double total = 0;
        double[] cumulative = new double[count];
        for (int i = 1; i < count; i++) {
            total += Distance(animation, i - 1, i);
            cumulative[i] = total;
        }
        if (!(total > 0))
            return null;
        for (int i = 1; i < count; i++)
            times[i] = (float) (cumulative[i] / total);
        times[count - 1] = 1;
        return times;
    }

    // Distance between two values of an animation, by type: number, RGB color, translation, scale, angle, point
    static double Distance(SVGAnimation animation, int a, int b) {
        ESVGAnimatedAttribute attribute = animation.attribute();
        switch (attribute) {
            case FILL:
            case STROKE:
            case STOP_COLOR: {
                double dr = animation.value(b, 0) - animation.value(a, 0);
                double dg = animation.value(b, 1) - animation.value(a, 1);
                double db = animation.value(b, 2) - animation.value(a, 2);
                double distance = Math.sqrt(dr * dr + dg * dg + db * db);
                return Double.isNaN(distance) ? 0 : distance;
            }
            case MOTION:
                return Math.hypot(animation.value(b, 0) - animation.value(a, 0),
                        animation.value(b, 1) - animation.value(a, 1));
            case TRANSFORM:
            case GRADIENT_TRANSFORM:
                if (animation.transformType() == ESVGTransformType.TRANSLATE
                        || animation.transformType() == ESVGTransformType.SCALE)
                    return Math.hypot(animation.value(b, 0) - animation.value(a, 0),
                            animation.value(b, 1) - animation.value(a, 1));
                return Math.abs(animation.value(b, 0) - animation.value(a, 0));
            default:
                return Math.abs(animation.value(b, 0) - animation.value(a, 0));
        }
    }

    /** The matrix of a transformation of the type with its 3 floats (angles in degrees) into m at offset at. */
    public static void Transform(ESVGTransformType type, float p0, float p1, float p2, float[] m, int at) {
        switch (type) {
            case TRANSLATE:
                Set(m, at, 1, 0, 0, 1, p0, p1);
                break;
            case SCALE:
                Set(m, at, p0, 0, 0, p1, 0, 0);
                break;
            case ROTATE: {
                double angle = Math.toRadians(p0);
                float cos = (float) Math.cos(angle), sin = (float) Math.sin(angle);
                // translate(cx, cy) · rotate · translate(-cx, -cy)
                Set(m, at, cos, sin, -sin, cos, p1 - cos * p1 + sin * p2, p2 - sin * p1 - cos * p2);
                break;
            }
            case SKEW_X:
                Set(m, at, 1, 0, (float) Math.tan(Math.toRadians(p0)), 1, 0, 0);
                break;
            case SKEW_Y:
                Set(m, at, 1, (float) Math.tan(Math.toRadians(p0)), 0, 1, 0, 0);
                break;
            default:
                Set(m, at, 1, 0, 0, 1, 0, 0);
                break;
        }
    }

    static void Set(float[] m, int at, float a, float b, float c, float d, float e, float f) {
        m[at] = a;
        m[at + 1] = b;
        m[at + 2] = c;
        m[at + 3] = d;
        m[at + 4] = e;
        m[at + 5] = f;
    }

    // m[at] = m[at] · n[nt]
    static void MulInto(float[] m, int at, float[] n, int nt) {
        float a = n[nt], b = n[nt + 1], c = n[nt + 2], d = n[nt + 3], e = n[nt + 4], f = n[nt + 5];
        float m00 = m[at], m01 = m[at + 1], m10 = m[at + 2], m11 = m[at + 3], m20 = m[at + 4], m21 = m[at + 5];
        m[at] = m00 * a + m10 * b;
        m[at + 1] = m01 * a + m11 * b;
        m[at + 2] = m00 * c + m10 * d;
        m[at + 3] = m01 * c + m11 * d;
        m[at + 4] = m00 * e + m10 * f + m20;
        m[at + 5] = m01 * e + m11 * f + m21;
    }

    // m[at] = n[nt] · m[at]
    static void PreMulInto(float[] m, int at, float[] n, int nt) {
        float a = m[at], b = m[at + 1], c = m[at + 2], d = m[at + 3], e = m[at + 4], f = m[at + 5];
        float n00 = n[nt], n01 = n[nt + 1], n10 = n[nt + 2], n11 = n[nt + 3], n20 = n[nt + 4], n21 = n[nt + 5];
        m[at] = n00 * a + n10 * b;
        m[at + 1] = n01 * a + n11 * b;
        m[at + 2] = n00 * c + n10 * d;
        m[at + 3] = n01 * c + n11 * d;
        m[at + 4] = n00 * e + n10 * f + n20;
        m[at + 5] = n01 * e + n11 * f + n21;
    }

    /** The largest singular value of the linear part (a, b) (c, d) as columns. */
    public static double LargestScale(double a, double b, double c, double d) {
        double sum = a * a + b * b + c * c + d * d;
        double determinant = a * d - b * c;
        double root = Math.sqrt(Math.max(sum * sum - 4 * determinant * determinant, 0));
        return Math.sqrt(0.5 * (sum + root));
    }
}
