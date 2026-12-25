package io.github.mightycode.mightylib.entities.internal;

import io.github.mightycode.mightylib.scripting.ScriptException;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/** The colors of the scripts: "#rrggbb" in sRGB. */
public final class ScriptColors {
    private ScriptColors() {}

    /**
     * The sRGB color of "#rrggbb" (two hexadecimal digits by channel).
     * @throws ScriptException for another text: "where: ..."
     */
    public static Color4f Color(String text, String where) {
        boolean valid = text != null && text.length() == 7 && text.charAt(0) == '#';
        for (int i = 1; valid && i < 7; ++i)
            valid = Character.digit(text.charAt(i), 16) >= 0;
        if (!valid)
            throw new ScriptException(where + ": \"#rrggbb\" (hexadecimal digits), got \"" + text + "\"");
        return new Color4f(text);
    }

    /** "#rrggbb" of an sRGB color, its channels rounded to 0..255. */
    static String Hex(Color4f color) {
        return String.format("#%02x%02x%02x", Channel(color.x), Channel(color.y), Channel(color.z));
    }

    private static int Channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value * 255f)));
    }
}
