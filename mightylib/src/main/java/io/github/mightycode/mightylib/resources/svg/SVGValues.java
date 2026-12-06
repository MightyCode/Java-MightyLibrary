package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// Values of SVG attributes, without state: an invalid value gives NaN or null, never an exception
final class SVGValues {
    private SVGValues() {
    }

    // The whole text is one number (whitespace around allowed), NaN otherwise
    static float number(String text) {
        if (text == null)
            return Float.NaN;
        SVGScanner scanner = new SVGScanner(text);
        scanner.skipWhitespace();
        float value = scanner.number();
        scanner.skipWhitespace();
        return scanner.atEnd() ? value : Float.NaN;
    }

    // Numbers separated by whitespace and/or one comma, null when invalid (an empty text is an empty list)
    static float[] numberList(String text) {
        if (text == null)
            return null;
        SVGScanner scanner = new SVGScanner(text);
        float[] values = new float[8];
        int count = 0;
        scanner.skipWhitespace();
        while (!scanner.atEnd()) {
            float value = scanner.number();
            if (Float.isNaN(value))
                return null;
            if (count == values.length)
                values = Arrays.copyOf(values, count * 2);
            values[count++] = value;
            boolean comma = scanner.skipCommaWhitespace();
            if (comma && scanner.atEnd())
                return null;
        }
        return Arrays.copyOf(values, count);
    }

    // Lengths separated by whitespace and/or one comma, null when invalid
    static List<SVGLength> lengthList(String text) {
        if (text == null)
            return null;
        SVGScanner scanner = new SVGScanner(text);
        List<SVGLength> lengths = new ArrayList<>();
        scanner.skipWhitespace();
        while (!scanner.atEnd()) {
            SVGLength length = SVGLength.read(scanner);
            if (length == null)
                return null;
            lengths.add(length);
            boolean comma = scanner.skipCommaWhitespace();
            if (comma && scanner.atEnd())
                return null;
        }
        return lengths;
    }

    // A transform list (matrix, translate, scale, rotate, skewX, skewY), the first applied last as in SVG; an empty
    // text is the identity, null when invalid
    static Matrix3x2f transform(String text) {
        if (text == null)
            return null;
        Matrix3x2f result = new Matrix3x2f();
        Matrix3x2f step = new Matrix3x2f();
        float[] arguments = new float[6];
        SVGScanner scanner = new SVGScanner(text);
        scanner.skipWhitespace();
        boolean first = true;
        while (!scanner.atEnd()) {
            if (!first && scanner.skipCommaWhitespace() && scanner.atEnd())
                return null;
            first = false;
            int kind = readName(scanner);
            if (kind < 0)
                return null;
            scanner.skipWhitespace();
            if (scanner.peek() != '(')
                return null;
            scanner.next();
            scanner.skipWhitespace();
            int count = 0;
            while (scanner.peek() != ')') {
                if (count > 0)
                    scanner.skipCommaWhitespace();
                if (count == arguments.length)
                    return null;
                float value = scanner.number();
                if (Float.isNaN(value))
                    return null;
                arguments[count++] = value;
                scanner.skipWhitespace();
            }
            scanner.next();
            if (!build(kind, arguments, count, step))
                return null;
            result.mul(step);
            scanner.skipWhitespace();
        }
        return result;
    }

    private static final String[] TRANSFORM_NAMES = {"matrix", "translate", "scale", "rotate", "skewX", "skewY"};

    private static int readName(SVGScanner scanner) {
        for (int i = 0; i < TRANSFORM_NAMES.length; i++) {
            int start = scanner.position();
            // Case-sensitive, as in SVG: "Translate(1)" is invalid
            if (scanner.consumeExactWord(TRANSFORM_NAMES[i])) {
                // The whole word only: "scaleX" is not "scale"
                if (Character.isLetter(scanner.peek())) {
                    scanner.position(start);
                    continue;
                }
                return i;
            }
        }
        return -1;
    }

    private static boolean build(int kind, float[] a, int count, Matrix3x2f dest) {
        switch (kind) {
            case 0:
                if (count != 6)
                    return false;
                dest.set(a[0], a[1], a[2], a[3], a[4], a[5]);
                return true;
            case 1:
                if (count != 1 && count != 2)
                    return false;
                dest.translation(a[0], count == 2 ? a[1] : 0);
                return true;
            case 2:
                if (count != 1 && count != 2)
                    return false;
                dest.scaling(a[0], count == 2 ? a[1] : a[0]);
                return true;
            case 3:
                if (count != 1 && count != 3)
                    return false;
                float angle = (float) Math.toRadians(a[0]);
                if (count == 1)
                    dest.rotation(angle);
                else
                    dest.translation(a[1], a[2]).rotate(angle).translate(-a[1], -a[2]);
                return true;
            case 4:
                if (count != 1)
                    return false;
                dest.set(1, 0, (float) Math.tan(Math.toRadians(a[0])), 1, 0, 0);
                return true;
            case 5:
                if (count != 1)
                    return false;
                dest.set(1, (float) Math.tan(Math.toRadians(a[0])), 0, 1, 0, 0);
                return true;
            default:
                return false;
        }
    }
}
