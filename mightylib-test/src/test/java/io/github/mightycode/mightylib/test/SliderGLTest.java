package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EOrientation;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.Slider;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * The value of a slider: dragged by the mouse (a click on the bar brings the handle there, the value is the place of
 * the middle of the handle, kept in the bar), moved by steps by the two directions of its axis in a group, rounded to
 * its precision; the parts its style draws. The mouse is read in the world of the reference camera.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class SliderGLTest {
    private static final float EPSILON = 1e-4f;
    // 210 x 50 (or 50 x 210) from (100, 100), a handle of 10 along the bar: its middle goes from 105 to 305
    private static final float LEFT = 100f, TOP = 100f, LENGTH = 210f, THICKNESS = 50f, HANDLE = 10f;
    private static final float FIRST = 105f, LAST = 305f, MIDDLE = 125f;

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final SliderStyle style = new SliderStyle().setHandleSize(HANDLE, 20f);
        final Slider slider;
        final GUIGroup group;
        final List<Double> heard = new ArrayList<>();

        Fixture(SceneRunner runner, Scene scene, EOrientation orientation, Vector2f cameraPosition) {
            this.runner = runner;
            this.scene = scene;
            boolean horizontal = orientation == EOrientation.HORIZONTAL;
            Camera2D camera = new Camera2D(scene.context().getWindow().getInfo(), cameraPosition);
            group = new GUIGroup(scene.context()).setKeyRepeat(0.5f, 0.1f);
            slider = group.add(new Slider(scene.context(), style, orientation, 0, 10, camera)
                    .setPosition(LEFT, TOP)
                    .setSize(horizontal ? LENGTH : THICKNESS, horizontal ? THICKNESS : LENGTH)
                    .onChange(heard::add));
        }

        void update(float seconds) {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                group.update(seconds);
            }
        }

        void update() {
            update(0f);
        }

        void press(float x, float y) {
            runner.mouse(x, y).mouseHold(GLFW_MOUSE_BUTTON_LEFT);
            update();
        }

        void mouse(float x, float y) {
            runner.mouse(x, y);
            update();
        }

        void release() {
            runner.mouseRelease(GLFW_MOUSE_BUTTON_LEFT);
            update();
        }

        void key(int key) {
            runner.key(key, 1);
            update();
            update();
        }

        void assertValue(double expected) {
            assertEquals(expected, slider.getCurrentValue(), EPSILON);
        }
    }

    private static void withSlider(SceneRunner runner, EOrientation orientation, Vector2f cameraPosition,
                                   Consumer<Fixture> test) {
        inScene(runner, scene -> {
            runner.mouse(20f, 400f).frames(2);
            Fixture fixture;
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture = new Fixture(runner, scene, orientation, cameraPosition);
            }
            try {
                test.accept(fixture);
            } finally {
                runner.releaseInputs();
                try (Views.Scope ignored = Views.enter(scene)) {
                    fixture.group.unload();
                    fixture.style.unload();
                }
            }
        });
    }

    @Test
    void aClickOnTheBarBringsTheHandleAndDragsIt(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            fixture.assertValue(0);
            fixture.press(205, MIDDLE);
            assertTrue(fixture.slider.isGettingDragged());
            fixture.assertValue(5);
            fixture.mouse(155, 400);
            fixture.assertValue(2.5);
            fixture.mouse(900, MIDDLE);
            fixture.assertValue(10);
            fixture.mouse(-50, MIDDLE);
            fixture.assertValue(0);
            fixture.mouse(165, MIDDLE);
            fixture.release();
            assertFalse(fixture.slider.isGettingDragged());
            fixture.mouse(285, MIDDLE);
            fixture.assertValue(3);
            assertEquals(5, fixture.heard.size(), "each change once");

            // Beside the slider, then moved over it: no drag
            fixture.press(205, 90);
            fixture.mouse(205, MIDDLE);
            fixture.assertValue(3);
            fixture.release();
        });
    }

    @Test
    void aVerticalSliderFollowsTheMouseDownItsBar(SceneRunner runner) {
        withSlider(runner, EOrientation.VERTICAL, new Vector2f(), fixture -> {
            fixture.press(MIDDLE, FIRST);
            fixture.assertValue(0);
            fixture.mouse(MIDDLE, 255);
            fixture.assertValue(7.5);
            fixture.mouse(400, LAST);
            fixture.assertValue(10);
        });
    }

    @Test
    void theDragEndsWhenTheFocusOrTheSliderGoes(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            fixture.press(205, MIDDLE);
            Object owner = new Object();
            fixture.scene.context().getInputManager().focus().request(owner);
            runner.mouseRelease(GLFW_MOUSE_BUTTON_LEFT);
            fixture.mouse(255, MIDDLE);
            assertFalse(fixture.slider.isGettingDragged());
            fixture.scene.context().getInputManager().focus().release(owner);
            fixture.mouse(285, MIDDLE);
            fixture.assertValue(5);

            fixture.press(105, MIDDLE);
            fixture.slider.setEnabled(false);
            assertFalse(fixture.slider.isGettingDragged());
            fixture.mouse(205, MIDDLE);
            fixture.slider.setEnabled(true);
            fixture.mouse(255, MIDDLE);
            fixture.assertValue(0);
            fixture.release();
        });
    }

    @Test
    void theDirectionsOfItsAxisMoveItByAStep(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            assertEquals(0.5, fixture.slider.getStep(), EPSILON, "a twentieth");
            fixture.key(GLFW_KEY_RIGHT);
            fixture.assertValue(0.5);
            fixture.key(GLFW_KEY_LEFT);
            fixture.key(GLFW_KEY_LEFT);
            fixture.key(GLFW_KEY_UP);
            fixture.assertValue(0);
            assertEquals(List.of(0.5, 0.0), fixture.heard, "nothing at the end");

            // Held: a step at the press, one after the delay, one at each interval
            fixture.slider.setStep(2);
            runner.hold(MenuActions.RIGHT);
            fixture.update();
            fixture.assertValue(2);
            fixture.update(0.65f);
            fixture.assertValue(6);
            fixture.update(2f);
            fixture.assertValue(10);
            runner.release(MenuActions.RIGHT);
            fixture.update();

            // Inverted: the handle goes the way of the direction, the value down
            fixture.slider.invertMinMax().setValue(4);
            fixture.key(GLFW_KEY_RIGHT);
            fixture.assertValue(2);
            assertThrows(IllegalArgumentException.class, () -> fixture.slider.setStep(-1));
        });
        withSlider(runner, EOrientation.VERTICAL, new Vector2f(), fixture -> {
            fixture.key(GLFW_KEY_DOWN);
            fixture.key(GLFW_KEY_DOWN);
            fixture.key(GLFW_KEY_UP);
            fixture.key(GLFW_KEY_RIGHT);
            fixture.assertValue(0.5);
        });
    }

    @Test
    void theValueOfThePlayerIsRoundedToThePrecision(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            fixture.slider.setMaxPrecision(0);
            assertEquals(0, fixture.slider.getMaxPrecision());
            fixture.press(179, MIDDLE);
            fixture.assertValue(4);
            fixture.slider.setMaxPrecision(1);
            fixture.mouse(179, MIDDLE);
            fixture.assertValue(3.7);
            fixture.release();

            // A step smaller than the precision would never leave the value
            fixture.slider.setMaxPrecision(0).setValue(4);
            fixture.key(GLFW_KEY_LEFT);
            fixture.assertValue(3);
        });
    }

    @Test
    void aValueSetIsKeptBetweenTheBoundsAndNotTold(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            fixture.slider.setValue(42);
            fixture.assertValue(10);
            fixture.slider.setValue(-3);
            fixture.assertValue(0);
            fixture.slider.setValue(2.5).invertMinMax();
            assertEquals(10.0, fixture.slider.getMinValue());
            assertEquals(0.0, fixture.slider.getMaxValue());
            fixture.assertValue(2.5);
            fixture.slider.setValue(42);
            fixture.assertValue(10);
            assertEquals(List.of(), fixture.heard);
            fixture.press(155, MIDDLE);
            fixture.assertValue(7.5);
            assertThrows(IllegalArgumentException.class, () -> new Slider(fixture.scene.context(), fixture.style,
                    EOrientation.HORIZONTAL, 1, 1, new Camera2D(fixture.scene.context().getWindow().getInfo(),
                    new Vector2f())));
        });
    }

    // A reference camera moved by 50 pixels: the bar is 50 pixels further left on the screen
    @Test
    void theMouseIsReadInTheWorldOfTheReferenceCamera(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(50f, 0f), fixture -> {
            fixture.press(155, MIDDLE);
            fixture.assertValue(5);
        });
    }

    @Test
    void theStyleDrawsTheBarTheFillAndTheHandle(SceneRunner runner) {
        withSlider(runner, EOrientation.HORIZONTAL, new Vector2f(), fixture -> {
            List<String> drawn = new ArrayList<>();
            fixture.style.setBar(new Drawn("bar", drawn)).setFill(new Drawn("fill", drawn))
                    .setHandle(new Drawn("handle", drawn)).setBarThickness(4);
            fixture.slider.setValue(5);
            fixture.update();
            fixture.slider.display();
            assertEquals(List.of("bar 100 123 210 4 HOVERED", "fill 100 123 105 4 HOVERED",
                    "handle 200 115 10 20 HOVERED"), drawn);

            drawn.clear();
            fixture.press(105, MIDDLE);
            fixture.mouse(105, 400);
            fixture.slider.display();
            assertEquals("handle 100 115 10 20 PRESSED", drawn.get(2));
        });
    }

    private static final class Drawn implements IGUIDrawable {
        private final String name;
        private final List<String> drawn;

        Drawn(String name, List<String> drawn) {
            this.name = name;
            this.drawn = drawn;
        }

        @Override
        public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
            drawn.add(name + " " + Math.round(x) + " " + Math.round(y) + " " + Math.round(width) + " "
                    + Math.round(height) + " " + state);
        }

        @Override
        public void unload() {
            // Nothing drawn for real
        }
    }
}
