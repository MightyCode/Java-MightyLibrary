package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.source.IResourceSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * The sources of the resources: the demo declares the classpath source "assets/demo/" (DemoPlugin, files in
 * demo/src/main/resources/assets/demo), above the folder of the game, as a mod would be. From left to right: a texture
 * of the game folder replaced by the demo (same path textures/sources/replaced.png: green stripes, the red ones of the
 * game folder are hidden), a texture only in the demo (blue stripes), added to textures.json by the textures.json of
 * the demo (merged by entry). The batch of the zone (resourceSources) is in the demo source too. Below: the sources
 * that have each file, the highest serving it.
 */
public final class SourcesZone {
    private static final float SIZE = 256;
    private static final String[] FILES = {
            "textures/sources/replaced.png", "textures/sources/onlyDemo.png", "textures/textures.json",
            "batchs/resourceSources.batch"
    };

    private final DemoZoneArea area;
    private final List<RectangleRenderer> squares = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public SourcesZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** The batch the textures of the zone are in, loaded with the scene. */
    public static String batch() {
        return "resourceSources";
    }

    // The textures of the batch are loaded: the sources of the scene's resources
    public void launch(ResourceSources sources) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Sources of the resources");
        square("sourcesReplaced", 0, "Replaced by the demo: green");
        square("sourcesOnlyDemo", 1, "Only in the demo: blue");

        float y = 70 + SIZE + 60;
        for (String file : FILES) {
            area.text(DemoZoneArea.MARGIN, y, 18).setText(file + " : " + layers(sources, file));
            y += 30;
        }
    }

    // The sources that have the file, from the lowest to the highest (the last one serves it)
    private static String layers(ResourceSources sources, String file) {
        List<String> names = new ArrayList<>();
        for (IResourceSource source : sources.layers(file))
            names.add(source.name());

        Optional<IResourceSource> served = sources.resolve(file);
        return names.isEmpty() ? "in no source"
                : String.join(" < ", names) + (served.isPresent() ? ", served by " + served.get().name() : "");
    }

    private void square(String texture, int index, String label) {
        float x = DemoZoneArea.MARGIN + index * (SIZE + 40);
        RectangleRenderer renderer = new RectangleRenderer("texture2D");
        renderer.setMainTextureChannel(texture);
        renderer.setSizePix(SIZE, SIZE);
        renderer.setPosition(new Vector2f(area.x() + x, area.y() + 70));
        squares.add(renderer);

        area.text(x, 70 + SIZE + 12, 20).setText(label);
    }

    public void display() {
        area.display();
        for (RectangleRenderer square : squares)
            square.display();
    }

    public void unload() {
        area.unload();
        for (RectangleRenderer square : squares)
            square.unload();
        squares.clear();
    }
}
