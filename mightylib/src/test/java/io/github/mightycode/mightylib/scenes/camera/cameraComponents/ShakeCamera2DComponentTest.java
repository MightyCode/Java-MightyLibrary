package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The shake of a camera alone: an offset bounded by the amplitude, none at the end, a move of someone else kept; the
// shake of a follow is added by the follow only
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
}
