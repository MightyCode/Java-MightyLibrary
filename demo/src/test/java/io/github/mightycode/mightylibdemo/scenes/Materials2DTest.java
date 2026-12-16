package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.materials.DefinesZone;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;

/**
 * The zone defines of Materials2D: its key sets a global define of the shaders, and leaving the scene removes the
 * define only if the scene set it (one set by the command shaders stays).
 */
@MightySceneTest(config = DemoTestConfig.class)
class Materials2DTest {
    private static final String INVERT = "DEMO_INVERT";

    private static IShaderService shaders(SceneRunner runner) {
        return runner.engine().engine().shaders();
    }

    @Test
    void leavingTheSceneRemovesTheDefineItSet(SceneRunner runner) {
        runner.start("Materials2D").untilLoaded();
        runner.frames(2);
        assertFalse(shaders(runner).defines().containsKey(INVERT));

        runner.key(DefinesZone.INVERT_KEY, 1).frames(2);
        assertTrue(shaders(runner).defines().containsKey(INVERT));

        runner.key(GLFW_KEY_ESCAPE, 1).frames(3).untilLoaded();
        assertFalse(runner.scene() instanceof Materials2D);
        assertFalse(shaders(runner).defines().containsKey(INVERT));
    }

    // Set then removed by the key, then set by the command: the define is no longer the scene's, it stays
    @Test
    void leavingTheSceneKeepsADefineSetAfterTheKeyRemovedIt(SceneRunner runner) {
        runner.start("Materials2D").untilLoaded();
        runner.frames(2);
        runner.key(DefinesZone.INVERT_KEY, 1).frames(2).key(DefinesZone.INVERT_KEY, 1).frames(2);
        assertFalse(shaders(runner).defines().containsKey(INVERT));

        try {
            assertTrue(runner.execute("shaders define " + INVERT).isSuccess());
            runner.frames(2);
            runner.key(GLFW_KEY_ESCAPE, 1).frames(3).untilLoaded();
            assertFalse(runner.scene() instanceof Materials2D);
            assertTrue(shaders(runner).defines().containsKey(INVERT));
        } finally {
            shaders(runner).removeDefine(INVERT);
            runner.frames(2);
        }
    }
}
