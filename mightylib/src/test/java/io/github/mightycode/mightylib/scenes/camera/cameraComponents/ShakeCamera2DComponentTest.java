package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;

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

    // A time of the engine moved by the test, one tick of this real duration at each call
    private final AtomicLong now = new AtomicLong();
    private final GameTime time = MainUtilsAccess.time().create(now::get, TICK);

    private void tick(float realSeconds) {
        now.addAndGet(Math.round(realSeconds * 1e9));
        MainUtilsAccess.time().tick(time);
    }

    @Test
    void aShakeAloneHoldsInAPauseOfItsClock() {
        Clock clock = time.game();
        ShakeCamera2DComponent shake = new ShakeCamera2DComponent(camera, new Random(3)).setClock(clock, time)
                .shake(0.2f, 2f, 1f);
        tick(TICK);
        shake.postUpdate();
        Vector2f shaken = center();
        clock.pause();
        for (int tick = 0; tick < 60; ++tick) {
            tick(TICK);
            shake.postUpdate();
        }
        assertTrue(shake.isShaking(), "a second of pause: the shake of 0.2 s still runs");
        assertEquals(shaken, center(), "the same offset");

        clock.resume();
        for (int tick = 0; tick < 20; ++tick) {
            tick(TICK);
            shake.postUpdate();
        }
        assertFalse(shake.isShaking());
        assertEquals(new Vector2f(10f, 5f), center());
    }

    @Test
    void aFollowHoldsWithItsShakeInAPauseOfItsClock() {
        Clock clock = time.game();
        Vector2f target = new Vector2f(10f, 5f);
        // Seeded, and compared without the offset of the shake: the first step of the smoothing (about 0.74) is smaller
        // than the gap between two offsets (up to 2), it was red at times with the shake of a new Random
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera, new Random(7)).setClock(clock, time)
                .setSmoothing(0.5f).setTarget(target);
        follow.snapToTarget();
        follow.shake().shake(0.2f, 1f, 1f);
        tick(TICK);
        follow.postUpdate();
        Vector2f shown = center();
        Vector2f followed = new Vector2f(shown).sub(follow.shake().offset(new Vector2f()));

        clock.pause();
        target.set(20f, 5f);
        for (int tick = 0; tick < 60; ++tick) {
            tick(TICK);
            follow.postUpdate();
        }
        assertEquals(shown, center(), "paused: neither the smoothing nor the shake advance");
        assertTrue(follow.shake().isShaking());

        clock.resume();
        tick(TICK);
        follow.postUpdate();
        Vector2f resumed = center().sub(follow.shake().offset(new Vector2f()));
        assertTrue(resumed.x > followed.x,
                "resumed: on its way to the target (" + followed.x + " -> " + resumed.x + ")");
        follow.unload();
    }

    @Test
    void aFollowMovesByAFixedStepAtThePaceOfItsClock() throws ReflectiveOperationException {
        Camera2D explicit = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        explicit.setPixelsPerUnit(16f);
        explicit.setViewCenter(10f, 5f);
        Vector2f target = new Vector2f(30f, 5f);
        FollowCamera2DComponent byClock = new FollowCamera2DComponent(camera).setClock(time.game(), time)
                .setSmoothing(0.5f).setTarget(target);
        FollowCamera2DComponent byStep = new FollowCamera2DComponent(explicit).setSmoothing(0.5f).setTarget(target);

        tick(TICK * 1.3f);
        byClock.postUpdate();
        byStep.follow(TICK);
        assertEquals(explicit.getViewCenter(new Vector2f()).x, center().x, 1e-4f,
                "a tick a bit longer: the same step of a tick");

        tick(2f);
        byClock.postUpdate();
        byStep.follow(TICK);
        assertEquals(explicit.getViewCenter(new Vector2f()).x, center().x, 1e-4f,
                "a hiccup of 2 s, the game capped: one step");

        time.game().setScale(0.5f);
        tick(TICK);
        byClock.postUpdate();
        byStep.follow(TICK * 0.5f);
        assertEquals(explicit.getViewCenter(new Vector2f()).x, center().x, 1e-4f, "a slow motion: half a step");
        byClock.unload();
        byStep.unload();
    }
}
