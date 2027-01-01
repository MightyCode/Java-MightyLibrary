package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoOptions;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.submarine.EDivePhase;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineLevel;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// Submarine2D in its window: what it takes and gives back, the scrolling the player chooses, the pause
@MightySceneTest(config = DemoTestConfig.class)
class Submarine2DTest {
    private SceneRunner runner;

    @BeforeEach
    void emptyScene(SceneRunner runner) {
        this.runner = runner;
        runner.toEmptyScene();
        runner.resetGameTime();
        runner.resetRandom();
    }

    @AfterEach
    void restore() {
        Submarine2D.WINDOW_FACTOR.reset();
        runner.toEmptyScene();
        runner.engine().run(() -> options().reset(DemoOptions.SMOOTH_SCROLLING));
    }

    private EngineOptions options() {
        return runner.engine().engine().options();
    }

    private WindowInfo window() {
        return runner.engine().engine().contexts().getMainWindow().getWindow().getInfo();
    }

    private Submarine2D start() {
        runner.start("Submarine2D").untilLoaded();
        runner.frames(2);
        return assertInstanceOf(Submarine2D.class, runner.scene());
    }

    private void key(int key) {
        runner.key(key, 1);
        runner.frames(2);
    }

    private void smooth(boolean smooth) {
        runner.engine().run(() -> options().set(DemoOptions.SMOOTH_SCROLLING, smooth));
        runner.frames(2);
    }

    @Test
    void theWindowIsGivenBackAsItWas() {
        Vector2i size = window().getVirtualSizeCopy();
        EScaleMode mode = window().getScaleMode();
        Color4f borders = window().getBorderColor();
        ESurfaceResolution resolution = window().getSurfaceResolution();
        smooth(true);

        Submarine2D scene = start();
        assertEquals(new Vector2i(480, 270), window().getVirtualSizeCopy());
        assertEquals(EScaleMode.INTEGER, window().getScaleMode());
        assertEquals(ESurfaceResolution.WINDOW, window().getSurfaceResolution());
        assertEquals(SubmarineLevel.VIEW_WIDTH, scene.camera2D().getViewWidth(), 1e-4f);
        assertEquals(480, scene.screenCamera2D().getViewWidth(), 1e-3f);

        // Left in the middle of a pause, by a command
        key(GLFW_KEY_ESCAPE);
        assertTrue(runner.execute("scene Menu2D").isSuccess());
        runner.untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
        assertEquals(size, window().getVirtualSizeCopy());
        assertEquals(mode, window().getScaleMode());
        assertEquals(borders, window().getBorderColor());
        assertEquals(resolution, window().getSurfaceResolution());
        assertEquals(size.x, runner.scene().screenCamera2D().getViewWidth(), 1e-3f);
        assertFalse(runner.engine().engine().time().game().isPaused());
    }

    @Test
    void thePlayerChoosesTheScrollingInThePause() {
        Submarine2D scene = start();
        assertEquals(ESurfaceResolution.VIRTUAL, window().getSurfaceResolution());

        key(GLFW_KEY_ESCAPE);
        float distance = scene.level().distance();
        assertEquals("Smooth scrolling: off", scene.menus().shown().entries().get(1).label());
        key(GLFW_KEY_DOWN);
        key(GLFW_KEY_SPACE);
        assertTrue(options().get(DemoOptions.SMOOTH_SCROLLING));
        assertEquals(ESurfaceResolution.WINDOW, window().getSurfaceResolution());
        assertEquals("Smooth scrolling: on", scene.menus().shown().entries().get(1).label());
        assertEquals(distance, scene.level().distance(), "the pause goes on behind the choice");

        // Kept for the next time
        runner.toEmptyScene();
        assertEquals(ESurfaceResolution.VIRTUAL, window().getSurfaceResolution());
        start();
        assertEquals(ESurfaceResolution.WINDOW, window().getSurfaceResolution());
    }

    @Test
    void theOtherScenesKeepTheirWindow() {
        ESurfaceResolution before = window().getSurfaceResolution();
        smooth(true);
        assertEquals(before, window().getSurfaceResolution());
    }

    @Test
    void thePauseStopsTheDiveAndRestartBeginsAnother() {
        Submarine2D scene = start();
        SubmarineLevel level = scene.level();
        runner.engine().run(() -> level.placeAt(32));
        runner.frames(30);
        float distance = level.distance();
        assertTrue(distance > 32);

        key(GLFW_KEY_ESCAPE);
        float stopped = level.distance();
        runner.frames(20);
        assertEquals(stopped, level.distance());
        assertEquals(stopped, level.distance(0f), "drawn where it stopped, whatever the part of the tick");

        key(GLFW_KEY_DOWN);
        key(GLFW_KEY_DOWN);
        key(GLFW_KEY_SPACE);
        assertNull(scene.menus().shown());
        assertEquals(EDivePhase.READY, level.phase());
        assertEquals(0, level.distance());
    }

    // No smoothing: the middle of the view is exactly where the level puts it, and wide when it moves back
    @Test
    void theViewGoesWithTheDive() {
        Submarine2D scene = start();
        runner.engine().run(() -> scene.level().placeAt(96));
        runner.frames(1);
        for (int i = 0; i < 40; ++i) {
            runner.frames(1);
            Vector2f center = scene.camera2D().getViewCenter(new Vector2f());
            assertEquals(scene.level().distance() + SubmarineLevel.VIEW_WIDTH / 2, center.x, 1e-3f);
            assertEquals(SubmarineLevel.VIEW_HEIGHT / 2, center.y, 1e-3f);
        }
        runner.engine().run(() -> scene.level().placeAt(170));
        runner.frames(2);
        assertEquals(40, scene.camera2D().getViewWidth(), 1e-3f);
    }

    @Test
    void theWindowTakesTheSizeOfAMeasureThenItsOwn() {
        start();
        Vector2i size = window().getSizeCopy();
        Submarine2D.WINDOW_FACTOR.set(2);
        runner.frames(3);
        assertEquals(new Vector2i(960, 540), window().getSizeCopy());
        assertEquals(2, window().getScaleFactor(), 1e-6f);
        runner.toEmptyScene();
        runner.frames(2);
        assertEquals(size, window().getSizeCopy());
    }
}
