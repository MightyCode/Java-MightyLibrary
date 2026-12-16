package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;

// Path data ("d") of SVG into absolute moves, lines, quadratic and cubic curves and closes: every command, absolute
// and relative, implicit repetitions, S and T reflecting the previous control point, H and V, arcs as cubic curves
// (VectorPath.Builder.arcTo). On an error, the path is kept up to the last complete command, as the specification
// requires.
final class SVGPathParser {
    private final SVGScanner scanner;
    private final VectorPath.Builder builder;
    private final float[] arguments = new float[7];

    // Second control point of the previous cubic (for S), control point of the previous quadratic (for T)
    private float cubicControlX, cubicControlY;
    private boolean cubicControl;
    private float quadControlX, quadControlY;
    private boolean quadControl;

    private SVGPathParser(String data, VectorPath.Builder builder) {
        this.scanner = new SVGScanner(data);
        this.builder = builder;
    }

    // False when the data has an error (the builder then holds the path up to it)
    static boolean parse(String data, VectorPath.Builder builder) {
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
                builder.arcTo(a[0], a[1], a[2], a[3] != 0, a[4] != 0, ox + a[5], oy + a[6]);
                break;
        }
        cubicControl = cubic;
        quadControl = quad;
    }
}
