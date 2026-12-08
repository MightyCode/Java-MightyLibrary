package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
        follow.setTarget((ICameraTarget2D) null);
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

    @Test
    void aTickAllocatesNothing() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setSmoothing(0.15f, 0.3f)
                .setDeadZone(0.2f, 0.3f).setOffset(0f, -1f)
                .setTarget(out -> out.set(point.x, point.y));
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                point.x += 0.15f;
                point.y = (i % 50) * 0.3f;
                follow.follow(TICK);
            }
        }, 1000);
    }
}
