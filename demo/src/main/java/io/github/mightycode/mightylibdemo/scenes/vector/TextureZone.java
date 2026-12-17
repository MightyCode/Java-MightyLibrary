package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * SVG files drawn into textures next to the same files in vector: a group faded over overlapping shapes (exact in
 * texture, blended twice in vector), a coin, a robot whose arm waves (an image of its own made again at each frame).
 * T switches the right column between texture and vector.
 */
public final class TextureZone {
    public static final int MODE_KEY = GLFW_KEY_T;
    private static final float COLUMN = 345;
    // The shoulder of the arm of the robot, in user units of the file
    private static final float SHOULDER_X = 105, SHOULDER_Y = 70;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> vector = new ArrayList<>();
    private final List<SVGRenderer> textured = new ArrayList<>();
    private Text modeText;
    private FloatTweening wave;
    private ESVGDrawMode mode = ESVGDrawMode.TEXTURE;

    // rect = {left, top, width, height} in units of the world
    public TextureZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22).setText("SVG in vector | the same in texture");
        modeText = area.text(DemoZoneArea.MARGIN, 290, 18);

        // Two columns of 330 units: the files in vector, then their twins
        String[] files = {"layers", "coin", "robot"};
        float[] widths = {120, 90, 100};
        float x = DemoZoneArea.MARGIN;
        for (int i = 0; i < files.length; ++i) {
            // The robot is 150 x 175 in its file
            float height = i == 2 ? widths[i] * 175f / 150f : widths[i];
            vector.add(add(files[i], area.x() + x, widths[i], height, ESVGDrawMode.VECTOR));
            textured.add(add(files[i], area.x() + x + COLUMN, widths[i], height, ESVGDrawMode.TEXTURE));
            x += widths[i] + 10;
        }
        // The arm waves in both: in texture, an image of its own made again at each frame
        for (SVGRenderer robot : new SVGRenderer[]{vector.get(2), textured.get(2)})
            robot.element("arm").setPivot(SHOULDER_X, SHOULDER_Y);
        wave = new FloatTweening();
        wave.setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .setTweeningOption(ETweeningOption.LoopMirrored)
                .initTwoValue(0.8f, 0f, (float) -Math.PI * 0.75f);
        showMode();
    }

    private SVGRenderer add(String name, float x, float width, float height, ESVGDrawMode drawMode) {
        SVGRenderer file = SVGZone.File(name, x, area.y() + 70);
        file.setSize(width, height);
        file.setDrawMode(drawMode);
        file.prepare();
        style.add(file);
        hover.add(file, name + (drawMode == ESVGDrawMode.TEXTURE ? " (texture)" : " (vector)"));
        return file;
    }

    private void showMode() {
        modeText.setText("Right column: " + (mode == ESVGDrawMode.TEXTURE ? "texture" : "vector")
                + " (T switches)");
    }

    public void update(float delta, KeyboardManager keyboard) {
        wave.update(delta);
        vector.get(2).element("arm").setRotation(wave.value());
        textured.get(2).element("arm").setRotation(wave.value());
        if (keyboard.keyPressed(MODE_KEY)) {
            mode = mode == ESVGDrawMode.TEXTURE ? ESVGDrawMode.VECTOR : ESVGDrawMode.TEXTURE;
            for (SVGRenderer file : textured)
                file.setDrawMode(mode);
            showMode();
        }
    }

    public void display() {
        area.display();
        for (SVGRenderer file : vector)
            file.display();
        for (SVGRenderer file : textured)
            file.display();
    }

    public void unload() {
        area.unload();
        for (SVGRenderer file : vector)
            file.unload();
        for (SVGRenderer file : textured)
            file.unload();
        vector.clear();
        textured.clear();
    }

    // For the tests: the files in vector and their twins, in texture unless T switched them
    public List<SVGRenderer> vectorFiles() {
        return vector;
    }

    public List<SVGRenderer> texturedFiles() {
        return textured;
    }
}
