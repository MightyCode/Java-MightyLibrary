package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.GameTimeTestAccess;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import org.joml.Vector2f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The camera that follows drawn between two ticks: the target as drawn plus the gap moved by the fraction of the
 * tick; stuck = exactly the target drawn, the bounds kept, a snap or a new target without trail, the position kept
 * by the camera that of the tick, nothing without interpolation.
 */
@ExtendWith(BareEngineExtension.class)
class FollowCamera2DInterpolationTest {
    private static final float EPSILON = 1e-4f;

    private final AtomicLong now = new AtomicLong();
    private GameTime time;
    private long tickNanos;
    private Camera2D camera;
    // The point of the tick and the one drawn
    private final Vector2f point = new Vector2f(15f, 8.4375f);
    private final Vector2f drawnPoint = new Vector2f(15f, 8.4375f);
    private final ICameraTarget2D target = new ICameraTarget2D() {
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
    void setUp() throws ReflectiveOperationException {
        time = Engine.current().time();
        GameTimeTestAccess.setClock(time, now::get);
        tickNanos = Math.round(time.fixedDeltaTime() * 1e9);
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
        camera.setPixelSnap(EPixelSnap.OFF);
    }

    @AfterEach
    void tearDown() {
        MainUtilsAccess.time().endFrame(time);
        GameTimeTestAccess.setClock(time, System::nanoTime);
    }

    private void tick(FollowCamera2DComponent follow) {
        now.addAndGet(tickNanos);
        MainUtilsAccess.time().tick(time);
        follow.follow(time.fixedDeltaTime());
    }

    // A frame drawn at this fraction of the tick: the views prepare their cameras
    private void frame(float fraction) {
        now.addAndGet(Math.round(tickNanos * fraction));
        MainUtilsAccess.time().beginFrame(time, true);
        camera.prepareFrame();
    }

    private Vector2f drawn() {
        return camera.getDrawnViewCenter(new Vector2f());
    }

    private static void assertVector(float x, float y, Vector2f actual) {
        assertEquals(x, actual.x, EPSILON, "x of " + actual);
        assertEquals(y, actual.y, EPSILON, "y of " + actual);
    }

    @Test
    void stuckToItsTargetTheCameraIsExactlyOnTheTargetDrawn() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        point.set(20f, 10f);
        tick(follow);
        drawnPoint.set(18f, 9.5f);
        frame(0.5f);
        assertTrue(camera.isDrawnPosition());
        assertVector(18f, 9.5f, drawn());
        assertVector(20f, 10f, camera.getViewCenter(new Vector2f()));
        assertVector(18f, 9.5f, camera.screenToWorld(240, 135, new Vector2f()));
        follow.unload();
    }

    // Smoothed: the gap between the center shown and the target moves from the last tick to this one
    @Test
    void theGapToTheTargetIsDrawnBetweenTwoTicks() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.2f)
                .snapToTarget();
        point.set(20f, 8.4375f);
        tick(follow);
        float gap1 = follow.getShownCenter(new Vector2f()).x - point.x;
        point.set(21f, 8.4375f);
        tick(follow);
        float gap2 = follow.getShownCenter(new Vector2f()).x - point.x;
        assertNotEquals(gap1, gap2, EPSILON);

        drawnPoint.set(20.25f, 8.4375f);
        frame(0.25f);
        assertEquals(20.25f + gap1 + (gap2 - gap1) * 0.25f, drawn().x, EPSILON);
        follow.unload();
    }

    @Test
    void theBoundsAreKeptBetweenTwoTicks() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target)
                .setBounds(0, 0, 40, 16.875f).snapToTarget();
        point.set(24f, 8.4375f);
        tick(follow);
        drawnPoint.set(30f, 8.4375f);
        frame(0.5f);
        assertVector(25f, 8.4375f, drawn());
        follow.unload();
    }

    // A snap or a new target: drawn at once, never from the gap of the tick before
    @Test
    void aSnapOrANewTargetIsDrawnWithoutTrail() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).setSmoothing(0.5f)
                .snapToTarget();
        point.set(25f, 8.4375f);
        tick(follow);
        point.set(5f, 8.4375f);
        drawnPoint.set(5f, 8.4375f);
        follow.snapToTarget();
        frame(0.5f);
        assertVector(5f, 8.4375f, drawn());

        Vector2f other = new Vector2f(40f, 8.4375f);
        follow.setTarget(other);
        frame(0.1f);
        assertFalse(camera.isDrawnPosition(), "the new target waits for its tick: the view of the tick");
        tick(follow);
        Vector2f shown = follow.getShownCenter(new Vector2f());
        frame(0.5f);
        assertVector(shown.x, shown.y, drawn());
        follow.unload();
    }

    @Test
    void withoutInterpolationTheViewIsThatOfTheTick() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(target).snapToTarget();
        point.set(20f, 10f);
        tick(follow);
        drawnPoint.set(18f, 9.5f);
        MainUtilsAccess.time().beginFrame(time, false);
        camera.prepareFrame();
        assertFalse(camera.isDrawnPosition());
        assertVector(20f, 10f, drawn());

        follow.unload();
        assertNull(camera.getFrameHook(), "unloaded: the camera is no longer placed");
    }
}
