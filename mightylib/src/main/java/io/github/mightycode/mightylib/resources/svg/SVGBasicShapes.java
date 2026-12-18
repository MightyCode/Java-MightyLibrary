package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;

// Basic shapes of SVG as paths, in the order of the specification (SVG 2): the rectangle starts at its top edge after
// the corner, the circle and the ellipse at their right point, and turn in the direction of growing y first. A zero
// or negative size draws nothing (negative reported). Lengths already in user units.
final class SVGBasicShapes {
    // Handle length of a cubic curve close to a quarter of a circle of radius 1
    static final float KAPPA = 0.5522848f;

    private SVGBasicShapes() {
    }

    // rx or ry NaN when not given (auto): equal to the other one, 0 when both are missing
    static VectorPath rect(float x, float y, float width, float height, float rx, float ry, SVGProblems problems) {
        VectorPath.Builder builder = new VectorPath.Builder();
        rect(builder, x, y, width, height, rx, ry, problems);
        return builder.build();
    }

    // The same appended to a builder (nothing for no size); problems null: nothing reported
    static void rect(VectorPath.Builder builder, float x, float y, float width, float height, float rx, float ry,
                     SVGProblems problems) {
        if (problems != null && (width < 0 || height < 0))
            problems.report("rect with a negative size");
        if (!(width > 0) || !(height > 0))
            return;
        if (rx < 0) {
            if (problems != null)
                problems.report("rect with a negative rx");
            rx = Float.NaN;
        }
        if (ry < 0) {
            if (problems != null)
                problems.report("rect with a negative ry");
            ry = Float.NaN;
        }
        if (Float.isNaN(rx) && Float.isNaN(ry)) {
            rx = 0;
            ry = 0;
        } else if (Float.isNaN(rx)) {
            rx = ry;
        } else if (Float.isNaN(ry)) {
            ry = rx;
        }
        rx = Math.min(rx, width / 2);
        ry = Math.min(ry, height / 2);

        float right = x + width;
        float bottom = y + height;
        if (rx == 0 || ry == 0) {
            builder.moveTo(x, y);
            builder.lineTo(right, y);
            builder.lineTo(right, bottom);
            builder.lineTo(x, bottom);
            builder.close();
            return;
        }
        float kx = rx * KAPPA;
        float ky = ry * KAPPA;
        builder.moveTo(x + rx, y);
        builder.lineTo(right - rx, y);
        builder.cubicTo(right - rx + kx, y, right, y + ry - ky, right, y + ry);
        builder.lineTo(right, bottom - ry);
        builder.cubicTo(right, bottom - ry + ky, right - rx + kx, bottom, right - rx, bottom);
        builder.lineTo(x + rx, bottom);
        builder.cubicTo(x + rx - kx, bottom, x, bottom - ry + ky, x, bottom - ry);
        builder.lineTo(x, y + ry);
        builder.cubicTo(x, y + ry - ky, x + rx - kx, y, x + rx, y);
        builder.close();
    }

    static VectorPath circle(float cx, float cy, float r, SVGProblems problems) {
        VectorPath.Builder builder = new VectorPath.Builder();
        circle(builder, cx, cy, r, problems);
        return builder.build();
    }

    static void circle(VectorPath.Builder builder, float cx, float cy, float r, SVGProblems problems) {
        if (problems != null && r < 0)
            problems.report("circle with a negative r");
        if (r > 0)
            ellipsePath(builder, cx, cy, r, r);
    }

    // rx or ry NaN when not given (auto): equal to the other one
    static VectorPath ellipse(float cx, float cy, float rx, float ry, SVGProblems problems) {
        VectorPath.Builder builder = new VectorPath.Builder();
        ellipse(builder, cx, cy, rx, ry, problems);
        return builder.build();
    }

    static void ellipse(VectorPath.Builder builder, float cx, float cy, float rx, float ry, SVGProblems problems) {
        if (problems != null && (rx < 0 || ry < 0))
            problems.report("ellipse with a negative radius");
        if (Float.isNaN(rx))
            rx = ry;
        else if (Float.isNaN(ry))
            ry = rx;
        if (rx > 0 && ry > 0)
            ellipsePath(builder, cx, cy, rx, ry);
    }

    private static void ellipsePath(VectorPath.Builder builder, float cx, float cy, float rx, float ry) {
        float kx = rx * KAPPA;
        float ky = ry * KAPPA;
        builder.moveTo(cx + rx, cy);
        builder.cubicTo(cx + rx, cy + ky, cx + kx, cy + ry, cx, cy + ry);
        builder.cubicTo(cx - kx, cy + ry, cx - rx, cy + ky, cx - rx, cy);
        builder.cubicTo(cx - rx, cy - ky, cx - kx, cy - ry, cx, cy - ry);
        builder.cubicTo(cx + kx, cy - ry, cx + rx, cy - ky, cx + rx, cy);
        builder.close();
    }

    static VectorPath line(float x1, float y1, float x2, float y2) {
        VectorPath.Builder builder = new VectorPath.Builder();
        line(builder, x1, y1, x2, y2);
        return builder.build();
    }

    static void line(VectorPath.Builder builder, float x1, float y1, float x2, float y2) {
        builder.moveTo(x1, y1);
        builder.lineTo(x2, y2);
    }

    // "points" of polyline and polygon: read up to the first error (reported), an odd last coordinate ignored
    static VectorPath points(String points, boolean closed, SVGProblems problems) {
        String element = closed ? "polygon" : "polyline";
        VectorPath.Builder builder = new VectorPath.Builder();
        if (points == null)
            return VectorPath.EMPTY;
        SVGScanner scanner = new SVGScanner(points);
        scanner.skipWhitespace();
        boolean first = true;
        while (!scanner.atEnd()) {
            if (!first)
                scanner.skipCommaWhitespace();
            float x = scanner.number();
            if (Float.isNaN(x)) {
                problems.report("invalid points of " + element);
                break;
            }
            scanner.skipCommaWhitespace();
            if (scanner.atEnd()) {
                problems.report(element + " with an odd number of coordinates");
                break;
            }
            float y = scanner.number();
            if (Float.isNaN(y)) {
                problems.report("invalid points of " + element);
                break;
            }
            if (first)
                builder.moveTo(x, y);
            else
                builder.lineTo(x, y);
            first = false;
            scanner.skipWhitespace();
        }
        if (closed && !builder.isEmpty())
            builder.close();
        return builder.build();
    }
}
