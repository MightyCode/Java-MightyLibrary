package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EGaugeFill;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GaugeRenderer;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;

/**
 * The gauges, all at one value that comes and goes until FREEZE stops it: a bar of color by straight fill, a region of
 * the tileset filled around its center in both ways, and a dark image that takes its colors back from the bottom.
 */
public final class GaugesZone {
    /** Stops the value where it is, or lets it go on. */
    public static final int FREEZE = GLFW_KEY_H;

    // In the tileset, in pixels: the stone (32 x 32) and the ground (64 x 32), whole pixels shown IMAGE_SCALE larger
    private static final float TILESET_WIDTH = 448, TILESET_HEIGHT = 576;
    private static final Vector4f STONE = new Vector4f(128 / TILESET_WIDTH, 160 / TILESET_WIDTH,
            448 / TILESET_HEIGHT, 480 / TILESET_HEIGHT);
    private static final Vector4f GROUND = new Vector4f(192 / TILESET_WIDTH, 256 / TILESET_WIDTH,
            448 / TILESET_HEIGHT, 480 / TILESET_HEIGHT);
    private static final float IMAGE_SCALE = 6;

    private static final Color4f WHITE = new Color4f(1, 1, 1, 1);
    private static final Color4f DARK = new Color4f(0.25f, 0.25f, 0.3f, 1);
    private static final Color4f SHADOW = new Color4f(0, 0, 0, 0.5f);
    private static final Color4f LIFE = new Color4f(0.85f, 0.25f, 0.2f, 1);
    private static final Color4f ENERGY = new Color4f(0.25f, 0.7f, 0.9f, 1);

    private static final float TOP = 170;
    private static final float BAR_LENGTH = 260, BAR_WIDTH = 32;
    // Seconds from empty to full; the value goes past both a little, so that they are seen
    private static final float RISE = 3;
    private static final float PAST = 0.1f;

    private final DemoZoneArea area;
    private final List<GaugeRenderer> gauges = new ArrayList<>();
    private Clock clock;
    private float seconds;

    // rect = {left, top, width, height} in units of the world
    public GaugesZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** time = that of the engine; the texture channel "tileset" loaded. */
    public void launch(GameTime time) {
        area.launch();
        clock = time.game().child();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Gauges");
        area.text(DemoZoneArea.MARGIN, 52, 18).setText("A rectangle cut in two parts by a value, the filled one and the "
                + "rest, each with its color");

        float x = DemoZoneArea.MARGIN;
        title(x, 520, "Bars of color: a straight fill each");
        bar(x, TOP, BAR_LENGTH, BAR_WIDTH, EGaugeFill.LEFT_TO_RIGHT, LIFE);
        bar(x, TOP + 70, BAR_LENGTH, BAR_WIDTH, EGaugeFill.RIGHT_TO_LEFT, ENERGY);
        bar(x + 320, TOP, BAR_WIDTH, 220, EGaugeFill.BOTTOM_TO_TOP, LIFE);
        bar(x + 400, TOP, BAR_WIDTH, 220, EGaugeFill.TOP_TO_BOTTOM, ENERGY);

        x += 580;
        title(x, 520, "CLOCKWISE and COUNTER_CLOCKWISE: a region of an atlas under its shadow");
        image(x, STONE, 32, 32, EGaugeFill.CLOCKWISE).setColors(WHITE, DARK);
        image(x + 260, STONE, 32, 32, EGaugeFill.COUNTER_CLOCKWISE).setColors(WHITE, DARK);

        x += 580;
        title(x, 520, "BOTTOM_TO_TOP: a dark image takes its colors back, a whole pixel of it at a time");
        image(x, GROUND, 64, 32, EGaugeFill.BOTTOM_TO_TOP).setColors(WHITE, DARK).setPixelSnap(EPixelSnap.ON);
    }

    private void title(float x, float width, String text) {
        area.text(x, 100, 18).setMaxWidth(width).setText(text);
    }

    private void bar(float x, float y, float width, float height, EGaugeFill fill, Color4f color) {
        GaugeRenderer gauge = new GaugeRenderer(EngineResources.COLOR_SHAPE_2D);
        gauges.add(gauge);
        gauge.setPosition(area.x() + x, area.y() + y).setSize(width, height).setFill(fill).setColors(color, SHADOW);
    }

    private GaugeRenderer image(float x, Vector4f region, float width, float height, EGaugeFill fill) {
        GaugeRenderer gauge = new GaugeRenderer(EngineResources.TEXTURE_2D);
        gauges.add(gauge);
        gauge.setMainTextureChannel("tileset");
        return gauge.setTextureRegion(region).setPosition(area.x() + x, area.y() + TOP)
                .setSize(width * IMAGE_SCALE, height * IMAGE_SCALE).setFill(fill);
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(FREEZE)) {
            if (clock.isPaused())
                clock.resume();
            else
                clock.pause();
        }
        seconds = (seconds + clock.delta()) % (2 * RISE);
        // Up then down
        float share = 1 - Math.abs(seconds / RISE - 1);
        for (GaugeRenderer gauge : gauges)
            gauge.setValue(share * (1 + 2 * PAST) - PAST);
    }

    public void display() {
        area.display();
        for (GaugeRenderer gauge : gauges)
            gauge.display();
    }

    // Also for a zone not launched yet: the launch of an earlier zone failed
    public void unload() {
        area.unload();
        for (GaugeRenderer gauge : gauges)
            gauge.unload();
        gauges.clear();
    }

    /** Read by the tests: the value shown by every gauge. */
    public float value() {
        return gauges.get(0).getValue();
    }
}
