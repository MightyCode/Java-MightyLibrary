package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * The zone receptions of Lighting2D: FULL, AMBIENT and NONE side by side under a light that moves across them.
 */
public final class ReceptionsZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;

    private final float x;
    private final float y;
    private final PointLight2D moving;

    /** The three receptions and the moving light, the top left corner of the zone at (x, y). */
    public ReceptionsZone(Lighting2D lighting, ZoneShapes shapes, float x, float y) {
        this.x = x;
        this.y = y;
        ELightReception2D[] receptions = {ELightReception2D.FULL, ELightReception2D.AMBIENT,
                ELightReception2D.NONE};
        String[] names = {"FULL", "AMBIENT", "NONE (emissive)"};
        for (int i = 0; i < receptions.length; ++i) {
            shapes.rectangle(x + 20 + i * 195, y + 40, 170, 320, new Color4f(0.85f, 0.75f, 0.45f, 1f))
                    .setLightReception(receptions[i]);
            shapes.label(names[i], x + 105 + i * 195, y + 10);
        }
        moving = new PointLight2D(260, 260);
        moving.setIntensity(1.5f).setPosition(x + 300, y + 200);
        lighting.add(moving);
    }

    /** The light at its place after this time since the launch, in seconds. */
    public void update(float time) {
        moving.setPosition(x + 300 + 260 * (float) Math.sin(time * 0.8f), y + 200);
    }
}
