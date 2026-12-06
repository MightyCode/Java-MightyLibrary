package io.github.mightycode.mightylib.resources.svg;

// A length as written (value and unit), resolved later in user units: absolute units at 96 dpi, percentages of the
// viewport (width, height, or normalized diagonal), em and ex of the inherited font size
final class SVGLength {
    enum EUnit {
        NUMBER(1), PX(1), PT(96f / 72f), PC(16), MM(96f / 25.4f), CM(96f / 2.54f), IN(96), EM(0), EX(0), PERCENT(0);

        // User units per unit, for the absolute ones
        final float userUnits;

        EUnit(float userUnits) {
            this.userUnits = userUnits;
        }
    }

    // Which side of the viewport a percentage refers to
    static final int AXIS_X = 0;
    static final int AXIS_Y = 1;
    static final int AXIS_OTHER = 2;

    static final SVGLength ZERO = new SVGLength(0, EUnit.NUMBER);

    final float value;
    final EUnit unit;

    SVGLength(float value, EUnit unit) {
        this.value = value;
        this.unit = unit;
    }

    // The whole text is one length (whitespace around allowed), null otherwise
    static SVGLength parse(String text) {
        if (text == null)
            return null;
        SVGScanner scanner = new SVGScanner(text);
        scanner.skipWhitespace();
        SVGLength length = read(scanner);
        if (length == null)
            return null;
        scanner.skipWhitespace();
        return scanner.atEnd() ? length : null;
    }

    // Length at the cursor, null and cursor unchanged when there is none
    static SVGLength read(SVGScanner scanner) {
        int start = scanner.position();
        float value = scanner.number();
        if (Float.isNaN(value))
            return null;
        EUnit unit = readUnit(scanner);
        if (unit == null) {
            scanner.position(start);
            return null;
        }
        return new SVGLength(value, unit);
    }

    private static EUnit readUnit(SVGScanner scanner) {
        char c = scanner.peek();
        if (c == '%') {
            scanner.next();
            return EUnit.PERCENT;
        }
        if (!Character.isLetter(c))
            return EUnit.NUMBER;
        int start = scanner.position();
        while (Character.isLetter(scanner.peek()))
            scanner.next();
        int length = scanner.position() - start;
        scanner.position(start);
        if (length != 2)
            return null;
        for (EUnit unit : EUnit.values()) {
            if (unit == EUnit.NUMBER || unit == EUnit.PERCENT)
                continue;
            if (scanner.consumeWord(unit.name()))
                return unit;
        }
        return null;
    }

    boolean isPercent() {
        return unit == EUnit.PERCENT;
    }

    // In user units
    float toUser(int axis, float viewportWidth, float viewportHeight, float fontSize) {
        switch (unit) {
            case EM:
                return value * fontSize;
            case EX:
                return value * fontSize * 0.5f;
            case PERCENT:
                return value / 100f * reference(axis, viewportWidth, viewportHeight);
            default:
                return value * unit.userUnits;
        }
    }

    // In a bounding box space (objectBoundingBox): a percentage is a fraction, anything else is taken as a number
    float toFraction() {
        return unit == EUnit.PERCENT ? value / 100f : value;
    }

    static float reference(int axis, float viewportWidth, float viewportHeight) {
        if (axis == AXIS_X)
            return viewportWidth;
        if (axis == AXIS_Y)
            return viewportHeight;
        return (float) Math.sqrt((viewportWidth * viewportWidth + viewportHeight * viewportHeight) / 2.0);
    }

    @Override
    public String toString() {
        return value + (unit == EUnit.NUMBER ? "" : unit == EUnit.PERCENT ? "%" : unit.name().toLowerCase(java.util.Locale.ROOT));
    }
}
