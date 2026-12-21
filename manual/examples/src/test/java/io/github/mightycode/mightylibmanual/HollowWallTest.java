package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the hollow wall runs: the walker goes through the hole of the circle on the whole floor, the circle
// is drawn into the cutout image; the circle moved away with the walker in the wall moves it out; the kit fails the
// test on an ERROR or a leak
@MightySceneTest(config = ManualTestConfig.class)
class HollowWallTest {
    @Test
    void theWalkerGoesThroughTheHole(SceneRunner runner) {
        runner.start(HollowWall::new).untilLoaded().frames(240);
        HollowWall scene = (HollowWall) runner.scene();
        assertTrue(scene.walker().pixelX() > 13 * HollowWall.CELL, "through the wall: " + scene.walker().pixelX());
        assertEquals(12 * HollowWall.CELL - 14, scene.walker().pixelY(), "on the floor under the circle");

        Cutout2D cutout = scene.cutout2D();
        assertNotNull(cutout);
        assertEquals(1, cutout.lastZones());
        assertEquals(1, scene.lighting2D().lastShadowLights());
    }

    @Test
    void theWalkerCaughtInTheWallIsMovedOut(SceneRunner runner) {
        runner.start(HollowWall::new).untilLoaded();
        HollowWall scene = (HollowWall) runner.scene();
        // In the wall (x 192 to 207), under the circle
        for (int frame = 0; frame < 400 && scene.walker().pixelX() < 12 * HollowWall.CELL + 2; ++frame)
            runner.frames(1);
        assertTrue(scene.walker().pixelX() >= 12 * HollowWall.CELL + 2, "in the wall: " + scene.walker().pixelX());

        scene.moveStone(-200, -200);
        runner.frames(3);
        assertEquals(1, scene.embeds());
        assertTrue(scene.physics().fits(scene.walker()), "moved out of the wall");
        assertFalse(scene.walker().isEmbedded());
    }
}
