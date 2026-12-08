package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.function.Consumer;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * A text field driven by the mouse and the keyboard: a click in it takes the focus and places the cursor, the typed
 * text goes in it, Enter submits and gives the focus back, a click elsewhere gives it back; its background, hint,
 * selection and cursor show what it is. Inputs simulated by the runner, the field updated in their tick.
 */
@MightySceneTest(config = SceneRunnerTest.Config.class)
class TextFieldGLTest {
    // The field: from (100, 100), 400 x 40; its text starts 8 pixels from its left side
    private static final float X = 100f, Y = 100f, WIDTH = 400f, HEIGHT = 40f;
    private static final float MIDDLE_Y = Y + HEIGHT / 2f;

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final TextField field;

        Fixture(SceneRunner runner, Scene scene, TextField field) {
            this.runner = runner;
            this.scene = scene;
            this.field = field;
        }

        // One tick with the inputs given before, the field updated in it
        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                field.update();
            }
        }

        // Released at the next tick: the next click is a new press
        void click(float x, float y) {
            runner.click(GLFW_MOUSE_BUTTON_1, x, y);
            update();
            update();
        }

        void type(String text) {
            runner.text(text);
            update();
        }

        void key(int key) {
            runner.key(key, 1);
            update();
        }
    }

    private static void withField(SceneRunner runner, Consumer<Fixture> test) {
        inScene(runner, scene -> {
            TextField field;
            try (Views.Scope ignored = Views.enter(scene)) {
                field = new TextField(scene.context(), X, Y, WIDTH, HEIGHT, EngineResources.DEFAULT_FONT, 20f);
            }
            try {
                test.accept(new Fixture(runner, scene, field));
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    field.unload();
                }
            }
        });
    }

    @Test
    void aClickGivesTheFocusTheTextIsTypedAndEnterSubmits(SceneRunner runner) {
        withField(runner, fixture -> {
            TextField field = fixture.field;
            // Typed without focus: nothing
            fixture.type("lost");
            assertEquals("", field.getText());
            assertFalse(field.hasFocus());

            fixture.click(X + WIDTH / 2f, MIDDLE_Y);
            assertTrue(field.hasFocus(), "clicked");

            fixture.type("hello");
            assertEquals("hello", field.getText());
            assertTrue(field.isChanged());
            fixture.update();
            assertFalse(field.isChanged(), "only at the tick of the change");

            fixture.key(GLFW_KEY_ENTER);
            assertTrue(field.isSubmitted());
            assertEquals(GLFW_KEY_ENTER, field.getLeftWith());
            assertFalse(field.hasFocus(), "given back by Enter");
            assertEquals("hello", field.getText());
        });
    }

    @Test
    void aClickElsewhereGivesTheFocusBack(SceneRunner runner) {
        withField(runner, fixture -> {
            fixture.click(X + 20f, MIDDLE_Y);
            assertTrue(fixture.field.hasFocus());

            // Below the field
            fixture.click(X + 20f, Y + HEIGHT + 30f);
            assertFalse(fixture.field.hasFocus(), "click outside");
            assertFalse(fixture.field.isSubmitted());
        });
    }

    @Test
    void theClickPlacesTheCursorInTheText(SceneRunner runner) {
        withField(runner, fixture -> {
            TextField field = fixture.field;
            field.setText("hello");
            assertFalse(field.isChanged(), "setText is not a change");

            // At the start of the text: the cursor before the first letter
            fixture.click(X + 8f, MIDDLE_Y);
            fixture.type("A");
            assertEquals("Ahello", field.getText());

            // Far right of the field, after the text: the cursor at the end
            fixture.click(X + WIDTH - 4f, MIDDLE_Y);
            fixture.type("Z");
            assertEquals("AhelloZ", field.getText());
        });
    }

    @Test
    void theMouseOverTheFieldSelectsIt(SceneRunner runner) {
        withField(runner, fixture -> {
            runner.mouse(X + 10f, MIDDLE_Y);
            fixture.update();
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                assertTrue(fixture.field.GUIMouseSelected(), "over the field");
            }

            runner.mouse(X - 10f, MIDDLE_Y);
            fixture.update();
            try (Views.Scope ignored = Views.enter(fixture.scene)) {
                assertFalse(fixture.field.GUIMouseSelected(), "beside the field");
            }
        });
    }

    @Test
    void theBackgroundHintSelectionAndCursorShow(SceneRunner runner) {
        withField(runner, fixture -> {
            TextField field = fixture.field;
            CapturedDrawing idle = runner.captureDrawing(field::display);
            assertTrue(idle.drawnPixels() > 1000, "the background drawn");

            field.setHint("name");
            CapturedDrawing hinted = runner.captureDrawing(field::display);
            assertDifferent(idle, hinted, "hint shown while empty");

            field.setText("some text");
            CapturedDrawing withText = runner.captureDrawing(field::display);
            assertDifferent(hinted, withText, "text in place of the hint");

            fixture.click(X + WIDTH / 2f, MIDDLE_Y);
            assertTrue(field.hasFocus());
            CapturedDrawing focused = runner.captureDrawing(field::display);
            assertDifferent(withText, focused, "focused background");

            // Shift+Home: the text before the cursor selected (Ctrl+A depends on the layout of the keyboard)
            runner.keyHold(GLFW_KEY_LEFT_SHIFT);
            fixture.update();
            fixture.key(GLFW_KEY_HOME);
            runner.keyRelease(GLFW_KEY_LEFT_SHIFT);
            fixture.update();
            CapturedDrawing selected = runner.captureDrawing(field::display);
            assertDifferent(focused, selected, "selection shown");

            // Clicked after the end of the text: the whole text was selected, replaced by what is typed
            fixture.type("X");
            assertEquals("X", field.getText());
        });
    }

    @Test
    void theFieldStaysOnTheScreenWhateverTheCameraOfTheWorld(SceneRunner runner) {
        CapturedDrawing[] onScreen = new CapturedDrawing[1];
        withField(runner, fixture -> onScreen[0] = runner.captureDrawing(fixture.field::display));

        // A world of 16 pixels per unit, moved and zoomed before the field is made: the field is on the screen camera
        Camera2D world = runner.scene().camera2D();
        world.setPixelsPerUnit(16);
        world.setPos(new Vector2f(5, 3));
        world.setZoomLevel(2);
        try {
            withField(runner, fixture -> {
                CapturedDrawing drawn = runner.captureDrawing(fixture.field::display);
                ImageComparison comparison = ImageComparison.compare(onScreen[0].image(), drawn.image());
                assertTrue(comparison.matches(), "the same picture: " + comparison.describe());

                fixture.click(X + 20f, MIDDLE_Y);
                assertTrue(fixture.field.hasFocus(), "clicked on the screen");
            });
        } finally {
            world.setPixelsPerUnit(1);
            world.setZoomLevel(1);
            world.setPos(new Vector2f(0, 0));
        }
    }

    private static void assertDifferent(CapturedDrawing before, CapturedDrawing after, String what) {
        ImageComparison comparison = ImageComparison.compare(before.image(), after.image());
        assertFalse(comparison.matches(), what + ": the same picture");
    }
}
