package io.github.mightycode.mightylib.graphics.surface;

import java.util.Locale;

/**
 * What a texture gives when it is read out of 0..1: its picture again (REPEAT), or the color of its border (CLAMP).
 * Field "wrap" of textures.json ("repeat" or "clamp"), that of the quality of the texture when absent.
 */
public enum ETextureWrap {
    REPEAT,
    CLAMP;

    /** The name written in textures.json. */
    public String jsonName() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The value of a name of textures.json, null if unknown. */
    public static ETextureWrap parse(String name) {
        if (name == null)
            return null;

        for (ETextureWrap value : values()) {
            if (value.name().equalsIgnoreCase(name.trim()))
                return value;
        }

        return null;
    }
}
