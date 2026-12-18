package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

// The colors of the SVG textures: sRGB transfer functions and the premultiplied tint of an image (no GL)
public final class SVGColors {
    private SVGColors() {}

    /*
     * The tint (RGBA in an int) of a color, sRGB values from 0 to 1, times the opacity, premultiplied (in linear light
     * when linear), so that a premultiplied texture times it is the image faded and tinted
     */
    public static int PremultipliedTint(float red, float green, float blue, float opacity, boolean linear) {
        return (Byte(Premultiplied(red, opacity, linear)) << 24) | (Byte(Premultiplied(green, opacity, linear)) << 16)
                | (Byte(Premultiplied(blue, opacity, linear)) << 8) | Byte(opacity);
    }

    // A channel (sRGB value from 0 to 1) times the opacity, in linear light when linear
    public static float Premultiplied(float channel, float opacity, boolean linear) {
        return linear ? ToSRGB(ToLinear(channel) * opacity) : channel * opacity;
    }

    public static float ToLinear(float c) {
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055) / 1.055, 2.4);
    }

    public static float ToSRGB(float c) {
        c = Math.max(c, 0f);
        return c <= 0.0031308f ? c * 12.92f : (float) (1.055 * Math.pow(c, 1.0 / 2.4) - 0.055);
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }
}
