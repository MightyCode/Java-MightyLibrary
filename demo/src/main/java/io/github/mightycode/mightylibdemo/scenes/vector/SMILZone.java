package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_V;

/**
 * SVG files that animate themselves (SMIL), each renderer playing its animations: a spinner that turns and changes
 * color, a heart that pulses with an easing under a halo, three dots lit one after the other (a chain of begins), a
 * ship that follows its track and turns with it while a star blinks, an alarm that waits for the game (B begins it);
 * under them, seven real files of svg-spinners (MIT: a ring, dots fading in a chain, bars turning by steps, then four
 * that animate their geometry: a disc that grows from nothing, dots that bounce, dots that shrink, a ring whose dash
 * grows), then the files of the demo that animate their geometry and their gradients: dots that bounce (cy), rings that grow from nothing (r, stroke
 * width), a ring whose dash grows (stroke-dasharray), a shape that changes (d and points morphed), a gradient that
 * turns while its colors change. The heart also swings by a handle of the game, over its animated scale. P pauses or
 * plays them all, V changes their speed.
 */
public final class SMILZone {
    public static final int PAUSE_KEY = GLFW_KEY_P;
    public static final int SPEED_KEY = GLFW_KEY_V;
    public static final int BEGIN_KEY = GLFW_KEY_B;
    private static final float[] SPEEDS = {1f, 0.25f, 2f};
    // The swing of the heart by its handle, in radians
    private static final float SWING = 0.35f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> files = new ArrayList<>();
    private SVGRenderer pulse;
    private SVGRenderer alarm;
    private Text stateText;
    private int speed;
    private boolean paused;
    private float time;

    // rect = {left, top, width, height} in units of the world
    public SMILZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("SVG animations of the file (SMIL), played by each renderer");
        stateText = area.text(DemoZoneArea.MARGIN, 280, 18);

        add("smil-spinner", 20, 70, 128, 128);
        pulse = add("smil-pulse", 175, 70, 128, 128);
        add("smil-dots", 330, 102, 128, 64);
        add("smil-orbit", 485, 70, 128, 128);
        alarm = add("smil-alarm", 640, 70, 128, 128);
        add("spinners-90-ring-with-bg", 20, 210, 56, 56);
        add("spinners-3-dots-fade", 86, 210, 56, 56);
        add("spinners-bars-rotate-fade", 152, 210, 56, 56);
        add("spinners-pulse", 218, 210, 56, 56);
        add("spinners-3-dots-bounce", 284, 210, 56, 56);
        add("spinners-3-dots-scale", 350, 210, 56, 56);
        add("spinners-ring-resize", 416, 210, 56, 56);
        add("smil-bounce", 490, 208, 60, 60);
        add("smil-rings", 562, 208, 60, 60);
        add("smil-dashes", 634, 208, 60, 60);
        add("smil-morph", 706, 208, 60, 60);
        add("smil-gradient", 778, 208, 60, 60);
        for (SVGRenderer file : files) {
            file.prepare();
            style.add(file);
        }
        showState();
    }

    // A file, its left top corner dx, dy world units from the left top of the zone
    private SVGRenderer add(String name, float dx, float dy, float width, float height) {
        SVGRenderer file = SVGZone.File(name, area.x() + dx, area.y() + dy);
        file.setSize(width, height);
        files.add(file);
        hover.add(file, name);
        return file;
    }

    public void update(float delta, KeyboardManager keyboard) {
        // The handle of the game turns the heart over the scale of its file
        time += delta;
        pulse.element("beat").setRotation(SWING * (float) Math.sin(time * 1.3f));
        if (keyboard.keyPressed(PAUSE_KEY)) {
            paused = !paused;
            for (SVGRenderer file : files) {
                if (paused)
                    file.animation().pause();
                else
                    file.animation().play();
            }
            showState();
        }
        if (keyboard.keyPressed(SPEED_KEY)) {
            speed = (speed + 1) % SPEEDS.length;
            for (SVGRenderer file : files)
                file.animation().setSpeed(SPEEDS[speed]);
            showState();
        }
        if (keyboard.keyPressed(BEGIN_KEY))
            alarm.animation().begin("ring");
    }

    private void showState() {
        stateText.setText((paused ? "Paused" : "Playing") + String.format(Locale.ROOT, ", speed %.2f", SPEEDS[speed])
                + " (P pauses, V changes the speed, B rings the alarm)");
    }

    public void display() {
        area.display();
        for (SVGRenderer file : files)
            file.display();
    }

    public void unload() {
        area.unload();
        for (SVGRenderer file : files)
            file.unload();
        files.clear();
    }

    // For the tests: the spinner, the pulse, the dots, the orbit, the alarm, the seven files of svg-spinners, then
    // the bounce, the rings, the dashes, the morph and the gradient
    public List<SVGRenderer> files() {
        return files;
    }
}
