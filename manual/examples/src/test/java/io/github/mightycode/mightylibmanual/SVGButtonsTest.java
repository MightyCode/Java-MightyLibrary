package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

// The example of the guide SVG buttons: the mouse hovers and activates a button, never the disabled one
@MightySceneTest(config = SVGButtonsTest.Config.class)
class SVGButtonsTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return SVGButtons.config().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    @Test
    void theMouseHoversAndActivatesTheButtons(SceneRunner runner) {
        runner.start(SVGButtons::new).untilLoaded().frames(3);
        SVGButtons scene = (SVGButtons) runner.scene();
        assertEquals(EGUIState.DISABLED, scene.button(1).state());

        runner.mouse(120, 60).frames(2);
        assertEquals(EGUIState.HOVERED, scene.button(0).state());
        runner.click(GLFW_MOUSE_BUTTON_1, 120, 60).frames(2);
        assertEquals(1, scene.clicks());

        // The disabled one: never activated
        runner.click(GLFW_MOUSE_BUTTON_1, 300, 60).frames(2);
        assertEquals(1, scene.clicks());
        assertEquals(EGUIState.DISABLED, scene.button(1).state());
        // The atlas of the images deletes its objects (page, frame buffer, programs) a frame after the scene left, later
        // than the leak check of the kit (bug noted in the limits of the SVG rendering): its builds ended, left before
        // the check
        runner.engine().loadUntilDone();
        runner.toEmptyScene().frames(2);
    }
}
