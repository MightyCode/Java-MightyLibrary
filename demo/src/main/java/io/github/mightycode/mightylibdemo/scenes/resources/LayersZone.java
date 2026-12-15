package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import io.github.mightycode.mightylibdemo.resources.LayeredTextureData;
import org.joml.Vector2f;

/**
 * A data read from several files (LayeredTextureData, loader of the demo): the character "hero" made of three layers
 * (resources/layered/hero: body, clothes, hat, drawn over each other). Its fallback (blue stripes) is in the zone of
 * the fallbacks. A layer changed (python tools/generate_layers.py after editing it) is read again by
 * "reload LayeredTextureData hero".
 */
public final class LayersZone {
    private static final float SIZE = 256;
    private static final String HERO = "hero";

    private final DemoZoneArea area;
    private RectangleRenderer hero;

    // rect = {left, top, width, height} in units of the world
    public LayersZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** The batch the layers of the hero are in, loaded with the scene. */
    public static String batch() {
        return "layered";
    }

    public void launch(Resources resources, GLResources glResources) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Layered picture");

        hero = new RectangleRenderer("texture2D");
        hero.setMainTextureChannel(LayeredTexture(resources, glResources, HERO));
        hero.setSizePix(SIZE, SIZE);
        hero.setPosition(new Vector2f(area.x() + DemoZoneArea.MARGIN, area.y() + 70));
        area.text(DemoZoneArea.MARGIN, 70 + SIZE + 12, 20).setText("Layers of hero: body, clothes, hat");
    }

    // The texture of the data (its fallback when the name is unknown), referenced by the renderer that gets it
    static IRenderTextureBindable LayeredTexture(Resources resources, GLResources glResources, String name) {
        return (IRenderTextureBindable) glResources.acquire(
                resources.getResourceOrFallback(LayeredTextureData.class, name), true);
    }

    public void display() {
        area.display();
        hero.display();
    }

    public void unload() {
        area.unload();
        if (hero != null) {
            hero.unload();
            hero = null;
        }
    }
}
