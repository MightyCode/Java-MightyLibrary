package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.main.WindowInfoTestAccess;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The camera that follows on a surface as fine as the window, 480 x 270 virtual pixels in a window 5 times larger, 16
 * pixels per unit: the view moves by window pixels, evenly between two ticks and two frames; the target never goes back
 * on the screen; the factor and the zoom that change.
 */
@ExtendWith(BareEngineExtension.class)
class FollowCamera2DFineSurfaceTest {
    private static final int FACTOR = 5;
    private static final float PIXELS_PER_UNIT = 16f;
    // Tiles per second
    private static final float SPEED = 9.5f;

    private final AtomicLong now = new AtomicLong();
    private GameTime time;
    private long tickNanos;
    private WindowInfo window;
    private Camera2D camera;
    private final Vector2f point = new Vector2f(15f, 8.4375f);
    private final Vector2f drawnPoint = new Vector2f(point);
    private final ITarget2D target = new ITarget2D() {
        @Override
        public void position(Vector2f out) {
            out.set(point);
        }

        @Override
        public void drawPosition(Vector2f out) {
            out.set(drawnPoint);
        }
    };

    @BeforeEach
    void setUp() {
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, now::get);
        tickNanos = Math.round(time.fixedDeltaTime() * 1e9);
        window = WindowInfoTestAccess.createFine(480, 270, FACTOR);
        camera = new Camera2D(window, new Vector2f());
        camera.setPixelsPerUnit(PIXELS_PER_UNIT);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    // The x of the view in window pixels, which it is on
    private int viewX() {
        float x = -camera.getViewMatrix().m30() * PIXELS_PER_UNIT * FACTOR;
        assertEquals(Math.round(x), x, 0.02f, "a whole window pixel");
        return Math.round(x);
    }

    // Where the view shows a point drawn on its grid, in window pixels
    private int onScreenX(Vector2f world) {
        Vector2f drawn = camera.snapToPixel(new Vector2f(world));
        float x = camera.worldToScreen(drawn.x, drawn.y, new Vector2f()).x * FACTOR;
        assertEquals(Math.round(x), x, 0.05f, "a whole window pixel");
        return Math.round(x);
    }

    private static void toWorldPixel(Vector2f point) {
        point.set(Math.round(point.x * PIXELS_PER_UNIT) / PIXELS_PER_UNIT,
                Math.round(point.y * PIXELS_PER_UNIT) / PIXELS_PER_UNIT);
    }

    // 9.5 tiles per second at 60 ticks: 12.67 window pixels per tick
    @Test
    void theViewMovesByWindowPixelsAtEachTick() {
        assertSteps(12, 13);
        WindowInfoTestAccess.setSurfaceResolution(window, ESurfaceResolution.VIRTUAL);
        assertSteps(10, 15);
    }

    private void assertSteps(int less, int more) {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        int previous = viewX(), first = previous;
        for (int tick = 0; tick < 240; ++tick) {
            point.x += SPEED / 60f;
            follow.follow(1f / 60f);
            int step = viewX() - previous;
            assertTrue(step == less || step == more, "a step of " + step + " at the tick " + tick);
            previous = viewX();
        }
        assertEquals(240 * SPEED / 60f * PIXELS_PER_UNIT * FACTOR, previous - first, FACTOR + 1f);
        follow.unload();
    }

    // 165 frames per second: 4.6 window pixels per frame, where the virtual pixel stops a frame out of 12. Stuck to its
    // target, the target drawn does not move on the screen
    @ParameterizedTest
    @ValueSource(floats = {0f, 0.2f})
    void theViewMovesAtEachFrameAndTheTargetStaysStill(float smoothing) {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(smoothing)
                .snapToTarget();
        float seconds = time.fixedDeltaTime(), startX = point.x;
        long frameNanos = 1_000_000_000L / 165, nextFrame = frameNanos;
        int warmUp = 90, previous = Integer.MIN_VALUE, screen = Integer.MIN_VALUE;
        for (int t = 1; t <= warmUp + 180; ++t) {
            now.set(t * tickNanos);
            MainUtilsAccess.time().tick(time);
            float before = point.x;
            point.x = startX + SPEED * t * seconds;
            follow.follow(seconds);
            for (; nextFrame < (t + 1) * tickNanos; nextFrame += frameNanos) {
                now.set(nextFrame);
                MainUtilsAccess.time().beginFrame(time, true);
                drawnPoint.x = before + (point.x - before) * time.tickFraction();
                camera.prepareFrame();
                int x = viewX(), shown = onScreenX(drawnPoint);
                if (t > warmUp) {
                    int step = x - previous;
                    assertTrue(step == 4 || step == 5, "a step of " + step + " at the tick " + t);
                    assertEquals(screen, shown, 1, "the target on the screen at the tick " + t);
                    if (smoothing == 0f)
                        assertEquals(240 * FACTOR, shown, 1, "the target at the center");
                } else
                    screen = shown;
                previous = x;
            }
        }
        follow.unload();
    }

    // A target on whole pixels of the world, 2 then 3 per tick, smoothed: never back on the screen. At a zoom of 1.5, a
    // pixel of the world is 7.5 window pixels, the target is not on the grid of the view: under a window pixel
    @ParameterizedTest
    @ValueSource(floats = {1f, 1.5f, 2f})
    void aTargetOnTheWorldPixelsNeverGoesBack(float zoom) {
        camera.setZoomLevel(zoom);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.15f)
                .snapToTarget();
        Vector2f exact = new Vector2f(point);
        float back = zoom == 1.5f ? 1f : 0.05f;
        float previous = Float.NEGATIVE_INFINITY;
        for (int tick = 0; tick < 240; ++tick) {
            exact.x += SPEED / 60f;
            point.set(exact);
            toWorldPixel(point);
            follow.follow(1f / 60f);
            float x = camera.worldToScreen(point.x, point.y, new Vector2f()).x * FACTOR;
            assertTrue(x >= previous - back, "back from " + previous + " to " + x + " at the tick " + tick);
            previous = x;
        }
        for (int tick = 0; tick < 120; ++tick)
            follow.follow(1f / 60f);
        assertEquals(new Vector2f(), follow.getPixelGap(new Vector2f()));
        assertEquals(point.x, camera.getViewCenter(new Vector2f()).x, 1e-4f);
        follow.unload();
    }

    // The window resized while the camera is behind its target: the center shown stays near the smoothed one
    @Test
    void theGapIsCountedAgainWhenTheFactorChanges() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.3f)
                .snapToTarget();
        int[] factors = {5, 1, 3, 2, 5};
        Vector2f shown = new Vector2f(), center = new Vector2f();
        for (int tick = 0; tick < 200; ++tick) {
            int factor = factors[tick / 40];
            WindowInfoTestAccess.setSize(window, 480 * factor, 270 * factor);
            point.x += SPEED / 60f;
            follow.follow(1f / 60f);
            follow.getShownCenter(shown);
            follow.getCenter(center);
            assertEquals(center.x, shown.x, 1.01f / PIXELS_PER_UNIT, "a pixel of the world at most, tick " + tick);
            float steps = follow.getPixelGap(new Vector2f()).x;
            assertEquals(follow.getGoal(new Vector2f()).x - shown.x, steps / (PIXELS_PER_UNIT * factor), 1e-4f);
        }
        follow.unload();
    }
}
