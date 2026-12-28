package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The example of an occluder written by the game runs: the triangle drawn into the occlusion image at each frame where
// a light with shadows is in the view; the kit fails the test on an ERROR or a leak (its materials)
@MightySceneTest(config = ManualTestConfig.class)
class TriangleOccluderRoomTest {
    @Test
    void theTriangleIsDrawnIntoTheOcclusionImage(SceneRunner runner) {
        runner.start(TriangleOccluderRoom::new).untilLoaded().frames(10);
        Lighting2D lighting = runner.scene().lighting2D();
        TriangleOccluderRoom.TurningTriangle triangle = ((TriangleOccluderRoom) runner.scene()).triangle();
        assertTrue(lighting.occlusion().isDrawn());
        int drawings = triangle.drawings();
        assertTrue(drawings > 0);
        runner.frames(2);
        assertEquals(drawings + 2, triangle.drawings(), "once per frame");
    }
}
