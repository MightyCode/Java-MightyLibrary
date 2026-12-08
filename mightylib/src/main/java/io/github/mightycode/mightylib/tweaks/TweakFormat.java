package io.github.mightycode.mightylib.tweaks;

import java.math.BigDecimal;
import java.util.regex.Pattern;

// Numbers of the tweaks as text: the shortest decimal that reads back the same float (15, 13.5, 0.0001), read back
// strictly (no NaN, Infinity, hexadecimal or "f" suffix)
final class TweakFormat {
    private static final Pattern DECIMAL = Pattern.compile("[+-]?(\\d+\\.?\\d*|\\.\\d+)([eE][+-]?\\d+)?");
    private static final Pattern INTEGER = Pattern.compile("[+-]?\\d+");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private TweakFormat() {}

    static String Float(float value) {
        if (!Float.isFinite(value))
            return Float.toString(value);
        return new BigDecimal(Float.toString(value)).stripTrailingZeros().toPlainString();
    }

    static float ParseFloat(String text) {
        if (!DECIMAL.matcher(text).matches())
            throw new IllegalArgumentException("Expected a decimal number, got ->" + text + "<-");
        float value = Float.parseFloat(text);
        if (!Float.isFinite(value))
            throw new IllegalArgumentException("Expected a finite number, got ->" + text + "<-");
        return value;
    }

    static int ParseInt(String text) {
        if (!INTEGER.matcher(text).matches())
            throw new IllegalArgumentException("Expected an integer, got ->" + text + "<-");
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Expected an integer between " + Integer.MIN_VALUE + " and "
                    + Integer.MAX_VALUE + ", got ->" + text + "<-", e);
        }
    }

    // Decimals separated by spaces or commas ("1.5 2", "1.5, 2")
    static float[] ParseFloats(String text, int min, int max, String what) {
        String trimmed = text.trim();
        String[] words = trimmed.isEmpty() ? new String[0] : SPACES.split(trimmed.replace(',', ' ').trim());
        if (words.length < min || words.length > max)
            throw new IllegalArgumentException("Expected " + what + ", got ->" + text + "<-");
        float[] values = new float[words.length];
        for (int i = 0; i < words.length; ++i)
            values[i] = ParseFloat(words[i]);
        return values;
    }

    static float CheckFinite(float value, String id) {
        if (!Float.isFinite(value))
            throw new IllegalArgumentException("The tweak " + id + " takes a finite number, got " + value);
        return value;
    }
}
