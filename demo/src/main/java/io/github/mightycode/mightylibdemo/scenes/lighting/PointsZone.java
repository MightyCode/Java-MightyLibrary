package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * The zone points of Lighting2D: a checker of colors lit by a white light, a strong orange one, a textured pattern and
 * two overlapping colors.
 */
public final class PointsZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;

    private PointsZone() {
    }

    /** The checker and its lights, the top left corner of the zone at (x, y). */
    public static void create(Lighting2D lighting, ZoneShapes shapes, float x, float y) {
        Color4f[] colors = {new Color4f(0.85f, 0.85f, 0.8f, 1f), new Color4f(0.4f, 0.6f, 0.85f, 1f),
                new Color4f(0.8f, 0.45f, 0.4f, 1f), new Color4f(0.5f, 0.75f, 0.45f, 1f)};
        for (int row = 0; row < 8; ++row) {
            for (int column = 0; column < 12; ++column)
                shapes.rectangle(x + column * 50, y + row * 50, 50, 50, colors[(row + column) % colors.length]);
        }

        lighting.add(new PointLight2D(220, 220).setPosition(x + 110, y + 110));
        lighting.add(new PointLight2D(180, 180).setIntensity(2.5f).setColor(new Color4f(1f, 0.6f, 0.2f, 1f))
                .setPosition(x + 300, y + 300));
        lighting.add(new PointLight2D(160, 160).setTexture("hexagon").setFalloff(0f)
                .setPosition(x + 480, y + 110));
        lighting.add(new PointLight2D(200, 200).setColor(new Color4f(1f, 0.2f, 0.2f, 1f))
                .setPosition(x + 440, y + 300));
        lighting.add(new PointLight2D(200, 200).setColor(new Color4f(0.2f, 0.3f, 1f, 1f))
                .setPosition(x + 520, y + 330));
    }
}
