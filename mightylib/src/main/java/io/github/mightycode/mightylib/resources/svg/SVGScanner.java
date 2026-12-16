package io.github.mightycode.mightylib.resources.svg;

// Cursor over an attribute value, with the number grammar of SVG: "1.5.5" is 1.5 then .5, "-1-2" is -1 then -2, an
// exponent only when "e" is followed by a digit (so "2em" is 2 then "em"). No allocation while scanning.
final class SVGScanner {
    private static final double[] POWERS_OF_TEN = new double[23];
    // Digits of the mantissa kept exactly (a long holds 18 digits); the next ones only move the exponent
    private static final int MAX_MANTISSA_DIGITS = 18;

    static {
        POWERS_OF_TEN[0] = 1;
        for (int i = 1; i < POWERS_OF_TEN.length; i++)
            POWERS_OF_TEN[i] = POWERS_OF_TEN[i - 1] * 10;
    }

    private final String text;
    private final int end;
    private int position;

    SVGScanner(String text) {
        this.text = text;
        this.end = text.length();
        this.position = 0;
    }

    int position() {
        return position;
    }

    void position(int position) {
        this.position = position;
    }

    boolean atEnd() {
        return position >= end;
    }

    // Character at the cursor, 0 at the end
    char peek() {
        return position < end ? text.charAt(position) : 0;
    }

    char next() {
        return text.charAt(position++);
    }

    static boolean isWhitespace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f';
    }

    void skipWhitespace() {
        while (position < end && isWhitespace(text.charAt(position)))
            position++;
    }

    // Whitespace, at most one comma, whitespace; true when a comma was read
    boolean skipCommaWhitespace() {
        skipWhitespace();
        boolean comma = false;
        if (position < end && text.charAt(position) == ',') {
            comma = true;
            position++;
            skipWhitespace();
        }
        return comma;
    }

    // True and consumed when the next characters are this word (case ignored)
    boolean consumeWord(String word) {
        if (!text.regionMatches(true, position, word, 0, word.length()))
            return false;
        position += word.length();
        return true;
    }

    // True and consumed when the next characters are exactly this word (case kept: names of transforms)
    boolean consumeExactWord(String word) {
        if (!text.startsWith(word, position))
            return false;
        position += word.length();
        return true;
    }

    String remaining() {
        return text.substring(position);
    }

    // Number at the cursor (no whitespace skipped), NaN and cursor unchanged when there is none
    float number() {
        int start = position;
        int i = position;
        boolean negative = false;
        if (i < end && (text.charAt(i) == '+' || text.charAt(i) == '-')) {
            negative = text.charAt(i) == '-';
            i++;
        }

        long mantissa = 0;
        int mantissaDigits = 0;
        int exponent = 0;
        boolean anyDigit = false;
        while (i < end && isDigit(text.charAt(i))) {
            anyDigit = true;
            if (mantissaDigits < MAX_MANTISSA_DIGITS) {
                mantissa = mantissa * 10 + (text.charAt(i) - '0');
                if (mantissa != 0)
                    mantissaDigits++;
            } else {
                exponent++;
            }
            i++;
        }
        // "1." is a number (digits then a dot), ".5" too, a lone "." is not
        if (i < end && text.charAt(i) == '.' && (anyDigit || (i + 1 < end && isDigit(text.charAt(i + 1))))) {
            i++;
            while (i < end && isDigit(text.charAt(i))) {
                anyDigit = true;
                if (mantissaDigits < MAX_MANTISSA_DIGITS) {
                    mantissa = mantissa * 10 + (text.charAt(i) - '0');
                    if (mantissa != 0)
                        mantissaDigits++;
                    exponent--;
                }
                i++;
            }
        }
        if (!anyDigit) {
            position = start;
            return Float.NaN;
        }

        if (i < end && (text.charAt(i) == 'e' || text.charAt(i) == 'E')) {
            int j = i + 1;
            boolean negativeExponent = false;
            if (j < end && (text.charAt(j) == '+' || text.charAt(j) == '-')) {
                negativeExponent = text.charAt(j) == '-';
                j++;
            }
            if (j < end && isDigit(text.charAt(j))) {
                int written = 0;
                while (j < end && isDigit(text.charAt(j))) {
                    // Saturated: beyond the range of a float either way
                    if (written < 1000)
                        written = written * 10 + (text.charAt(j) - '0');
                    j++;
                }
                exponent += negativeExponent ? -written : written;
                i = j;
            }
        }

        position = i;
        double value = mantissa;
        if (exponent != 0 && mantissa != 0) {
            if (exponent > 0 && exponent < POWERS_OF_TEN.length)
                value *= POWERS_OF_TEN[exponent];
            else if (exponent < 0 && -exponent < POWERS_OF_TEN.length)
                value /= POWERS_OF_TEN[-exponent];
            else
                value *= Math.pow(10, exponent);
        }
        return (float) (negative ? -value : value);
    }

    // Flag of an arc ("0" or "1", may be glued to what follows), -1 and cursor unchanged when there is none
    int flag() {
        if (position < end) {
            char c = text.charAt(position);
            if (c == '0' || c == '1') {
                position++;
                return c - '0';
            }
        }
        return -1;
    }

    static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
