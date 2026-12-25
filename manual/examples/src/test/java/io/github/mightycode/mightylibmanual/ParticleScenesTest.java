package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The two other examples of the guide Particles run: the fireflies of the scene without entities, already flying at
// its start, and the prints left on the ground that scrolls, never more than their capacity; the kit fails the test
// on an ERROR or a leak
@MightySceneTest(config = ManualTestConfig.class)
class ParticleScenesTest {
    @Test
    void theFirefliesFlyFromTheStart(SceneRunner runner) {
        runner.start(Fireflies::new).untilLoaded().frames(5);
        Fireflies scene = (Fireflies) runner.scene();
        assertTrue(scene.particles().aliveCount() > 25, scene.particles().aliveCount() + " alive");
        assertEquals(scene.particles().aliveCount(), scene.particles().drawnCount());
    }

    @Test
    void theGroundKeepsItsLastPrints(SceneRunner runner) {
        runner.start(MarksOnTheGround::new).untilLoaded().frames(70);
        MarksOnTheGround scene = (MarksOnTheGround) runner.scene();
        int first = scene.particles().aliveCount();
        assertTrue(first >= 2 && first <= 4, first + " prints");
        runner.frames(300);
        assertEquals(MarksOnTheGround.PRINTS, scene.particles().aliveCount());
        assertTrue(scene.ground().x() < -5 * MarksOnTheGround.SCROLL, "scrolled: " + scene.ground().x());
    }
}
