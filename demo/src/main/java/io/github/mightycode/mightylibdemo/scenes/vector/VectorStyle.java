package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_X;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Z;

/**
 * The two switches of the whole scene Vector2D: the unit of the strokes (world units or pixels of the screen) of the
 * shapes the zones register with their two widths, and the anti-aliasing of every registered shape and SVG file. Its
 * state is a fixed line at the top left of the screen. It only holds the renderers: their zones unload them.
 */
public final class VectorStyle {
    // Physical keys (GLFW names the positions of a QWERTY keyboard): the letters X and W of an AZERTY keyboard
    public static final int STROKE_UNIT_KEY = GLFW_KEY_X;
    public static final int ANTIALIASING_KEY = GLFW_KEY_Z;

    // The colors shared by the zones
    public static final Color4f FILL = new Color4f(0.25f, 0.55f, 0.9f, 1f);
    public static final Color4f STROKE = new Color4f(0.95f, 0.85f, 0.3f, 1f);
    public static final Color4f HALF_STROKE = new Color4f(0.95f, 0.3f, 0.3f, 0.6f);
    public static final Color4f NONE = new Color4f(0f, 0f, 0f, 0f);

    // A shape and the width of its stroke in world units and in pixels of the screen (null: its stroke is its own);
    // the anti-aliasing it was given, back when the switch is on again
    private static final class Entry {
        private final VectorShape2DRenderer shape;
        private final float[] widths;
        private final boolean antialiasing;

        private Entry(VectorShape2DRenderer shape, float[] widths) {
            this.shape = shape;
            this.widths = widths;
            antialiasing = shape.isAntialiasing();
        }
    }

    private final List<Entry> shapes = new ArrayList<>();
    private final List<SVGRenderer> files = new ArrayList<>();
    private boolean screenUnits;
    private boolean antialiasing = true;
    private Text status;
    private RoundedRectangleRenderer statusBackground;

    // The line of the state, on the camera of the screen
    public void launch(Camera2D screen) {
        status = new Text();
        status.setReferenceCamera(screen);
        status.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setColor(new Color4f(1f, 1f, 1f, 1f))
                .setPosition(new Vector2f(10 + VectorHover.PADDING, 10 + VectorHover.PADDING));
        // Readable over the light world and over the dark zones
        statusBackground = VectorHover.Background(screen);
        showStatus();
    }

    /** Registers a shape for the anti-aliasing only: its stroke stays as it is. */
    public <T extends VectorShape2DRenderer> T add(T shape) {
        shapes.add(new Entry(shape, null));
        shape.setAntialiasing(antialiasing && shape.isAntialiasing());
        return shape;
    }

    /** Registers a shape with the width of its stroke in world units and in pixels of the screen, and its color. */
    public <T extends VectorShape2DRenderer> T stroke(T shape, float worldWidth, float pixelWidth, Color4f color) {
        Entry entry = new Entry(shape, new float[]{worldWidth, pixelWidth});
        shapes.add(entry);
        shape.setStrokeColor(color);
        applyStroke(entry);
        shape.setAntialiasing(antialiasing && entry.antialiasing);
        return shape;
    }

    /** Registers a file for the anti-aliasing (the unit of its strokes comes from the file: non-scaling-stroke). */
    public SVGRenderer add(SVGRenderer file) {
        files.add(file);
        file.setAntialiasing(antialiasing);
        return file;
    }

    private void applyStroke(Entry entry) {
        entry.shape.setStrokeUnit(screenUnits ? EStrokeUnit.SCREEN_PIXELS : EStrokeUnit.WORLD);
        entry.shape.setStrokeWidth(screenUnits ? entry.widths[1] : entry.widths[0]);
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(STROKE_UNIT_KEY)) {
            screenUnits = !screenUnits;
            for (Entry entry : shapes) {
                if (entry.widths != null)
                    applyStroke(entry);
            }
            showStatus();
        }

        if (keyboard.keyPressed(ANTIALIASING_KEY)) {
            antialiasing = !antialiasing;
            // A shape drawn with sharp edges on purpose keeps them
            for (Entry entry : shapes)
                entry.shape.setAntialiasing(antialiasing && entry.antialiasing);
            for (SVGRenderer file : files)
                file.setAntialiasing(antialiasing);
            showStatus();
        }
    }

    private void showStatus() {
        status.setText("Strokes: " + (screenUnits ? "screen pixels" : "world units") + ", anti-aliasing: "
                + (antialiasing ? "on" : "off"));
        VectorHover.Around(statusBackground, status);
    }

    // On the screen, over the world
    public void display() {
        statusBackground.display();
        status.display();
    }

    // The renderers are unloaded by their zones
    public void unload() {
        shapes.clear();
        files.clear();
        if (status != null) {
            status.unload();
            statusBackground.unload();
            status = null;
        }
    }

    // For the tests: the state of the two switches
    public boolean screenUnits() {
        return screenUnits;
    }

    public boolean antialiasing() {
        return antialiasing;
    }
}
