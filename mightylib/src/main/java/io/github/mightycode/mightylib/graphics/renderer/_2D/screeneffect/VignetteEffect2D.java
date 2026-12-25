package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * Darkens the image towards its edges: untouched within a radius around its center, mixed to a color (black by
 * default) beyond it, over a soft band. Distances are counted from the center, 1 at the middle of an edge (about
 * 1.41 in a corner): the vignette is an ellipse of the proportions of the image.
 */
public final class VignetteEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "vignette";
    /** Parameter, number from 0 to 2: the distance where the image starts to darken. */
    public static final String RADIUS = "radius";
    /** Parameter, number from 0.001 to 2: the width of the band over which it darkens, beyond the radius. */
    public static final String SOFTNESS = "softness";
    /** Parameter, color: what the edges are mixed to, its alpha how much. */
    public static final String COLOR = "color";

    private final ScreenEffectParameter radius = number(RADIUS, "mlVignetteRadius", 0.7f, 0f, 2f);
    private final ScreenEffectParameter softness = number(SOFTNESS, "mlVignetteSoftness", 0.7f, 0.001f, 2f);
    private final ScreenEffectParameter color = color(COLOR, "mlVignetteColor", new Color4f(0f, 0f, 0f, 1f));

    public VignetteEffect2D() {
        this(NAME);
    }

    public VignetteEffect2D(String name) {
        super(name, EngineResources.SCREEN_VIGNETTE);
    }

    public VignetteEffect2D setRadius(float radius) {
        this.radius.setNumber(radius);
        return this;
    }

    public float getRadius() {
        return radius.getNumber();
    }

    public VignetteEffect2D setSoftness(float softness) {
        this.softness.setNumber(softness);
        return this;
    }

    public float getSoftness() {
        return softness.getNumber();
    }

    /** The color of the edges (sRGB, copied). */
    public VignetteEffect2D setColor(Color4f color) {
        this.color.setColor(color);
        return this;
    }

    /** Writes the color of the edges in out and returns it. */
    public Color4f getColor(Color4f out) {
        return color.getColor(out);
    }
}
