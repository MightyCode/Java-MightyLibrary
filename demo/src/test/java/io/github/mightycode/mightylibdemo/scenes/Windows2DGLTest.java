package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.windows.ModesZone;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;

// The zone of the modes of Windows2D: its question, and the display it leaves. Never in exclusive fullscreen, which
// would change the mode of the screen
@MightySceneTest(config = DemoTestConfig.class)
class Windows2DGLTest {
    private WindowContext window;
    private EngineOptions options;

    @BeforeEach
    void setUp(SceneRunner runner) {
        window = runner.engine().engine().contexts().requireMainWindow();
        options = runner.engine().engine().options();
        runner.start(Windows2D::new).untilLoaded().ticks(2);
    }

    @AfterEach
    void tearDown(SceneRunner runner) {
        runner.toEmptyScene();
        options.resetAll();
        options.confirm();
    }

    // The scene is updated under the question: it is opened once
    @Test
    void theChangeOfAnOptionIsAskedAboutOnceThenOutlivesTheScene(SceneRunner runner) {
        boolean decorated = window.getDisplay().isDecorated();
        runner.key(ModesZone.BORDER, 1).ticks(2);
        assertNotEquals(decorated, window.getDisplay().isDecorated());

        options.set(EngineOptionKeys.DISPLAY_MODE, EWindowMode.BORDERLESS);
        runner.ticks(6);
        assertEquals(1, runner.scene().screens().screens().size());
        assertInstanceOf(ConfirmOptionsScreen.class, runner.scene().screens().top());
        runner.key(GLFW_KEY_UP, 1).ticks(3);
        runner.key(GLFW_KEY_ENTER, 1).ticks(3);
        assertTrue(runner.scene().screens().isEmpty());

        runner.toEmptyScene();
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        assertEquals(decorated, window.getDisplay().isDecorated(), "no option: given back");
    }

    @Test
    void theModeOfTheKeysEndsWithTheScene(SceneRunner runner) {
        runner.key(ModesZone.BORDERLESS, 1).ticks(2);
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        assertTrue(options.isDefault(EngineOptionKeys.DISPLAY_MODE));
        runner.toEmptyScene();
        assertEquals(EWindowMode.WINDOWED, window.getDisplay().getMode());
    }
}
