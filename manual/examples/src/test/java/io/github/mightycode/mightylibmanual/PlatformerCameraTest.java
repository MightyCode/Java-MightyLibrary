package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.EPixelSnap;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.test.TestCameras;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The camera of the example follows the player without trembling, and its view rounded to the pixel can be turned
// off, checked without window nor engine
class PlatformerCameraTest {
    private static final float TICK = 1f / 60f;

    // Where the view puts the center of the player, in pixels of the screen
    private static float onScreenX(Camera2D camera, ArcadeBody player) {
        float x = (player.pixelX() + player.pixelWidth() * 0.5f) / Platformer.PIXELS_PER_UNIT;
        return camera.getViewMatrix().transformPosition(new Vector3f(x, 0, 0)).x * Platformer.PIXELS_PER_UNIT;
    }

    // Where the view puts a point of the world, in pixels of the screen
    private static float onScreenX(Camera2D camera, float x) {
        return camera.getViewMatrix().transformPosition(new Vector3f(x, 0, 0)).x * Platformer.PIXELS_PER_UNIT;
    }

    // Its part below the pixel, from 0 to 0.5
    private static float belowThePixel(float pixels) {
        return Math.abs(pixels - Math.round(pixels));
    }

    @Test
    void theRoundingOfTheViewCanBeTurnedOff() {
        // @start region=snap
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(Platformer.PIXELS_PER_UNIT);
        // A third of a pixel to the right: in INTEGER, AUTO draws the world on whole pixels
        camera.setPos(new Vector2f(0.3f / Platformer.PIXELS_PER_UNIT, 0));
        assertTrue(camera.isPixelSnapped());
        assertEquals(0f, belowThePixel(onScreenX(camera, 0)), 1e-3f);

        // OFF: the view is exactly where the camera is, the world between two pixels
        camera.setPixelSnap(EPixelSnap.OFF);
        assertFalse(camera.isPixelSnapped());
        assertEquals(0.3f, belowThePixel(onScreenX(camera, 0)), 1e-3f);

        // Back to the default for the game
        camera.setPixelSnap(EPixelSnap.AUTO);
        // @end
        assertEquals(0f, belowThePixel(onScreenX(camera, 0)), 1e-3f);
    }

    @Test
    void theViewScrollsByPixelsOfTheWindow() {
        // @start region=fine
        EngineConfig config = Platformer.config().setSurfaceResolution(ESurfaceResolution.WINDOW);
        // @end
        assertEquals(ESurfaceResolution.WINDOW, config.getSurfaceResolution());

        // A window 5 times larger than the picture: the view moves by fifths of a virtual pixel
        Camera2D camera = TestCameras.camera2D(480, 270, config.getScaleMode(), 5, config.getSurfaceResolution());
        camera.setPixelsPerUnit(Platformer.PIXELS_PER_UNIT);
        camera.setPos(new Vector2f(0.35f / Platformer.PIXELS_PER_UNIT, 0));
        assertEquals(-0.4f, onScreenX(camera, 0), 1e-3f);

        // A position rounded by the game goes on the same grid
        Vector2f point = camera.snapToPixel(new Vector2f(0.35f / Platformer.PIXELS_PER_UNIT, 0));
        assertEquals(0.4f, point.x * Platformer.PIXELS_PER_UNIT, 1e-3f);
    }

    @Test
    void theCameraOfARunnerShowsWhatComes() {
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(Platformer.PIXELS_PER_UNIT);
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        FollowCamera2DComponent follow = Platformer.followRunner(camera, player).clearBounds().snapToTarget();
        for (int tick = 0; tick < 30; ++tick)
            world.step(TICK);
        follow.snapToTarget();
        assertTrue(player.isOnGround());
        float middle = onScreenX(camera, player);

        for (int tick = 0; tick < 60; ++tick) {
            player.setVelocityX(Platformer.RUN_SPEED);
            world.step(TICK);
            follow.follow(TICK);
        }
        assertTrue(onScreenX(camera, player) < middle, "more of the view before the player than behind");
    }

    @Test
    void theCameraFollowsThePlayerWithoutTrembling() {
        // @start region=test
        // A camera of the game's screen, without window: 480 x 270 pixels scaled by a whole factor
        Camera2D camera = TestCameras.camera2D(480, 270, EScaleMode.INTEGER);
        camera.setPixelsPerUnit(Platformer.PIXELS_PER_UNIT);
        ArcadeWorld2D world = Platformer.createWorld();
        ArcadeBody player = Platformer.createPlayer(world);
        FollowCamera2DComponent follow = Platformer.followPlayer(camera, player);

        float previous = onScreenX(camera, player);
        for (int tick = 0; tick < 100; ++tick) {
            // The order of a tick: the player, the step of the world, then the camera
            player.setVelocityX(Platformer.RUN_SPEED);
            world.step(TICK);
            follow.follow(TICK);

            float x = onScreenX(camera, player);
            assertEquals(Math.round(x), x, 1e-3f, "the player on a whole pixel of the screen");
            assertTrue(x >= previous, "running right, never back by a pixel on the screen");
            previous = x;
        }
        // @end

        // Stopped: the camera catches up, then the player stays still on the screen
        float[] last = new float[30];
        for (int tick = 0; tick < 60 + last.length; ++tick) {
            player.setVelocityX(0);
            world.step(TICK);
            follow.follow(TICK);
            if (tick >= 60)
                last[tick - 60] = onScreenX(camera, player);
        }
        for (float x : last)
            assertEquals(last[0], x, 0f, "still on the screen");

        follow.unload();
        world.unregister();
    }
}
