package io.github.mightycode.mightylib.resources.svg;

// Path data ("d") of SVG into absolute moves, lines, quadratic and cubic curves and closes: every command, absolute
// and relative, implicit repetitions, S and T reflecting the previous control point, H and V, arcs as cubic curves of
// at most 90 degrees (center parameterization of the implementation notes of SVG). On an error, the path is kept up to
// the last complete command, as the specification requires.
final class SVGPathParser {
    private final SVGScanner scanner;
    private final SVGPathBuilder builder;
    private final float[] arguments = new float[7];

    // Second control point of the previous cubic (for S), control point of the previous quadratic (for T)
    private float cubicControlX, cubicControlY;
    private boolean cubicControl;
    private float quadControlX, quadControlY;
    private boolean quadControl;

    private SVGPathParser(String data, SVGPathBuilder builder) {
        this.scanner = new SVGScanner(data);
        this.builder = builder;
    }

    // False when the data has an error (the builder then holds the path up to it)
    static boolean parse(String data, SVGPathBuilder builder) {
        if (data == null)
            return true;
        return new SVGPathParser(data, builder).run();
    }

    private boolean run() {
        boolean first = true;
        scanner.skipWhitespace();
        while (!scanner.atEnd()) {
            char command = scanner.next();
            if (first && command != 'M' && command != 'm')
                return false;
            first = false;
            if (command == 'Z' || command == 'z') {
                builder.close();
                cubicControl = quadControl = false;
                scanner.skipWhitespace();
                continue;
            }
            int count = argumentCount(command);
            if (count < 0)
                return false;
            scanner.skipWhitespace();
            if (!readArguments(command, count))
                return false;
            apply(command);
            // Implicit repetitions: after a move, the next pairs are lines
            char repeated = command == 'M' ? 'L' : command == 'm' ? 'l' : command;
            while (true) {
                int before = scanner.position();
                boolean comma = scanner.skipCommaWhitespace();
                if (!startsNumber(scanner.peek())) {
                    if (comma)
                        return false;
                    scanner.position(before);
                    scanner.skipWhitespace();
                    break;
                }
                if (!readArguments(repeated, count))
                    return false;
                apply(repeated);
            }
        }
        return true;
    }

    private static boolean startsNumber(char c) {
        return SVGScanner.isDigit(c) || c == '-' || c == '+' || c == '.';
    }

    private static int argumentCount(char command) {
        switch (Character.toUpperCase(command)) {
            case 'M':
            case 'L':
            case 'T':
                return 2;
            case 'H':
            case 'V':
                return 1;
            case 'S':
            case 'Q':
                return 4;
            case 'C':
                return 6;
            case 'A':
                return 7;
            default:
                return -1;
        }
    }

    private boolean readArguments(char command, int count) {
        boolean arc = command == 'A' || command == 'a';
        for (int i = 0; i < count; i++) {
            if (i > 0)
                scanner.skipCommaWhitespace();
            if (arc && (i == 3 || i == 4)) {
                int flag = scanner.flag();
                if (flag < 0)
                    return false;
                arguments[i] = flag;
            } else {
                float value = scanner.number();
                if (Float.isNaN(value))
                    return false;
                arguments[i] = value;
            }
        }
        return true;
    }

    private void apply(char command) {
        boolean relative = Character.isLowerCase(command);
        float ox = relative ? builder.currentX() : 0;
        float oy = relative ? builder.currentY() : 0;
        float[] a = arguments;
        boolean cubic = false;
        boolean quad = false;
        switch (Character.toUpperCase(command)) {
            case 'M':
                builder.moveTo(ox + a[0], oy + a[1]);
                break;
            case 'L':
                builder.lineTo(ox + a[0], oy + a[1]);
                break;
            case 'H':
                builder.lineTo(ox + a[0], builder.currentY());
                break;
            case 'V':
                builder.lineTo(builder.currentX(), oy + a[0]);
                break;
            case 'C':
                cubicControlX = ox + a[2];
                cubicControlY = oy + a[3];
                builder.cubicTo(ox + a[0], oy + a[1], cubicControlX, cubicControlY, ox + a[4], oy + a[5]);
                cubic = true;
                break;
            case 'S': {
                float x1 = builder.currentX(), y1 = builder.currentY();
                if (cubicControl) {
                    x1 = 2 * x1 - cubicControlX;
                    y1 = 2 * y1 - cubicControlY;
                }
                cubicControlX = ox + a[0];
                cubicControlY = oy + a[1];
                builder.cubicTo(x1, y1, cubicControlX, cubicControlY, ox + a[2], oy + a[3]);
                cubic = true;
                break;
            }
            case 'Q':
                quadControlX = ox + a[0];
                quadControlY = oy + a[1];
                builder.quadTo(quadControlX, quadControlY, ox + a[2], oy + a[3]);
                quad = true;
                break;
            case 'T': {
                float x1 = builder.currentX(), y1 = builder.currentY();
                if (quadControl) {
                    x1 = 2 * x1 - quadControlX;
                    y1 = 2 * y1 - quadControlY;
                }
                quadControlX = x1;
                quadControlY = y1;
                builder.quadTo(x1, y1, ox + a[0], oy + a[1]);
                quad = true;
                break;
            }
            default:
                arc(builder, builder.currentX(), builder.currentY(), a[0], a[1], a[2], a[3] != 0, a[4] != 0,
                        ox + a[5], oy + a[6]);
                break;
        }
        cubicControl = cubic;
        quadControl = quad;
    }

    // Elliptical arc from the current point (x1, y1) to (x2, y2), as cubic curves of at most 90 degrees each
    static void arc(SVGPathBuilder builder, float x1, float y1, float rxIn, float ryIn, float angleDegrees,
                    boolean largeArc, boolean sweep, float x2, float y2) {
        if (x1 == x2 && y1 == y2)
            return;
        double rx = Math.abs(rxIn);
        double ry = Math.abs(ryIn);
        if (rx == 0 || ry == 0) {
            builder.lineTo(x2, y2);
            return;
        }
        double phi = Math.toRadians(angleDegrees % 360.0);
        double cos = Math.cos(phi);
        double sin = Math.sin(phi);
        double dx = (x1 - x2) / 2.0;
        double dy = (y1 - y2) / 2.0;
        double x1p = cos * dx + sin * dy;
        double y1p = -sin * dx + cos * dy;

        // Radii too small to join the points: scaled up just enough
        double lambda = (x1p * x1p) / (rx * rx) + (y1p * y1p) / (ry * ry);
        if (lambda > 1) {
            double scale = Math.sqrt(lambda);
            rx *= scale;
            ry *= scale;
        }
        double rx2 = rx * rx;
        double ry2 = ry * ry;
        double numerator = rx2 * ry2 - rx2 * y1p * y1p - ry2 * x1p * x1p;
        double denominator = rx2 * y1p * y1p + ry2 * x1p * x1p;
        double coefficient = denominator == 0 ? 0 : Math.sqrt(Math.max(0, numerator / denominator));
        if (largeArc == sweep)
            coefficient = -coefficient;
        double cxp = coefficient * rx * y1p / ry;
        double cyp = -coefficient * ry * x1p / rx;
        double cx = cos * cxp - sin * cyp + (x1 + x2) / 2.0;
        double cy = sin * cxp + cos * cyp + (y1 + y2) / 2.0;

        double theta1 = angle(1, 0, (x1p - cxp) / rx, (y1p - cyp) / ry);
        double delta = angle((x1p - cxp) / rx, (y1p - cyp) / ry, (-x1p - cxp) / rx, (-y1p - cyp) / ry);
        if (!sweep && delta > 0)
            delta -= 2 * Math.PI;
        else if (sweep && delta < 0)
            delta += 2 * Math.PI;

        int segments = Math.max(1, (int) Math.ceil(Math.abs(delta) / (Math.PI / 2) - 1e-7));
        double step = delta / segments;
        double k = 4.0 / 3.0 * Math.tan(step / 4);
        double t1 = theta1;
        double startX = Math.cos(t1), startY = Math.sin(t1);
        for (int i = 0; i < segments; i++) {
            double t2 = t1 + step;
            double endX = Math.cos(t2), endY = Math.sin(t2);
            double c1x = startX - k * startY, c1y = startY + k * startX;
            double c2x = endX + k * endY, c2y = endY - k * endX;
            boolean last = i == segments - 1;
            builder.cubicTo(
                    mapX(c1x, c1y, cx, rx, ry, cos, sin), mapY(c1x, c1y, cy, rx, ry, cos, sin),
                    mapX(c2x, c2y, cx, rx, ry, cos, sin), mapY(c2x, c2y, cy, rx, ry, cos, sin),
                    last ? x2 : mapX(endX, endY, cx, rx, ry, cos, sin),
                    last ? y2 : mapY(endX, endY, cy, rx, ry, cos, sin));
            t1 = t2;
            startX = endX;
            startY = endY;
        }
    }

    private static float mapX(double x, double y, double cx, double rx, double ry, double cos, double sin) {
        return (float) (cx + rx * cos * x - ry * sin * y);
    }

    private static float mapY(double x, double y, double cy, double rx, double ry, double cos, double sin) {
        return (float) (cy + rx * sin * x + ry * cos * y);
    }

    // Signed angle from u to v
    private static double angle(double ux, double uy, double vx, double vy) {
        return Math.atan2(ux * vy - uy * vx, ux * vx + uy * vy);
    }
}
