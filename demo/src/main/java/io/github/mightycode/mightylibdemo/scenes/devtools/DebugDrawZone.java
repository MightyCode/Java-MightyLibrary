package io.github.mightycode.mightylibdemo.scenes.devtools;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDrawHandle;
import io.github.mightycode.mightylib.graphics.debug.DebugLifetimes;
import io.github.mightycode.mightylib.graphics.debug.EDebugSpace;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

/**
 * The zone "debugdraw" of DevTools2D: the debug drawings of the view (IView.debugDraw), each lifetime: a point that
 * moves around the center of the zone, its cross and its arrow redrawn at each frame (one frame), its trail kept 3
 * seconds of game time, a line to it while Space is held (while true), a circle for 120 frames (C), a rectangle until
 * removed (R again), and texts on the screen. The world drawings follow the camera, the screen ones stay.
 */
public final class DebugDrawZone {
    /** Held: draws a line. */
    public static final int LINE = GLFW_KEY_SPACE;
    /** Draws a circle for 120 frames. */
    public static final int CIRCLE = GLFW_KEY_C;
    /** Adds a rectangle, kept until removed. */
    public static final int RECTANGLE = GLFW_KEY_R;
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f YELLOW = new Color4f(1f, 0.85f, 0.1f, 1f);
    private static final Color4f RED = new Color4f(1f, 0.25f, 0.2f, 1f);
    private static final Color4f GREEN = new Color4f(0.3f, 1f, 0.4f, 1f);
    private static final Color4f BLUE = new Color4f(0.4f, 0.6f, 1f, 1f);
    private static final Color4f SCREEN_TEXT = new Color4f(0.1f, 0.35f, 0.15f, 1f);
    private static final float SCREEN_TEXT_SIZE = 14f;
    private static final List<Vector2f> STAR = List.of(new Vector2f(0, -60), new Vector2f(18, -18),
            new Vector2f(60, -10), new Vector2f(25, 15), new Vector2f(35, 60), new Vector2f(0, 35),
            new Vector2f(-35, 60), new Vector2f(-25, 15), new Vector2f(-60, -10), new Vector2f(-18, -18));

    private final Scene scene;
    private final DemoZoneArea area;

    private float time;
    private float trailTimer;
    private final Vector2f point = new Vector2f();
    private final Vector2f previous = new Vector2f();
    private DebugDrawHandle rectangle = DebugDrawHandle.NONE;

    // The star around the center (copied by the drawing: the same points reused each frame)
    private final List<Vector2f> star = List.of(new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f(),
            new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f(), new Vector2f());

    /** Built in the init of the scene; rect = {left, top, width, height} in units of the world. */
    public DebugDrawZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.area = new DemoZoneArea(rect);
    }

    /** Creates the background and the text: launch of the scene. */
    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18).setText("Lifetimes: cross, arrow and star one frame;"
                + " blue trail 3 seconds; green line while Space is held; red circle 120 frames (C); green rectangle"
                + " until removed (R)");
        computePoint(0f, previous);
    }

    // The point on its curve around the center of the zone
    private void computePoint(float at, Vector2f into) {
        into.set(area.centerX() + (float) Math.sin(at * 1.3) * (area.width() / 2 - 50),
                area.centerY() + (float) Math.sin(at * 2.1) * (area.height() / 2 - 40));
    }

    /** Asks the drawings of this frame, reads Space, C and R. */
    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        time += GameTime.DeltaTime();
        computePoint(time, point);
        DebugDraw2D debug = scene.debugDraw();
        float centerX = area.centerX();
        float centerY = area.centerY();

        // One frame (the default): asked again at each frame, it follows the point
        debug.cross(point.x, point.y, 24, WHITE);
        debug.arrow(EDebugSpace.WORLD, centerX, centerY, point.x, point.y, YELLOW, 2, DebugLifetimes.oneFrame());

        // The trail: a segment every 50 ms, kept 3 seconds of game time
        trailTimer -= GameTime.DeltaTime();
        if (trailTimer <= 0) {
            trailTimer = 0.05f;
            debug.line(EDebugSpace.WORLD, previous.x, previous.y, point.x, point.y, BLUE, 3,
                    DebugLifetimes.seconds(3f));
            previous.set(point);
        }

        // While Space is held
        if (keyboard.keyPressed(LINE))
            debug.line(EDebugSpace.WORLD, centerX, centerY, point.x, point.y, GREEN, 4,
                    DebugLifetimes.whileTrue(() -> keyboard.getKeyState(LINE)));

        // 120 frames
        if (keyboard.keyPressed(CIRCLE))
            debug.circle(EDebugSpace.WORLD, point.x, point.y, 40, RED, 2, DebugLifetimes.frames(120));

        // Until removed: R puts it, R again removes it
        if (keyboard.keyPressed(RECTANGLE)) {
            if (rectangle == DebugDrawHandle.NONE || rectangle.isRemoved()) {
                rectangle = debug.rect(EDebugSpace.WORLD, point.x - 50, point.y - 30, 100, 60, GREEN, 2,
                        DebugLifetimes.untilRemoved());
            } else {
                rectangle.remove();
                rectangle = DebugDrawHandle.NONE;
            }
        }

        // A star at the center of the zone, closed polyline
        for (int i = 0; i < STAR.size(); ++i)
            star.get(i).set(STAR.get(i)).add(centerX, centerY);
        debug.polyline(EDebugSpace.WORLD, star, true, YELLOW, 1, DebugLifetimes.oneFrame());

        // On the screen, small, at the bottom left: they stay where they are whatever the camera
        float bottom = scene.context().getWindow().getInfo().getVirtualSizeRef().y - 8f;
        debug.text(EDebugSpace.SCREEN, 8, bottom - 2.6f * SCREEN_TEXT_SIZE, debug.size() + " debug drawings alive",
                SCREEN_TEXT, SCREEN_TEXT_SIZE, DebugLifetimes.oneFrame());
        debug.text(EDebugSpace.SCREEN, 8, bottom - 1.3f * SCREEN_TEXT_SIZE, "(a debug text on the screen: it stays"
                + " whatever the camera)", SCREEN_TEXT, SCREEN_TEXT_SIZE, DebugLifetimes.oneFrame());
    }

    /** Draws the zone, in the world. */
    public void display() {
        area.display();
    }

    /** Frees what the launch created; the drawings end with the view. */
    public void unload() {
        area.unload();
    }
}
