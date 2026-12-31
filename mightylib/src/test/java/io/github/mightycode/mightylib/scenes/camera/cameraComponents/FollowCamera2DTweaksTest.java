package io.github.mightycode.mightylib.scenes.camera.cameraComponents;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.tweaks.Tweak;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import org.joml.Vector2f;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The settings of a camera that follows, tweakable in the engine of its main thread and taken at the next tick
@ExtendWith(BareEngineExtension.class)
class FollowCamera2DTweaksTest {
    private static final float TICK = 1f / 60f;
    private static final float EPSILON = 1e-4f;

    // A view of 30 x 16.875 units, centered on (15, 8.4375)
    private Camera2D camera;
    private final Vector2f point = new Vector2f(15f, 8.4375f);

    @BeforeEach
    void setUp() throws ReflectiveOperationException {
        MainThreadTestAccess.setCurrentAsMain();
        camera = new Camera2D(TestCameraInputs.windowInfo(480, 270), new Vector2f());
        camera.setPixelsPerUnit(16f);
    }

    private static Tweak<?> tweak(String name) {
        Tweak<?> tweak = Tweaks.find("follow_camera." + name);
        assertNotNull(tweak, name + " is tweakable");
        return tweak;
    }

    private void assertCenter(float x, float y) {
        Vector2f center = camera.getViewCenter(new Vector2f());
        assertEquals(x, center.x, EPSILON, "x of " + center);
        assertEquals(y, center.y, EPSILON, "y of " + center);
    }

    @Test
    void theDefaultsAreTheSettingsOfTheGame() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setSmoothing(0.15f, 0.3f)
                .setDeadZone(0.25f, 0.5f).setOffset(0f, -2f).setLookahead(0.4f, 0f).setVerticalLock(() -> true, 0.5f);
        assertEquals("0.15 0.3", tweak("smoothing").defaultText());
        assertEquals("0.25 0.5", tweak("dead_zone").defaultText());
        assertEquals("0 -2", tweak("offset").defaultText());
        assertEquals("0.4 0", tweak("lookahead").defaultText());
        assertEquals("0.5", tweak("lookahead_smoothing").defaultText());
        assertEquals("0.5", tweak("vertical_lock").defaultText());
        assertEquals("true", tweak("bounds").defaultText());
        assertTrue(follow.tweaks().isListed());

        follow.unload();
        assertNull(Tweaks.find("follow_camera.smoothing"), "closed with the component");
    }

    @Test
    void aTweakedSettingIsTakenAtTheNextTick() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera).setTarget(point).setSmoothing(0.5f)
                .setBounds(0f, 0f, 100f, 50f);

        tweak("smoothing").setText("0 0");
        point.set(40f, 20f);
        follow.follow(TICK);
        assertCenter(40f, 20f);

        follow.setSmoothing(0.3f);
        assertEquals(0f, follow.getSmoothingX(), "the value tweaked wins over the game until reset");
        tweak("smoothing").reset();
        assertEquals(0.3f, follow.getSmoothingX());
        tweak("smoothing").setText("0 0");

        tweak("offset").setText("1 -2");
        follow.follow(TICK);
        assertCenter(41f, 18f);

        // Half the view: the target moved in it moves the camera not
        tweak("dead_zone").setText("0.5 0.5");
        point.set(45f, 21f);
        follow.follow(TICK);
        assertCenter(41f, 18f);

        tweak("dead_zone").setText("0 0");
        tweak("bounds").setText("false");
        point.set(-20f, 80f);
        follow.follow(TICK);
        assertCenter(-19f, 78f);
        assertTrue(follow.hasBounds());
        assertFalse(follow.isBounded());
        tweak("bounds").reset();
        follow.follow(TICK);
        assertCenter(15f, 50f - 8.4375f);
        follow.unload();
    }

    // The vectors tweaked have no range: the component keeps what it reads in its own ranges
    @Test
    void aTweakedValueOutOfItsRangeIsKeptInIt() {
        FollowCamera2DComponent follow = new FollowCamera2DComponent(camera);
        tweak("dead_zone").setText("3 -1");
        tweak("smoothing").setText("-2 0.5");
        assertEquals(1f, follow.getDeadZoneWidth());
        assertEquals(0f, follow.getDeadZoneHeight());
        assertEquals(0f, follow.getSmoothingX());
        assertEquals(0.5f, follow.getSmoothingY());
        follow.unload();
    }
}
