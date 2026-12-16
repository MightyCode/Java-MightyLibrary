package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Rectangles sharing one Material, a color each: the shader and the state are shared, a value of the renderer wins
 * over the one of the material.
 */
public final class ColorsZone {
    private static final Color4f[] COLORS = {new Color4f(0.9f, 0.3f, 0.3f, 1f), new Color4f(0.3f, 0.8f, 0.4f, 1f),
            new Color4f(0.3f, 0.5f, 0.95f, 1f), new Color4f(0.95f, 0.8f, 0.2f, 1f)};

    private final DemoZoneArea area;
    private final List<RectangleRenderer> rectangles = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public ColorsZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("One material, a color each");

        // Retained by each rectangle, freed with the last one
        Material material = new Material("colorShape2D");
        for (int i = 0; i < COLORS.length; ++i) {
            RectangleRenderer rectangle = new RectangleRenderer(material);
            rectangle.setSizePix(80, 30);
            rectangle.setPosition(new Vector2f(area.x() + DemoZoneArea.MARGIN + i * 95, area.y() + 70));
            rectangle.setColorMode(COLORS[i]);
            rectangles.add(rectangle);
        }
        area.text(DemoZoneArea.MARGIN, 115, 20).setText("The color is a value of each renderer");
    }

    public void display() {
        area.display();
        for (RectangleRenderer rectangle : rectangles)
            rectangle.display();
    }

    public void unload() {
        area.unload();
        for (RectangleRenderer rectangle : rectangles)
            rectangle.unload();
        rectangles.clear();
    }
}
