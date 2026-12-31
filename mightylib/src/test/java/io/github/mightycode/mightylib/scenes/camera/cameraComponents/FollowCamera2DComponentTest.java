package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.debug.internal.DebugAccess;
import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.Vector2fTweening;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.utils.math.geometry.ITarget2D;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector4f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A camera that follows a target, without engine: the time of each tick is given to follow
class FollowCamera2DComponentTest {
    private static final float TICK = 1f / 60f;
    private static final float EPSILON = 1e-4f;

    // 480 x 270 virtual pixels at 16 pixels per unit: a view of 30 x 16.875 units
    private Camera2D camera;
    private final Vector2f point = new Vector2f();

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
        point.set(15f, 8.4375f);
    }

    private Camera2D camera() {
        return camera;
    }

    private static Vector2f center(Camera2D camera) {
        return camera.getViewCenter(new Vector2f());
    }

    private static void assertVector(float x, float y, Vector2f actual) {
        assertEquals(x, actual.x, EPSILON, "x of " + actual);
        assertEquals(y, actual.y, EPSILON, "y of " + actual);
    }

    @Test
    void withoutTargetTheCameraStaysWhereItIs() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setSmoothing(0.1f);
        assertNull(follow.getTarget());
        follow.follow(TICK);
        follow.snapToTarget();
        assertVector(15f, 8.4375f, center(camera));

        // A target lost on the way: the camera stops where it is
        point.set(30f, 8.4375f);
        follow.setTarget(point);
        follow.follow(TICK);
        Vector2f stopped = center(camera);
        follow.setTarget((ITarget2D) null);
        for (int i = 0; i < 30; ++i)
            follow.follow(TICK);
        assertVector(stopped.x, stopped.y, center(camera));
    }

    @Test
    void aSmoothingOfZeroSticksToTheTarget() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point);
        point.set(-4f, 100f);
        follow.follow(TICK);
        assertVector(-4f, 100f, center(camera));
    }

    // The offset is added to the point of the target
    @Test
    void theOffsetMovesTheAimedPoint() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setOffset(1f, -2f);
        point.set(10f, 10f);
        follow.follow(TICK);
        assertVector(11f, 8f, center(camera));
        assertVector(11f, 8f, follow.getAim(new Vector2f()));
        assertVector(1f, -2f, follow.getOffset(new Vector2f()));
    }

    // The exponential decay does not depend on the duration of the ticks
    @Test
    void aTickOfTwoDtIsTwoTicksOfDt() throws ReflectiveOperationException {
        Camera2D other = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        other.setPixelsPerUnit(16f);
        FollowCamera2DComponent once = new FollowCamera2DComponent(camera).setTarget(point).setSmoothing(0.15f, 0.4f);
        FollowCamera2DComponent twice = new FollowCamera2DComponent(other).setTarget(point).setSmoothing(0.15f, 0.4f);
        point.set(40f, -12f);

        for (int i = 0; i < 5; ++i) {
            once.follow(2f * TICK);
            twice.follow(TICK);
            twice.follow(TICK);
            Vector2f expected = center(camera);
            assertVector(expected.x, expected.y, center(other));
        }
    }

    // The time set covers 90 % of the gap, on each axis
    @Test
    void theTimeSetCoversNinetyPercentOfTheGap() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setSmoothing(0.3f, 0.6f);
        point.set(25f, 18.4375f);
        for (int i = 0; i < 18; ++i)
            follow.follow(TICK);
        // 0.3 s: 90 % on x, 1 - 10^-0.5 on y
        assertVector(24f, 18.4375f - 10f * (float) Math.pow(10, -0.5), center(camera));
        assertEquals(0.3f, follow.getSmoothingX());
        assertEquals(0.6f, follow.getSmoothingY());
    }

    @Test
    void theSettingsAreChecked() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        assertThrows(IllegalArgumentException.class, () -> follow.setSmoothing(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> follow.setSmoothing(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> follow.setDeadZone(1.5f, 0f));
        assertThrows(IllegalArgumentException.class, () -> follow.setDeadZone(0f, -0.1f));
        assertThrows(NullPointerException.class, () -> new FollowCamera2DComponent(null));
    }

    // Half the view: 15 x 8.4375 units, centered on the view
    @Test
    void theCameraDoesNotMoveWhileTheTargetStaysInTheDeadZone() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setDeadZone(0.5f, 0.5f);
        for (float x : new float[]{15f, 22.4f, 7.6f, 15f}) {
            point.set(x, 8.4375f + 4.2f);
            follow.follow(TICK);
            assertVector(15f, 8.4375f, center(camera));
        }

        // Out of it: the camera keeps the target on its border
        point.set(30f, 0f);
        follow.follow(TICK);
        assertVector(22.5f, 4.21875f, center(camera));
        assertVector(22.5f, 4.21875f, follow.getGoal(new Vector2f()));
        point.set(28f, 2f);
        follow.follow(TICK);
        assertVector(22.5f, 4.21875f, center(camera));
    }

    // A new target is reached smoothly, like any move; snapToTarget jumps
    @Test
    void aChangeOfTargetIsSmoothedUnlessSnapped() {
        Vector2f other = new Vector2f(55f, 8.4375f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setSmoothing(0.2f);
        follow.follow(TICK);
        assertVector(15f, 8.4375f, center(camera));

        follow.setTarget(other);
        follow.follow(TICK);
        float x = center(camera).x;
        assertTrue(x > 15f && x < 25f, "a part of the way only: " + x);

        follow.setTarget(point).snapToTarget();
        assertVector(15f, 8.4375f, center(camera));
        assertVector(15f, 8.4375f, follow.getCenter(new Vector2f()));
        follow.setTarget(other).snapToTarget();
        assertVector(55f, 8.4375f, center(camera));
    }

    // The view keeps its center under a zoom: the follow moves the center, not the corner
    @Test
    void theCenterIsFollowedUnderAZoom() {
        camera.setZoomLevel(2f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setDeadZone(0.5f, 0f);
        point.set(30f, 3f);
        follow.follow(TICK);
        // Half of the dead zone: 15 / 2 / 2 units
        assertVector(30f - 3.75f, 3f, center(camera));
        assertVector(30f - 3.75f - 7.5f, 3f - 4.21875f, camera.getCamPosCopy());
    }

    // A room of 100 x 50 units: the view stays in it at its four edges
    @Test
    void theViewStaysInTheBounds() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                .setBounds(0f, 0f, 100f, 50f);
        assertTrue(follow.hasBounds());
        point.set(-10f, -10f);
        follow.follow(TICK);
        assertVector(15f, 8.4375f, center(camera));
        point.set(200f, 200f);
        follow.follow(TICK);
        assertVector(85f, 50f - 8.4375f, center(camera));
        point.set(50f, 25f);
        follow.follow(TICK);
        assertVector(50f, 25f, center(camera));
        point.set(-3f, 60f);
        follow.follow(TICK);
        assertVector(15f, 50f - 8.4375f, center(camera));

        follow.clearBounds();
        follow.follow(TICK);
        assertVector(-3f, 60f, center(camera));
    }

    // A room smaller than the view on an axis: the camera stays on its center on that axis
    @Test
    void aRoomSmallerThanTheViewIsCentered() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                .setBounds(0f, 0f, 20f, 40f);
        for (float x : new float[]{-50f, 3f, 10f, 70f}) {
            point.set(x, 0f);
            follow.follow(TICK);
            assertVector(10f, 8.4375f, center(camera));
        }
        point.set(0f, 100f);
        follow.follow(TICK);
        assertVector(10f, 40f - 8.4375f, center(camera));
        assertThrows(IllegalArgumentException.class, () -> follow.setBounds(5f, 0f, 4f, 10f));
    }

    // Under a zoom of 2, the view is 15 x 8.4375 units: the bounds keep half of it
    @Test
    void theBoundsFollowTheZoom() {
        camera.setZoomLevel(2f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                .setBounds(0f, 0f, 100f, 50f).setSmoothing(0.2f);
        point.set(-10f, -10f);
        follow.snapToTarget();
        assertVector(7.5f, 4.21875f, center(camera));
        for (int i = 0; i < 30; ++i) {
            follow.follow(TICK);
            assertVector(7.5f, 4.21875f, center(camera));
        }
    }

    // Where the view puts the point on the screen, in virtual pixels
    private static Vector2f onScreen(Camera2D camera, Vector2f world) {
        Vector4f screen = camera.getViewMatrix().transform(new Vector4f(world, 0f, 1f));
        return new Vector2f(screen.x, screen.y).mul(camera.getPixelsPerUnit());
    }

    private static void assertPixel(float value, String what) {
        assertEquals(Math.round(value), value, 1e-3f, what + " on a pixel: " + value);
    }

    // A target on whole pixels at 2.5 pixels per tick to the right (2, 3, 2, 3...) and 1.5 upward (1, 2, 1, 2...),
    // each axis with its smoothing: never back by a pixel on the screen, the view on the pixel, and the camera exactly
    // on its goal once the target stops
    @Test
    void theRoundedGapNeverMovesTheTargetBack() {
        for (float zoom : new float[]{1f, 3f}) {
            camera.setZoomLevel(zoom);
            camera.setPixelSnap(EPixelSnap.ON);
            point.set(15f, 8.4375f);
            FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                    .setSmoothing(0.15f, 0.3f).snapToTarget();

            int pixelsX = 0;
            int pixelsY = 0;
            Vector2f start = onScreen(camera, point);
            float previousX = start.x;
            float previousY = start.y;
            for (int i = 0; i < 240; ++i) {
                pixelsX += i % 2 == 0 ? 2 : 3;
                pixelsY += i % 2 == 0 ? 1 : 2;
                point.set(15f + pixelsX / 16f, 8.4375f - pixelsY / 16f);
                follow.follow(TICK);

                Vector2f screen = onScreen(camera, point);
                assertPixel(screen.x, "x of the target at tick " + i);
                assertPixel(screen.y, "y of the target at tick " + i);
                assertTrue(screen.x >= previousX, "the target went back to the left at tick " + i + ": " + previousX
                        + " then " + screen.x);
                assertTrue(screen.y <= previousY, "the target went back down at tick " + i + ": " + previousY
                        + " then " + screen.y);
                previousX = screen.x;
                previousY = screen.y;
                Matrix4f view = camera.getViewMatrix();
                assertPixel(view.m30() * 16f, "x of the view");
                assertPixel(view.m31() * 16f, "y of the view");
            }

            for (int i = 0; i < 120; ++i)
                follow.follow(TICK);
            Vector2f goal = follow.getGoal(new Vector2f());
            assertEquals(goal.x, follow.getShownCenter(new Vector2f()).x, 0f);
            assertEquals(goal.y, follow.getShownCenter(new Vector2f()).y, 0f);
            assertVector(goal.x, goal.y, center(camera));
            assertVector(0f, 0f, follow.getPixelGap(new Vector2f()));
        }
    }

    // Without rounding of the view, the gap is not rounded: the camera is on its smoothed center
    @Test
    void withoutRoundingTheCameraIsOnTheSmoothedCenter() {
        camera.setPixelSnap(EPixelSnap.OFF);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setSmoothing(0.15f);
        for (int i = 0; i < 30; ++i) {
            point.x += 2.5f / 16f;
            follow.follow(TICK);
            Vector2f smoothed = follow.getCenter(new Vector2f());
            assertVector(smoothed.x, smoothed.y, center(camera));
            assertVector(0f, 0f, follow.getPixelGap(new Vector2f()));
        }
    }

    // A shake of (4, 2) units falling to zero in a quarter of a second
    private static Shaking2D shake(long seed) {
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(0.25f, new Vector2f(4f, 2f), new Vector2f());
        return new Shaking2D(decay, new Random(seed));
    }

    // The shake is added after the bounds (out of the room), replayed from its seed, forgotten once finished
    @Test
    void theShakeIsAddedAfterTheBounds() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                .setBounds(0f, 0f, 100f, 50f);
        point.set(-10f, -10f);
        follow.snapToTarget().shake().shake(shake(9));
        Shaking2D replay = shake(9);
        Vector2f expected = new Vector2f();

        boolean outOfTheRoom = false;
        int ticks = 0;
        while (follow.shake().isShaking()) {
            follow.follow(TICK);
            replay.update(TICK);
            replay.value(expected);
            if (!replay.isFinished())
                assertVector(15f + expected.x, 8.4375f + expected.y, center(camera));
            outOfTheRoom |= center(camera).x < 15f;
            assertTrue(++ticks < 100);
        }
        assertTrue(outOfTheRoom, "the shake shows out of the room");
        assertVector(15f, 8.4375f, center(camera));
        assertVector(15f, 8.4375f, follow.getShownCenter(new Vector2f()));
    }

    // Without target, the shake still moves the camera around where it stays
    @Test
    void aCameraWithoutTargetShakesInPlace() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        follow.shake().shake(shake(4));
        follow.follow(TICK);
        assertFalse(center(camera).equals(new Vector2f(15f, 8.4375f), 1e-4f));
        for (int i = 0; i < 30; ++i)
            follow.follow(TICK);
        assertVector(15f, 8.4375f, center(camera));
    }

    private static DebugDraw2D draw(boolean enabled) {
        return DebugAccess.debugDraw2D().create(new DebugDraws(enabled), new IView() {
            @Override
            public Engine engine() {
                return null;
            }

            @Override
            public WindowContext context() {
                return null;
            }

            @Override
            public Camera2D camera2D() {
                return null;
            }

            @Override
            public Camera3D camera3D() {
                return null;
            }
        }, "View");
    }

    // Dead zone, bounds, goal and aimed point, each when it exists, only when enabled
    @Test
    void theDebugDrawingsAreCounted() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera());
        DebugDraw2D draw = draw(true);
        follow.debugDraw(draw);
        assertEquals(0, draw.size(), "off by default");

        follow.setDebugDrawEnabled(true);
        assertTrue(follow.isDebugDrawEnabled());
        follow.debugDraw(draw);
        assertEquals(1, draw.size(), "the goal only");

        draw.clear();
        follow.setTarget(point).setDeadZone(0.2f, 0f).setBounds(0f, 0f, 100f, 50f).follow(TICK);
        follow.debugDraw(draw);
        assertEquals(4, draw.size(), "dead zone, bounds, goal and aimed point");

        DebugDraw2D off = draw(false);
        follow.debugDraw(off);
        assertEquals(0, off.size(), "nothing when the debug drawings of the engine are off");
        follow.debugDraw(null);
    }

    // A target that runs at 6 units per second, looked ahead of by half a second
    @Test
    void theCameraLooksAheadOfATargetThatMoves() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setLookahead(0.5f, 0f)
                .snapToTarget();
        float previous = 0f;
        for (int i = 0; i < 180; ++i) {
            point.x += 6f * TICK;
            follow.follow(TICK);
            float ahead = center(camera).x - point.x;
            assertTrue(ahead >= previous - EPSILON, "ahead by " + ahead + " after " + previous);
            previous = ahead;
        }
        assertEquals(3f, previous, 1e-3f);
        assertEquals(8.4375f, center(camera).y, EPSILON);

        // Its time stands still: the camera too
        follow.follow(0f);
        assertEquals(3f, center(camera).x - point.x, 1e-3f);

        // The time set covers 90 % of the way back
        for (int i = 0; i < 30; ++i)
            follow.follow(TICK);
        assertEquals(0.3f, center(camera).x - point.x, 1e-3f);
        for (int i = 0; i < 180; ++i)
            follow.follow(TICK);
        assertVector(point.x, point.y, center(camera));
    }

    @Test
    void theLookaheadStaysInAQuarterOfTheViewAndASnapEndsIt() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setLookahead(0.5f, 0.5f)
                .setLookaheadSmoothing(0f).snapToTarget();
        point.set(1000f, -1000f);
        follow.follow(TICK);
        assertVector(1000f + 30f / 4f, -1000f - 16.875f / 4f, center(camera));

        follow.snapToTarget();
        assertVector(1000f, -1000f, center(camera));

        // Another target far away is no move
        follow.setTarget(new Vector2f(5f, 5f));
        follow.follow(TICK);
        assertVector(5f, 5f, center(camera));
    }

    // 2.5 pixels per tick drawn at 2 then 3 pixels: on the screen the target only goes the way of the lookahead
    @Test
    void theLookaheadNeverMakesATargetOnWholePixelsTremble() {
        camera.setPixelSnap(EPixelSnap.ON);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setLookahead(0.4f, 0f)
                .snapToTarget();
        float start = Math.round(point.x * 16f);
        float previous = 0f;
        for (int i = 1; i <= 240; ++i) {
            point.x = (start + (float) Math.floor(2.5f * i)) / 16f;
            follow.follow(TICK);
            float screen = (point.x - center(camera).x) * 16f;
            assertEquals(Math.round(screen), screen, 1e-2f, "a whole pixel");
            assertTrue(screen <= previous + 1e-2f, "tick " + i + ": " + previous + " then " + screen);
            previous = screen;
        }
        // 150 pixels per second for 0.4 s, at a pixel
        assertEquals(-60f, previous, 1.01f);

        for (int i = 0; i < 240; ++i) {
            follow.follow(TICK);
            float screen = (point.x - center(camera).x) * 16f;
            assertTrue(screen >= previous - 1e-2f, previous + " then " + screen);
            previous = screen;
        }
        assertEquals(0f, previous, 1e-2f);
    }

    @Test
    void aJumpDoesNotMoveTheCameraUntilTheLanding() {
        boolean[] onGround = {true};
        // Half the view: 4.21875 units above and below
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point)
                .setVerticalLock(() -> onGround[0], 0.5f).snapToTarget();
        onGround[0] = false;
        for (float height = 0f; height <= 4f; height += 0.5f) {
            point.set(15f + height, 8.4375f - height);
            follow.follow(TICK);
            assertVector(15f + height, 8.4375f, center(camera));
        }

        // Landed on a platform
        onGround[0] = true;
        follow.follow(TICK);
        assertVector(19f, 4.4375f, center(camera));

        // A fall: followed once it leaves the part of the view, kept on its border
        onGround[0] = false;
        point.y = 4.4375f + 4f;
        follow.follow(TICK);
        assertEquals(4.4375f, center(camera).y, EPSILON);
        point.y = 4.4375f + 20f;
        follow.follow(TICK);
        assertEquals(point.y - 4.21875f, center(camera).y, EPSILON);

        // A respawn in the air
        point.y = 50f;
        follow.snapToTarget();
        assertEquals(50f, center(camera).y, EPSILON);
    }

    // Without the lock, the lookahead in height would follow the jump
    @Test
    void aJumpNotFollowedIsNotLookedAheadOf() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setLookahead(0f, 0.5f)
                .setVerticalLock(() -> false, 1f).snapToTarget();
        for (int i = 0; i < 10; ++i) {
            point.y -= 0.2f;
            follow.follow(TICK);
            assertEquals(8.4375f, center(camera).y, EPSILON);
        }
    }

    @Test
    void theLookaheadAndTheLockAreChecked() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        assertThrows(IllegalArgumentException.class, () -> follow.setLookahead(-1f, 0f));
        assertThrows(IllegalArgumentException.class, () -> follow.setLookaheadSmoothing(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> follow.setVerticalLock(() -> true, 1.5f));
        assertThrows(NullPointerException.class, () -> follow.setVerticalLock(null, 0.5f));
        assertEquals(0f, follow.getVerticalLock());
        follow.setVerticalLock(() -> true, 0.5f);
        assertEquals(0.5f, follow.getVerticalLock());
    }

    @Test
    void aTickAllocatesNothing() {
        camera.setPixelSnap(EPixelSnap.ON);
        Vector2fTweening decay = new Vector2fTweening();
        decay.setTweeningOption(ETweeningOption.Direct)
                .setTweeningValues(ETweeningType.Linear, ETweeningBehaviour.In)
                .initTwoValue(1e9f, new Vector2f(1f, 1f), new Vector2f());
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setSmoothing(0.15f, 0.3f)
                .setDeadZone(0.2f, 0.3f).setOffset(0f, -1f).setBounds(-50f, -20f, 1e6f, 80f)
                .setLookahead(0.4f, 0.2f).setVerticalLock(() -> point.y > 5f, 0.5f)
                .setTarget(out -> out.set(point.x, point.y));
        follow.shake().shake(new Shaking2D(decay, new Random(2)));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                point.x += 0.15f;
                point.y = (i % 50) * 0.3f;
                follow.follow(TICK);
            }
        }, 1000);
    }
}
