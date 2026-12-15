package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * Example of a test with GL (tag gl, hidden window): Sprites2D loaded, frames, a simulated action. After the test the
 * kit goes back to its empty scene and fails if Sprites2D left GL objects or resources behind.
 */
@MightySceneTest(config = DemoTestConfig.class)
class Sprites2DTest {
    @Test
    void theCameraMovesWithTheAction(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        Sprites2D scene = assertInstanceOf(Sprites2D.class, runner.scene());
        runner.frames(5);

        Vector2f before = scene.camera2D().getCamPosCopy();
        runner.press(ActionId.MOVE_RIGHT_2D, 10).frames(12);
        Vector2f after = scene.camera2D().getCamPosCopy();

        assertNotEquals(before, after);
    }

    @Test
    void escapeGoesBackToTheMenu(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        runner.press(ActionId.ESCAPE, 1).frames(2).untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    // T changes the first tile of the shared tile map, T again gives it back; leaving the scene gives it back too (to
    // Stress2D, which keeps the tile map loaded)
    @Test
    void tChangesTheFirstTileUntilTheSceneIsLeft(SceneRunner runner) {
        runner.start("Sprites2D").untilLoaded();
        runner.frames(2);
        TileMap map = runner.engine().engine().resources().getResource(TileMap.class, "map");
        int first = map.getTileType(0, 0, 0);

        runner.key(GLFW_KEY_T, 1).frames(2);
        int changed = map.getTileType(0, 0, 0);
        assertNotEquals(first, changed);
        runner.key(GLFW_KEY_T, 1).frames(2);
        assertEquals(first, map.getTileType(0, 0, 0));

        runner.key(GLFW_KEY_T, 1).frames(2);
        assertEquals(changed, map.getTileType(0, 0, 0));
        runner.start("Stress2D").untilLoaded();
        assertSame(map, runner.engine().engine().resources().getResource(TileMap.class, "map"));
        assertEquals(first, map.getTileType(0, 0, 0));
    }
}
