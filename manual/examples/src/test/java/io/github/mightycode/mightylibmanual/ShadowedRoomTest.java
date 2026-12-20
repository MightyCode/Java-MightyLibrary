package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example with shadows runs: its torch shadowed, its wall and its door in the occlusion image; the kit fails the
// test on an ERROR or a leak
@MightySceneTest(config = ManualTestConfig.class)
class ShadowedRoomTest {
    @Test
    void theTorchIsStoppedByTheWallAndTheDoor(SceneRunner runner) {
        runner.start(ShadowedRoom::new).untilLoaded().frames(10);
        Lighting2D lighting = runner.scene().lighting2D();
        assertEquals(1, lighting.lastShadowLights());
        assertTrue(lighting.occlusion().isDrawn());
        assertEquals(12, lighting.lastOcclusionCells(), "the wall without its doorway");
        assertEquals(1, lighting.lastOccluders(), "the door closed");

        ((ShadowedRoom) runner.scene()).setDoorOpen(true);
        runner.frames(1);
        assertEquals(0, lighting.lastOccluders(), "the door open");
    }
}
