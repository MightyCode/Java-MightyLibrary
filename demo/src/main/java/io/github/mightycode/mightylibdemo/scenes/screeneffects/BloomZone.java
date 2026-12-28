package io.github.mightycode.mightylibdemo.scenes.screeneffects;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.BloomEffect2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Shape2DRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.*;

/**
 * The bloom in the dark: signs of pure colors, a ramp of greys that glows from the threshold on, lone bright pixels,
 * a lamp that moves over dull blocks, bright enough to glow under it, and shapes that glow by themselves whatever the
 * threshold (Material.setGlow), a stronger glow for the small ones. Its keys change the parameters.
 */
public final class BloomZone {
    public static final int THRESHOLD_UP = GLFW_KEY_T;
    public static final int THRESHOLD_DOWN = GLFW_KEY_G;
    public static final int STRENGTH_UP = GLFW_KEY_Y;
    public static final int STRENGTH_DOWN = GLFW_KEY_H;
    public static final int SPREAD_UP = GLFW_KEY_U;
    public static final int SPREAD_DOWN = GLFW_KEY_J;

    private static final Color4f NIGHT = new Color4f(0.05f, 0.05f, 0.09f, 1f);
    // Below the threshold at any usual setting: the texts do not glow
    private static final Color4f INK = new Color4f(0.55f, 0.55f, 0.6f, 1f);
    private static final Color4f DULL = new Color4f(0.5f, 0.45f, 0.4f, 1f);
    private static final Color4f GEM = new Color4f(0.2f, 0.55f, 0.7f, 1f);
    private static final Color4f[] SIGNS = {new Color4f(1f, 0f, 0f, 1f), new Color4f(0f, 1f, 0f, 1f),
            new Color4f(0.1f, 0.3f, 1f, 1f), new Color4f(1f, 0.8f, 0.1f, 1f), new Color4f(1f, 1f, 1f, 1f)};
    private static final int GREYS = 11;
    private static final int PIXELS = 14;
    private static final int BLOCKS = 9;

    private final float x;
    private final float y;
    private final float width;
    private final float height;
    private final List<Shape2DRenderer> shapes = new ArrayList<>();
    private final List<Text> texts = new ArrayList<>();
    private BloomEffect2D bloom;
    private Text values;
    private PointLight2D lamp;
    private float time;

    /** rect = {left, top, width, height} in units of the world. */
    public BloomZone(float[] rect) {
        x = rect[0];
        y = rect[1];
        width = rect[2];
        height = rect[3];
    }

    public void launch(BloomEffect2D bloom, Lighting2D lighting) {
        this.bloom = bloom;
        rectangle(x, y, width, height, NIGHT);
        values = text(20, 14);

        text(20, 52).setText("Signs of a pure color glow as a white does");
        for (int i = 0; i < SIGNS.length; ++i)
            sign(x + 30 + i * 172, y + 90, SIGNS[i]);

        text(20, 200).setText("Greys: those above the threshold glow");
        for (int i = 0; i < GREYS; ++i) {
            float grey = 0.5f + 0.05f * i;
            rectangle(x + 30 + i * 78, y + 232, 40, 40, new Color4f(grey, grey, grey, 1f));
            text(30 + i * 78, 278).setText(String.format(Locale.ROOT, "%.2f", grey));
        }

        text(20, 316).setText("Lone pixels");
        for (int i = 0; i < PIXELS; ++i)
            rectangle(x + 40 + i * 62, y + 350 + 14 * (i % 3), 2, 2, SIGNS[i % SIGNS.length]);

        text(20, 396).setText("Dull blocks, brought above the threshold by the light of a lamp");
        for (int i = 0; i < BLOCKS; ++i)
            rectangle(x + 30 + i * 95, y + 436, 70, 44, DULL);
        lamp = new PointLight2D(260, 80);
        lamp.setColor(new Color4f(1f, 0.85f, 0.6f, 1f)).setIntensity(3f);
        lighting.add(lamp);
        moveLamp();

        text(20, 512).setText("Shapes that glow by themselves, the last one without: only them at a threshold of 1");
        oval(70, 570, 8, 8, 12f);
        oval(200, 570, 24, 24, 4f);
        oval(370, 570, 120, 24, 3f);
        oval(560, 570, 40, 64, 1.5f);
        oval(740, 570, 40, 64, 0f);
    }

    // Centered there in the zone, in a color below any threshold
    private void oval(float dx, float dy, float sizeX, float sizeY, float glow) {
        EllipseRenderer oval = new EllipseRenderer();
        oval.setColorMode(GEM);
        oval.setSizePix(sizeX, sizeY);
        oval.setPosition(new Vector2f(x + dx, y + dy));
        oval.setGlow(glow);
        shapes.add(oval);
    }

    // The outline of a rectangle
    private void sign(float left, float top, Color4f color) {
        rectangle(left, top, 130, 6, color);
        rectangle(left, top + 74, 130, 6, color);
        rectangle(left, top, 6, 80, color);
        rectangle(left + 124, top, 6, 80, color);
        rectangle(left + 30, top + 37, 70, 6, color);
    }

    private void rectangle(float left, float top, float sizeX, float sizeY, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(sizeX, sizeY);
        rectangle.setPosition(new Vector2f(left, top));
        shapes.add(rectangle);
    }

    private Text text(float dx, float dy) {
        Text text = new Text();
        text.setFontSize(18).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left).setColor(INK)
                .setPosition(new Vector2f(x + dx, y + dy)).setText(" ");
        texts.add(text);
        return text;
    }

    private void moveLamp() {
        lamp.setPosition(x + width / 2 + (width / 2 - 80) * (float) Math.sin(time * 0.7), y + 458);
    }

    public void update(float seconds, KeyboardManager keyboard) {
        time += seconds;
        moveLamp();
        // Set by a key alone: a value held by the command tweak, written back here, would become the one of the game
        int threshold = Step(keyboard, THRESHOLD_UP, THRESHOLD_DOWN);
        if (threshold != 0)
            bloom.setThreshold(bloom.getThreshold() + 0.05f * threshold);
        int strength = Step(keyboard, STRENGTH_UP, STRENGTH_DOWN);
        if (strength != 0)
            bloom.setStrength(bloom.getStrength() + 0.25f * strength);
        int spread = Step(keyboard, SPREAD_UP, SPREAD_DOWN);
        if (spread != 0)
            bloom.setSpread(bloom.getSpread() + 0.5f * spread);
    }

    private static int Step(KeyboardManager keyboard, int up, int down) {
        return (keyboard.keyPressed(up) ? 1 : 0) - (keyboard.keyPressed(down) ? 1 : 0);
    }

    /** Writes the values of the bloom; called a few times per second. */
    public void refresh() {
        values.setText(String.format(Locale.ROOT, "threshold %.2f   knee %.2f   strength %.2f   spread %.2f%s",
                bloom.getThreshold(), bloom.getKnee(), bloom.getStrength(), bloom.getSpread(),
                bloom.isEnabled() ? "" : "   (off)"));
    }

    public void display() {
        for (Shape2DRenderer shape : shapes)
            shape.display();
        for (Text text : texts)
            text.display();
    }

    // Also for a zone not launched yet: the launch of the scene failed
    public void unload() {
        for (Shape2DRenderer shape : shapes)
            shape.unload();
        shapes.clear();
        for (Text text : texts)
            text.unload();
        texts.clear();
    }
}
