package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Objects;

/**
 * The torches with shadows of the zones of Lighting2D: a warm point light and its flame drawn unlit, counted for the
 * text of the scene.
 */
public final class Torches {
    private static final Color4f TORCH = new Color4f(1f, 0.75f, 0.45f, 1f);
    private static final Color4f FLAME = new Color4f(1f, 0.85f, 0.5f, 1f);

    private final Lighting2D lighting;
    private final ZoneShapes shapes;
    private int count;

    public Torches(Lighting2D lighting, ZoneShapes shapes) {
        this.lighting = Objects.requireNonNull(lighting, "lighting");
        this.shapes = Objects.requireNonNull(shapes, "shapes");
    }

    /** A torch with shadows at this point of the world, its flame drawn unlit. */
    public void add(float centerX, float centerY) {
        lighting.add(new PointLight2D(220, 220).setColor(TORCH).setIntensity(1.3f).setShadows(true)
                .setPosition(centerX, centerY));
        shapes.rectangle(centerX - 3, centerY - 3, 6, 6, FLAME).setLightReception(ELightReception2D.NONE);
        ++count;
    }

    /** An oval lamp with shadows, as large as it is drawn: its light fades from its edge, its shadows are soft. */
    public void addLamp(float centerX, float centerY, float width, float height) {
        PointLight2D light = new PointLight2D(width + 240, height + 240).setSource(width, height);
        lighting.add(light.setColor(TORCH).setIntensity(1.3f).setShadows(true).setPosition(centerX, centerY));
        shapes.oval(centerX, centerY, width, height, FLAME).setLightReception(ELightReception2D.NONE);
        ++count;
    }

    /** The torches added since the launch of the scene. */
    public int count() {
        return count;
    }
}
