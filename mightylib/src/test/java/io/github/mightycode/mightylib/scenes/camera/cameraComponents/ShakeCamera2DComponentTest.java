package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The shake of a camera alone: an offset bounded by the amplitude, none at the end, a move of someone else kept; the
// shake of a follow is added by the follow only; both advance by their clock (held in a pause)
class ShakeCamera2DComponentTest {
    private static final float TICK = 1 / 60f;

    private Camera2D camera;

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
        camera.setViewCenter(10f, 5f);
    }

    private Vector2f center() {
        return camera.getViewCenter(new Vector2f());
    }

    @Test
    void theOffsetIsBoundedByTheAmplitudeAndNoneAtTheEnd() {
        ShakeCamera2DComponent shake = new ShakeCamera2DComponent(camera, new Random(3)).shake(0.5f, 2f, 1f);
        assertTrue(shake.isShaking());
        boolean moved = false;
        for (int tick = 0; tick < 20; ++tick) {
            shake.shakeView(TICK);
            Vector2f center = center();
            assertTrue(Math.abs(center.x - 10f) <= 2f + 1e-4f, "x " + center.x);
            assertTrue(Math.abs(center.y - 5f) <= 1f + 1e-4f, "y " + center.y);
            moved |= center.x != 10f;
        }
        assertTrue(moved);
        for (int tick = 0; tick < 20; ++tick)
            shake.shakeView(TICK);
        assertFalse(shake.isShaking());
        assertEquals(new Vector2f(10f, 5f), center(), "back on its center");
        assertEquals(new Vector2f(), shake.offset(new Vector2f()));
    }

    @Test
    void aMoveOfSomeoneElseIsKept() {
        ShakeCamera2DComponent shake = new ShakeCamera2DComponent(camera, new Random(5)).shake(0.2f, 1f, 1f);
        shake.shakeView(TICK);
        Vector2f offset = shake.offset(new Vector2f());
        // The game moves the camera by 3 units meanwhile
        Vector2f shaken = center();
        camera.setViewCenter(shaken.x + 3f, shaken.y);
        for (int tick = 0; tick < 30; ++tick)
            shake.shakeView(TICK);
        assertEquals(13f, center().x, 1e-4f, "the move kept, the offset " + offset + " gone");
        assertEquals(5f, center().y, 1e-4f);
        assertThrows(IllegalArgumentException.class, () -> shake.shake(0f, 1f, 1f));
    }

    @Test
    void theShakeOfAFollowIsAddedByTheFollowOnly() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        follow.shake().shake(0.3f, 1f, 1f);
        follow.shake().postUpdate();
        assertEquals(new Vector2f(10f, 5f), center(), "postUpdate of the shake of a follow: nothing");
        assertThrows(IllegalStateException.class, () -> follow.shake().shakeView(TICK));
        follow.follow(TICK);
        assertNotEquals(new Vector2f(10f, 5f), center());
        for (int tick = 0; tick < 30; ++tick)
            follow.follow(TICK);
        assertFalse(follow.shake().isShaking());
        assertEquals(10f, center().x, 1e-4f);
        follow.unload();
    }

    // A clock set by the test: the delta of its last tick, 0 in a pause
    private static final class TestClock implements IClock {
        float delta = TICK;

        @Override public float delta() { return delta; }
        @Override public double now() { return 0; }
        @Override public float scale() { return 1f; }
        @Override public boolean isPaused() { return delta == 0f; }
        @Override public boolean isFrozen() { return false; }
    }

    @Test
    void aShakeAloneHoldsInAPauseOfItsClock() {
        TestClock clock = new TestClock();
        ShakeCamera2DComponent shake = new ShakeCamera2DComponent(camera, new Random(3)).setClock(clock)
                .shake(0.2f, 2f, 1f);
        shake.postUpdate();
        Vector2f shaken = center();
        clock.delta = 0f;
        for (int tick = 0; tick < 60; ++tick)
            shake.postUpdate();
        assertTrue(shake.isShaking(), "a second of pause: the shake of 0.2 s still runs");
        assertEquals(shaken, center(), "the same offset");

        clock.delta = TICK;
        for (int tick = 0; tick < 20; ++tick)
            shake.postUpdate();
        assertFalse(shake.isShaking());
        assertEquals(new Vector2f(10f, 5f), center());
    }

    @Test
    void aFollowHoldsWithItsShakeInAPauseOfItsClock() {
        TestClock clock = new TestClock();
        Vector2f target = new Vector2f(10f, 5f);
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setClock(clock).setSmoothing(0.5f)
                .setTarget(target);
        follow.snapToTarget();
        follow.shake().shake(0.2f, 1f, 1f);
        follow.postUpdate();
        Vector2f shown = center();

        clock.delta = 0f;
        target.set(20f, 5f);
        for (int tick = 0; tick < 60; ++tick)
            follow.postUpdate();
        assertEquals(shown, center(), "paused: neither the smoothing nor the shake advance");
        assertTrue(follow.shake().isShaking());

        clock.delta = TICK;
        follow.postUpdate();
        assertTrue(center().x > shown.x, "resumed: on its way to the target");
        follow.unload();
    }
}
