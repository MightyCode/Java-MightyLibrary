package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Shape2DRenderer;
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
    private final List<Shape2DRenderer> shapes = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private final TextPlate plate = new TextPlate(null);

    /** A rectangle of the world, drawn by display() and released by unload(). */
    public RectangleRenderer rectangle(float x, float y, float width, float height, Color4f color) {
        RectangleRenderer rectangle = rectangleOf(width, height, color);
        rectangle.setPosition(new Vector2f(x, y));
        shapes.add(rectangle);
        return rectangle;
    }

    /** An oval of the world centered there, drawn by display() and released by unload(). */
    public EllipseRenderer oval(float centerX, float centerY, float width, float height, Color4f color) {
        EllipseRenderer oval = new EllipseRenderer();
        oval.setColorMode(color);
        oval.setSizePix(width, height);
        oval.setPosition(new Vector2f(centerX, centerY));
        shapes.add(oval);
        return oval;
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
        for (Shape2DRenderer shape : shapes)
            shape.display();
        for (Text text : texts)
            plate.display(text);
    }

    public void unload() {
        for (Shape2DRenderer shape : shapes)
            shape.unload();
        for (Text text : texts)
            text.unload();
        plate.unload();
        shapes.clear();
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
