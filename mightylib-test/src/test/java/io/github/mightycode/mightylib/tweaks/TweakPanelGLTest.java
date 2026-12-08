package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

/**
 * The panel of the debug window of the tweaks driven by the mouse and the keyboard of its window: a checkbox clicked,
 * a slider pressed and dragged along its bar, the reset button of a value changed, the fields of a vector submitted
 * by Enter, a refused value named in the status line, the filter typed. The panel in the window of the scene of the
 * kit, updated in the tick of the inputs; the tweaks of a group of the test.
 */
@MightySceneTest(config = TweakPanelGLTest.Config.class)
class TweakPanelGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString());
        }
    }

    private static final float WIDTH = 560f, HEIGHT = 680f;

    // Rows sorted by identifier: debug, gravity, speed
    private static final int DEBUG_ROW = 0, GRAVITY_ROW = 1, SPEED_ROW = 2;

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final TweakPanel panel;
        final BoolTweak debug;
        final Vector2Tweak gravity;
        final FloatTweak speed;

        Fixture(SceneRunner runner, Scene scene, TweakGroup group) {
            this.runner = runner;
            this.scene = scene;
            debug = group.boolValue("debug", false);
            gravity = group.vector2Value("gravity", 0f, -10f);
            speed = group.floatValue("speed", 15f).range(0f, 40f).step(0.5f);
            panel = new TweakPanel(scene.context(), WIDTH, HEIGHT, group::tweaks);
        }

        // One tick with the inputs given before, the panel updated in it
        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                panel.update();
            }
        }

        // Released at the next tick: the next click is a new press
        void click(float x, float y) {
            runner.click(GLFW_MOUSE_BUTTON_1, x, y);
            update();
            update();
        }

        static float controlY(int row) {
            return TweakPanel.RowTop(row) + TweakPanel.CONTROL_TOP + TweakPanel.CONTROL_HEIGHT / 2f;
        }

        // The x of this place of a slider (0 to 1)
        static float sliderX(float fraction) {
            return TweakPanel.PADDING + fraction * (WIDTH - 2 * TweakPanel.PADDING);
        }

        void clickReset(int row) {
            click(WIDTH - TweakPanel.PADDING - TweakPanel.RESET_WIDTH / 2f, TweakPanel.RowTop(row) + 10f);
        }
    }

    private static void withPanel(SceneRunner runner, Consumer<Fixture> test) {
        runner.frames(1);
        Scene scene = runner.scene();
        Fixture fixture;
        TweakGroup group;
        try (Views.Scope ignored = Views.enter(scene)) {
            group = Tweaks.group("panel");
            fixture = new Fixture(runner, scene, group);
        }
        try {
            test.accept(fixture);
        } finally {
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture.panel.unload();
                group.close();
            }
        }
    }

    @Test
    void aCheckboxClickedChangesTheValueAndResetGivesBackTheDefault(SceneRunner runner) {
        withPanel(runner, fixture -> {
            assertEquals(3, fixture.panel.model().rows().size());

            fixture.click(TweakPanel.PADDING + TweakPanel.CONTROL_HEIGHT / 2f, Fixture.controlY(DEBUG_ROW));
            assertTrue(fixture.debug.get());
            assertEquals("panel.debug = true", fixture.panel.status());

            // Beside the box: nothing
            fixture.click(TweakPanel.PADDING + 100f, Fixture.controlY(DEBUG_ROW));
            assertTrue(fixture.debug.get());

            fixture.click(TweakPanel.PADDING + TweakPanel.CONTROL_HEIGHT / 2f, Fixture.controlY(DEBUG_ROW));
            assertFalse(fixture.debug.get());
            assertFalse(fixture.debug.isChanged());

            fixture.click(TweakPanel.PADDING + TweakPanel.CONTROL_HEIGHT / 2f, Fixture.controlY(DEBUG_ROW));
            assertTrue(fixture.debug.isChanged());
            fixture.clickReset(DEBUG_ROW);
            assertFalse(fixture.debug.isChanged(), "reset by its button");
            assertFalse(fixture.debug.get());
        });
    }

    @Test
    void aSliderPressedAndDraggedGivesTheNearestStep(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float y = Fixture.controlY(SPEED_ROW);
            fixture.click(Fixture.sliderX(0.25f), y);
            assertEquals(10f, fixture.speed.get(), "pressed at a quarter of the bar");

            // Held and dragged, also beyond the bar and away from it
            fixture.runner.mouse(Fixture.sliderX(0.5f), y);
            fixture.runner.mouseHold(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            fixture.runner.mouse(Fixture.sliderX(0.34f), y + 200f);
            fixture.update();
            assertEquals(13.5f, fixture.speed.get(), "0.34 x 40 = 13.6: the nearest step of 0.5");
            fixture.runner.mouse(WIDTH + 100f, y);
            fixture.update();
            assertEquals(40f, fixture.speed.get());

            // Released: the mouse moves without changing the value
            fixture.runner.mouseRelease(GLFW_MOUSE_BUTTON_1);
            fixture.update();
            fixture.runner.mouse(Fixture.sliderX(0.1f), y);
            fixture.update();
            fixture.update();
            assertEquals(40f, fixture.speed.get());
        });
    }

    @Test
    void theFieldsAreSubmittedByEnterARefusalIsShownAndTheFilterKeepsTheRows(SceneRunner runner) {
        withPanel(runner, fixture -> {
            float y = Fixture.controlY(GRAVITY_ROW);
            // The first of the two fields of the vector: its text replaced (the field was "0")
            fixture.click(TweakPanel.PADDING + 20f, y);
            fixture.runner.key(GLFW_KEY_BACKSPACE, 1);
            fixture.update();
            fixture.runner.text("2.5");
            fixture.update();
            fixture.runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertEquals(2.5f, fixture.gravity.x());
            assertEquals(-10f, fixture.gravity.y());
            assertEquals("panel.gravity = 2.5 -10", fixture.panel.status());

            // A word that is not a number: refused, its reason in the status line, the value kept
            fixture.click(TweakPanel.PADDING + 20f, y);
            fixture.runner.text("x");
            fixture.update();
            fixture.runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertEquals(2.5f, fixture.gravity.x());
            assertTrue(fixture.panel.status().startsWith("panel.gravity: "), fixture.panel.status());

            // The filter, at the top: one row left
            fixture.click(WIDTH / 2f, TweakPanel.PADDING + TweakPanel.FILTER_HEIGHT / 2f);
            fixture.runner.text("spe");
            fixture.update();
            assertEquals(1, fixture.panel.model().rows().size());
            assertSame(fixture.speed, fixture.panel.model().rows().get(0));
        });
    }
}
