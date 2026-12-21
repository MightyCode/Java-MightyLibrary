package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * The zone glow of Lighting2D: a black background, lights whose glow is drawn in the air, and a dark gradient for the
 * dither.
 */
public final class GlowZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;

    private GlowZone() {
    }

    /** The background and its lights, the top left corner of the zone at (x, y). */
    public static void create(Lighting2D lighting, ZoneShapes shapes, float x, float y) {
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0f, 0f, 0f, 1f));
        shapes.rectangle(x + 20, y + 300, 560, 80, new Color4f(0.6f, 0.6f, 0.6f, 1f));
        lighting.add(new PointLight2D(240, 240).setColor(new Color4f(1f, 0.85f, 0.5f, 1f)).setAirIntensity(0.35f)
                .setPosition(x + 150, y + 150));
        lighting.add(new PointLight2D(240, 240).setColor(new Color4f(0.4f, 0.8f, 1f, 1f)).setAirIntensity(0.6f)
                .setPosition(x + 430, y + 150));
        // Dark and wide over the grey band: the steps of its gradient show without the dither
        lighting.add(new PointLight2D(1000, 300).setFalloff(1f).setIntensity(0.15f).setPosition(x + 300, y + 340));
    }
}
