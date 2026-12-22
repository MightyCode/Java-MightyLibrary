package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.TextPlate;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The fixed rectangles and labels of the zones of Lighting2D, drawn first and released together by the scene.
 */
public final class ZoneShapes {
    private final List<RectangleRenderer> rectangles = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private final TextPlate plate = new TextPlate(null);

    /** A rectangle of the world, drawn by display() and released by unload(). */
    public RectangleRenderer rectangle(float x, float y, float width, float height, Color4f color) {
        RectangleRenderer rectangle = rectangleOf(width, height, color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangles.add(rectangle);
        return rectangle;
    }

    /** A label of the world on a white plate, centered on x, its top at y. */
    public Text label(String text, float x, float y) {
        Text label = new Text();
        label.setFontSize(18).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(x, y));
        label.setText(text);
        texts.add(label);
        return label;
    }

    public void display() {
        for (RectangleRenderer rectangle : rectangles)
            rectangle.display();
        for (Text text : texts)
            plate.display(text);
    }

    public void unload() {
        for (RectangleRenderer rectangle : rectangles)
            rectangle.unload();
        for (Text text : texts)
            text.unload();
        plate.unload();
        rectangles.clear();
        texts.clear();
    }

    /** A rectangle kept by nobody here: owned by its sprite (unloaded with its entity) or by its zone. */
    public static RectangleRenderer rectangleOf(float width, float height, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(width, height);
        return rectangle;
    }
}
