package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;

/**
 * The elements of an SVG file changed by the game (SVGRenderer.element: a handle per id, its state for this renderer
 * only): three robots of the same file in three states. The first waves its arm (a rotation around the shoulder driven
 * by a tweening); the second has a green body, a head turned and its eyes looking aside (both copies of the eye by
 * <use> through the id of the eye); the third is faded and its right eye grown (through the id of its <use>). The
 * robot under the mouse is tinted; L shows the alert layer of every robot (display: none in the file).
 */
public final class ElementsZone {
    public static final int ALERT_KEY = GLFW_KEY_L;
    private static final Color4f HOVER_TINT = new Color4f(1f, 0.85f, 0.4f, 1f);
    private static final Color4f GREEN = new Color4f(0.3f, 0.75f, 0.35f, 1f);
    // The shoulder of the arm, in user units of the file
    private static final float SHOULDER_X = 105, SHOULDER_Y = 70;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> robots = new ArrayList<>();
    private final boolean[] tinted = new boolean[3];
    private FloatTweening wave;
    private boolean alert;

    // rect = {left, top, width, height} in units of the world
    public ElementsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("SVG elements: one file, three states");

        for (int i = 0; i < 3; ++i) {
            SVGRenderer robot = SVGZone.File("robot", area.x() + 30 + i * 175, area.y() + 90);
            robot.setSize(150, 175);
            robots.add(robot);
        }

        // Waves: the arm turned around its shoulder
        robots.get(0).element("arm").setPivot(SHOULDER_X, SHOULDER_Y);
        wave = new FloatTweening();
        wave.setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .setTweeningOption(ETweeningOption.LoopMirrored)
                .initTwoValue(0.8f, 0f, (float) -Math.PI * 0.75f);

        // Recolored, the head turned, both eyes (one id, two copies) looking aside
        SVGRenderer second = robots.get(1);
        second.element("body").setFillColor(GREEN);
        second.element("head").setRotation(-0.2f);
        second.element("pupil").setPosition(3, -1);

        // Faded, the right eye grown through the id of its <use>, the antenna lifted
        SVGRenderer third = robots.get(2);
        third.element("robot").setOpacity(0.55f);
        third.element("rightEye").setScale(1.6f);
        third.element("antenna").setPosition(0, -6);

        for (SVGRenderer robot : robots) {
            robot.prepare();
            style.add(robot);
            hover.add(robot, "robot");
        }
    }

    public void update(float delta, KeyboardManager keyboard) {
        wave.update(delta);
        robots.get(0).element("arm").setRotation(wave.value());

        if (keyboard.keyPressed(ALERT_KEY)) {
            alert = !alert;
            for (SVGRenderer robot : robots)
                robot.element("alert").setVisible(alert);
        }

        // The tint set only when the robot under the mouse changes
        for (int i = 0; i < robots.size(); ++i) {
            boolean hovered = hover.isHovered(robots.get(i));
            if (hovered != tinted[i]) {
                tinted[i] = hovered;
                robots.get(i).element("robot").setTint(hovered ? HOVER_TINT : null);
            }
        }
    }

    public void display() {
        area.display();
        for (SVGRenderer robot : robots)
            robot.display();
    }

    public void unload() {
        area.unload();
        for (SVGRenderer robot : robots)
            robot.unload();
        robots.clear();
    }

    // For the tests: the robots of the zone, the alert shown
    public List<SVGRenderer> robots() {
        return robots;
    }

    public boolean isAlertShown() {
        return alert;
    }
}
