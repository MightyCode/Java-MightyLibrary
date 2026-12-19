package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// The example of the guide SVG drawings runs with its file (assets/icons of its jar): the large icon 6 units wide, the
// small still ones drawn through one shared image, the handles hide the sparkle and color the gem, SPACE begins the pulse, P
// pauses; the kit fails the test on an ERROR or a leak
@MightySceneTest(config = SVGIconsTest.Config.class)
class SVGIconsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return SVGIcons.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theIconsAreDrawnChangedAndAnimated(SceneRunner runner) {
        runner.start(SVGIcons::new).untilLoaded().frames(1);
        // The geometries asked by the first draw built on the workers, then the images made from them
        runner.engine().loadUntilDone();
        runner.frames(2);
        runner.engine().loadUntilDone();
        runner.frames(2);
        SVGIcons scene = (SVGIcons) runner.scene();

        assertEquals(6f, scene.large().getWidth());
        assertTrue(scene.large().isReady());
        assertEquals(6, scene.row().size());
        for (SVGRenderer icon : scene.row()) {
            assertTrue(icon.getTextureWidth() > 0, "drawn through an image");
            assertEquals(0f, icon.animation().time(), "the pose of the file, never played");
        }
        assertEquals(0, scene.large().getTextureWidth());
        // One image of the file for the six, none of their own
        JSONArray images = runner.execute("svg atlas").getData().getJSONArray("images");
        int gems = 0;
        for (int i = 0; i < images.length(); ++i) {
            JSONObject image = images.getJSONObject(i);
            if (image.getString("key").startsWith("gem,")) {
                ++gems;
                assertFalse(image.getBoolean("own"), image.toString());
            }
        }
        assertEquals(1, gems, images.toString());

        assertTrue(scene.changed().element("sparkle").isResolved());
        assertFalse(scene.changed().element("sparkle").isVisible());
        assertNotNull(scene.changed().element("gem").getFillColor());
        assertTrue(scene.large().element("sparkle").isVisible());

        // The sparkle turns by itself, the flash waits for the game
        assertTrue(scene.large().animation().isRunning());
        assertEquals(2f, scene.large().animation().getSpeed());
        assertEquals(0, scene.flashes());
        runner.key(GLFW_KEY_SPACE, 1).frames(3);
        assertEquals(1, scene.flashes());

        runner.key(GLFW_KEY_P, 1).frames(2);
        assertTrue(scene.large().animation().isPaused());
        runner.key(GLFW_KEY_P, 1).frames(2);
        assertFalse(scene.large().animation().isPaused());
        // The atlas of the images deletes its objects (page, frame buffer, programs) a frame after the scene left, later
        // than the leak check of the kit (bug noted in the limits of the SVG rendering): left before the check
        runner.toEmptyScene().frames(2);
    }
}
