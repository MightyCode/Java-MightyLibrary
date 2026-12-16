package io.github.mightycode.mightylib.resources.svg;

import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

// CSS colors of SVG files, packed as 0xRRGGBBAA in the low 32 bits of a long: hexadecimal (#rgb, #rgba, #rrggbb,
// #rrggbbaa), rgb()/rgba() (integers, percentages, numbers, with or without commas, "/ alpha"), hsl()/hsla(), the
// 147 names of CSS 3 with rebeccapurple and transparent; currentColor apart. Case is ignored.
final class SVGColors {
    static final long INVALID = -1L;
    static final long CURRENT_COLOR = -2L;

    static final Map<String, Integer> NAMES;

    static {
        Map<String, Integer> names = new HashMap<>();
        String[] table = {
                "aliceblue", "f0f8ff", "antiquewhite", "faebd7", "aqua", "00ffff", "aquamarine", "7fffd4",
                "azure", "f0ffff", "beige", "f5f5dc", "bisque", "ffe4c4", "black", "000000",
                "blanchedalmond", "ffebcd", "blue", "0000ff", "blueviolet", "8a2be2", "brown", "a52a2a",
                "burlywood", "deb887", "cadetblue", "5f9ea0", "chartreuse", "7fff00", "chocolate", "d2691e",
                "coral", "ff7f50", "cornflowerblue", "6495ed", "cornsilk", "fff8dc", "crimson", "dc143c",
                "cyan", "00ffff", "darkblue", "00008b", "darkcyan", "008b8b", "darkgoldenrod", "b8860b",
                "darkgray", "a9a9a9", "darkgreen", "006400", "darkgrey", "a9a9a9", "darkkhaki", "bdb76b",
                "darkmagenta", "8b008b", "darkolivegreen", "556b2f", "darkorange", "ff8c00", "darkorchid", "9932cc",
                "darkred", "8b0000", "darksalmon", "e9967a", "darkseagreen", "8fbc8f", "darkslateblue", "483d8b",
                "darkslategray", "2f4f4f", "darkslategrey", "2f4f4f", "darkturquoise", "00ced1", "darkviolet", "9400d3",
                "deeppink", "ff1493", "deepskyblue", "00bfff", "dimgray", "696969", "dimgrey", "696969",
                "dodgerblue", "1e90ff", "firebrick", "b22222", "floralwhite", "fffaf0", "forestgreen", "228b22",
                "fuchsia", "ff00ff", "gainsboro", "dcdcdc", "ghostwhite", "f8f8ff", "gold", "ffd700",
                "goldenrod", "daa520", "gray", "808080", "grey", "808080", "green", "008000",
                "greenyellow", "adff2f", "honeydew", "f0fff0", "hotpink", "ff69b4", "indianred", "cd5c5c",
                "indigo", "4b0082", "ivory", "fffff0", "khaki", "f0e68c", "lavender", "e6e6fa",
                "lavenderblush", "fff0f5", "lawngreen", "7cfc00", "lemonchiffon", "fffacd", "lightblue", "add8e6",
                "lightcoral", "f08080", "lightcyan", "e0ffff", "lightgoldenrodyellow", "fafad2", "lightgray", "d3d3d3",
                "lightgreen", "90ee90", "lightgrey", "d3d3d3", "lightpink", "ffb6c1", "lightsalmon", "ffa07a",
                "lightseagreen", "20b2aa", "lightskyblue", "87cefa", "lightslategray", "778899", "lightslategrey", "778899",
                "lightsteelblue", "b0c4de", "lightyellow", "ffffe0", "lime", "00ff00", "limegreen", "32cd32",
                "linen", "faf0e6", "magenta", "ff00ff", "maroon", "800000", "mediumaquamarine", "66cdaa",
                "mediumblue", "0000cd", "mediumorchid", "ba55d3", "mediumpurple", "9370db", "mediumseagreen", "3cb371",
                "mediumslateblue", "7b68ee", "mediumspringgreen", "00fa9a", "mediumturquoise", "48d1cc", "mediumvioletred", "c71585",
                "midnightblue", "191970", "mintcream", "f5fffa", "mistyrose", "ffe4e1", "moccasin", "ffe4b5",
                "navajowhite", "ffdead", "navy", "000080", "oldlace", "fdf5e6", "olive", "808000",
                "olivedrab", "6b8e23", "orange", "ffa500", "orangered", "ff4500", "orchid", "da70d6",
                "palegoldenrod", "eee8aa", "palegreen", "98fb98", "paleturquoise", "afeeee", "palevioletred", "db7093",
                "papayawhip", "ffefd5", "peachpuff", "ffdab9", "peru", "cd853f", "pink", "ffc0cb",
                "plum", "dda0dd", "powderblue", "b0e0e6", "purple", "800080", "red", "ff0000",
                "rosybrown", "bc8f8f", "royalblue", "4169e1", "saddlebrown", "8b4513", "salmon", "fa8072",
                "sandybrown", "f4a460", "seagreen", "2e8b57", "seashell", "fff5ee", "sienna", "a0522d",
                "silver", "c0c0c0", "skyblue", "87ceeb", "slateblue", "6a5acd", "slategray", "708090",
                "slategrey", "708090", "snow", "fffafa", "springgreen", "00ff7f", "steelblue", "4682b4",
                "tan", "d2b48c", "teal", "008080", "thistle", "d8bfd8", "tomato", "ff6347",
                "turquoise", "40e0d0", "violet", "ee82ee", "wheat", "f5deb3", "white", "ffffff",
                "whitesmoke", "f5f5f5", "yellow", "ffff00", "yellowgreen", "9acd32",
                "rebeccapurple", "663399"
        };
        for (int i = 0; i < table.length; i += 2)
            names.put(table[i], (Integer.parseUnsignedInt(table[i + 1], 16) << 8) | 0xFF);
        names.put("transparent", 0);
        NAMES = Collections.unmodifiableMap(names);
    }

    private SVGColors() {
    }

    // The packed color, INVALID or CURRENT_COLOR
    static long parse(String text) {
        if (text == null)
            return INVALID;
        String value = text.trim();
        if (value.isEmpty())
            return INVALID;
        if (value.charAt(0) == '#')
            return hexadecimal(value);
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("currentcolor"))
            return CURRENT_COLOR;
        Integer named = NAMES.get(lower);
        if (named != null)
            return named & 0xFFFFFFFFL;
        if (lower.startsWith("rgb"))
            return function(lower, lower.startsWith("rgba") ? 4 : 3, false);
        if (lower.startsWith("hsl"))
            return function(lower, lower.startsWith("hsla") ? 4 : 3, true);
        return INVALID;
    }

    private static long hexadecimal(String value) {
        int digits = value.length() - 1;
        if (digits != 3 && digits != 4 && digits != 6 && digits != 8)
            return INVALID;
        int[] nibbles = new int[digits];
        for (int i = 0; i < digits; i++) {
            nibbles[i] = Character.digit(value.charAt(i + 1), 16);
            if (nibbles[i] < 0)
                return INVALID;
        }
        if (digits <= 4) {
            int a = digits == 4 ? nibbles[3] * 17 : 255;
            return pack(nibbles[0] * 17, nibbles[1] * 17, nibbles[2] * 17, a);
        }
        int a = digits == 8 ? nibbles[6] * 16 + nibbles[7] : 255;
        return pack(nibbles[0] * 16 + nibbles[1], nibbles[2] * 16 + nibbles[3], nibbles[4] * 16 + nibbles[5], a);
    }

    // rgb(), rgba(), hsl(), hsla(): the name is followed by "(" and 3 values, then an alpha after a comma or "/"
    private static long function(String lower, int nameLength, boolean hsl) {
        SVGScanner scanner = new SVGScanner(lower);
        scanner.position(nameLength);
        scanner.skipWhitespace();
        if (scanner.peek() != '(')
            return INVALID;
        scanner.next();
        scanner.skipWhitespace();

        float[] channels = new float[3];
        boolean[] percent = new boolean[3];
        for (int i = 0; i < 3; i++) {
            if (i > 0)
                scanner.skipCommaWhitespace();
            channels[i] = scanner.number();
            if (Float.isNaN(channels[i]))
                return INVALID;
            if (scanner.peek() == '%') {
                scanner.next();
                percent[i] = true;
            } else if (hsl && i == 0) {
                // Hue with an angle unit (degrees when none, or "deg")
                if (scanner.consumeWord("grad")) {
                    channels[0] = channels[0] * 0.9f;
                } else if (scanner.consumeWord("rad")) {
                    channels[0] = (float) Math.toDegrees(channels[0]);
                } else if (scanner.consumeWord("turn")) {
                    channels[0] = channels[0] * 360f;
                } else {
                    scanner.consumeWord("deg");
                }
            }
        }

        float alpha = 1;
        scanner.skipWhitespace();
        if (scanner.peek() == ',' || scanner.peek() == '/') {
            scanner.next();
            scanner.skipWhitespace();
            alpha = scanner.number();
            if (Float.isNaN(alpha))
                return INVALID;
            if (scanner.peek() == '%') {
                scanner.next();
                alpha /= 100f;
            }
        }
        scanner.skipWhitespace();
        if (scanner.peek() != ')')
            return INVALID;
        scanner.next();
        scanner.skipWhitespace();
        if (!scanner.atEnd())
            return INVALID;

        int a = toByte(clamp01(alpha));
        if (!hsl) {
            int[] rgb = new int[3];
            for (int i = 0; i < 3; i++) {
                float channel = percent[i] ? channels[i] / 100f : channels[i] / 255f;
                rgb[i] = toByte(clamp01(channel));
            }
            return pack(rgb[0], rgb[1], rgb[2], a);
        }
        if (!percent[1] || !percent[2])
            return INVALID;
        float hue = ((channels[0] % 360f) + 360f) % 360f / 360f;
        float saturation = clamp01(channels[1] / 100f);
        float lightness = clamp01(channels[2] / 100f);
        float m2 = lightness <= 0.5f ? lightness * (saturation + 1) : lightness + saturation - lightness * saturation;
        float m1 = lightness * 2 - m2;
        return pack(toByte(hueToRgb(m1, m2, hue + 1f / 3f)), toByte(hueToRgb(m1, m2, hue)),
                toByte(hueToRgb(m1, m2, hue - 1f / 3f)), a);
    }

    // The algorithm of CSS Color 3
    private static float hueToRgb(float m1, float m2, float h) {
        if (h < 0)
            h += 1;
        if (h > 1)
            h -= 1;
        if (h * 6 < 1)
            return m1 + (m2 - m1) * h * 6;
        if (h * 2 < 1)
            return m2;
        if (h * 3 < 2)
            return m1 + (m2 - m1) * (2f / 3f - h) * 6;
        return m1;
    }

    private static float clamp01(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private static int toByte(float value) {
        return Math.round(value * 255f);
    }

    static long pack(int r, int g, int b, int a) {
        return (((long) r << 24) | ((long) g << 16) | ((long) b << 8) | a) & 0xFFFFFFFFL;
    }
}
