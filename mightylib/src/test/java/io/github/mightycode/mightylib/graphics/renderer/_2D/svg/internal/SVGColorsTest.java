package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The tint of an SVG texture image, premultiplied in gamma or in linear light
class SVGColorsTest {
    private static final float EPSILON = 1e-4f;

    @Test
    void transferFunctionsAreInverse() {
        for (float c = 0f; c <= 1f; c += 0.05f)
            assertEquals(c, SVGColors.ToSRGB(SVGColors.ToLinear(c)), EPSILON);
        assertEquals(0f, SVGColors.ToSRGB(-1f));
        assertEquals(0.5f, SVGColors.ToLinear(0.7354f), 1e-3f);
    }

    @Test
    void premultipliedInGammaAndInLinear() {
        assertEquals(0xFFFFFFFF, SVGColors.PremultipliedTint(1f, 1f, 1f, 1f, false));
        assertEquals(0x80808080, SVGColors.PremultipliedTint(1f, 1f, 1f, 0.5f, false));
        // Half of the light of white: 0.735 in sRGB, the alpha 0.5
        assertEquals(0xBCBCBC80, SVGColors.PremultipliedTint(1f, 1f, 1f, 0.5f, true));
        assertEquals(0x80000080, SVGColors.PremultipliedTint(1f, 0f, 0f, 0.5f, false));
        assertEquals(0f, SVGColors.Premultiplied(0.6f, 0f, true), EPSILON);
    }
}
