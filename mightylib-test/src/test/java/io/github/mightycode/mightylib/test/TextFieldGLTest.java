package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputFocus;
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
 * selection and cursor show what it is. In a group, a validation starts the typing and the key that ends it moves the
 * selection. Inputs simulated by the runner, the field updated in their tick.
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
    void aFieldMovedAndResizedIsTheOneMadeThere(SceneRunner runner) {
        CapturedDrawing[] madeThere = new CapturedDrawing[1];
        withField(runner, fixture -> {
            fixture.field.setText("a text longer than the small field");
            fixture.field.setPosition(X + 50f, Y + 100f).setSize(WIDTH / 4f, HEIGHT + 10f);
            madeThere[0] = runner.captureDrawing(fixture.field::display);

            fixture.click(X + 20f, MIDDLE_Y);
            assertFalse(fixture.field.hasFocus(), "no more where it was");
            fixture.click(X + 60f, Y + 145f);
            assertTrue(fixture.field.hasFocus(), "clicked where it is");

            // The typing goes on in the field that moves
            fixture.field.setPosition(X, Y).setSize(WIDTH, HEIGHT);
            fixture.key(GLFW_KEY_END);
            fixture.type("!");
            assertEquals("a text longer than the small field!", fixture.field.getText());
        });
        inScene(runner, scene -> {
            // Under the mouse, its background would be another one
            runner.mouse(20f, 460f).frames(2);
            TextField field;
            try (Views.Scope ignored = Views.enter(scene)) {
                field = new TextField(scene.context(), X + 50f, Y + 100f, WIDTH / 4f, HEIGHT + 10f,
                        EngineResources.DEFAULT_FONT, 20f).setText("a text longer than the small field");
            }
            try {
                CapturedDrawing drawn = runner.captureDrawing(field::display);
                ImageComparison comparison = ImageComparison.compare(madeThere[0].image(), drawn.image());
                assertTrue(comparison.matches(), "the same picture: " + comparison.describe());
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    field.unload();
                }
            }
        });
    }

    // Scrolled out while it is typed in, it lies under the area, where another element may be
    @Test
    void aFieldScrolledOutOfItsAreaIsNotUnderTheMouse(SceneRunner runner) {
        inScene(runner, scene -> {
            runner.mouse(20f, 460f).frames(2);
            GUIGroup group;
            ScrollArea area;
            TextField[] fields = new TextField[3];
            try (Views.Scope ignored = Views.enter(scene)) {
                group = new GUIGroup(scene.context());
                // Two lines of the three fit
                area = group.scrollArea().setBounds(X, Y, WIDTH, 2 * HEIGHT);
                for (int i = 0; i < fields.length; ++i) {
                    TextField field = new TextField(scene.context(), X, Y, WIDTH, HEIGHT,
                            EngineResources.DEFAULT_FONT, 20f);
                    fields[i] = area.add(field, i * HEIGHT, HEIGHT, top -> field.setPosition(X, top));
                }
            }
            Runnable update = () -> {
                runner.frames(1);
                try (Views.Scope ignored = Views.enter(scene)) {
                    group.update(0);
                    group.display();
                }
            };
            try {
                update.run();
                runner.click(GLFW_MOUSE_BUTTON_1, X + 20f, Y + HEIGHT * 1.5f);
                update.run();
                update.run();
                assertTrue(fields[1].hasFocus(), "the second line clicked where it was placed");

                fields[2].requestFocus();
                update.run();
                assertTrue(fields[2].hasFocus());
                assertTrue(area.isShown(fields[2]), "the area follows the typing");
                area.setFirst(0);
                update.run();
                assertFalse(area.isShown(fields[2]));

                runner.click(GLFW_MOUSE_BUTTON_1, X + 20f, Y + HEIGHT * 2.5f);
                update.run();
                update.run();
                assertFalse(fields[2].hasFocus(), "a click below the area is outside");
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    group.unload();
                }
            }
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

    // ---- In a group ----

    // Two fields, one above the other, and nothing else; added from the first or from the last
    private static final class Grouped {
        final SceneRunner runner;
        final Scene scene;
        final GUIGroup group;
        final TextField first, second;

        Grouped(SceneRunner runner, Scene scene, boolean firstAddedFirst) {
            this.runner = runner;
            this.scene = scene;
            group = new GUIGroup(scene.context());
            TextField a = field(firstAddedFirst ? Y : Y + 100f);
            TextField b = field(firstAddedFirst ? Y + 100f : Y);
            first = firstAddedFirst ? a : b;
            second = firstAddedFirst ? b : a;
            group.select(first);
        }

        private TextField field(float y) {
            return group.add(new TextField(scene.context(), X, y, WIDTH, HEIGHT, EngineResources.DEFAULT_FONT, 20f));
        }

        void update() {
            runner.frames(1);
            try (Views.Scope ignored = Views.enter(scene)) {
                group.update(0);
                group.display();
            }
        }

        void key(int key) {
            runner.key(key, 1);
            update();
            update();
        }

        void click(float y) {
            runner.click(GLFW_MOUSE_BUTTON_1, X + 20f, y);
            update();
            update();
        }

        void type(String text) {
            runner.text(text);
            update();
        }

        // The one selected and the one typed in, null for none
        void assertState(TextField selected, TextField typed, String when) {
            assertSame(selected, group.selected(), when);
            assertEquals(typed == first, first.hasFocus(), when + ": first field");
            assertEquals(typed == second, second.hasFocus(), when + ": second field");
        }
    }

    private static void withGroup(SceneRunner runner, boolean firstAddedFirst, Consumer<Grouped> test) {
        inScene(runner, scene -> {
            runner.mouse(20f, 460f).frames(2);
            Grouped fixture;
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture = new Grouped(runner, scene, firstAddedFirst);
            }
            try {
                fixture.update();
                test.accept(fixture);
            } finally {
                try (Views.Scope ignored = Views.enter(scene)) {
                    fixture.group.unload();
                }
                assertFalse(scene.context().getInputManager().focus().isHeld(), "given back by unload");
            }
        });
    }

    @Test
    void inAGroupTheKeyThatEndsTheTypingMovesTheSelection(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            TextField first = fixture.first, second = fixture.second;
            fixture.type("lost");
            fixture.assertState(first, null, "selected only");

            fixture.key(GLFW_KEY_ENTER);
            fixture.assertState(first, first, "validated");
            fixture.type("ab");
            assertEquals("ab", first.getText());
            fixture.key(GLFW_KEY_LEFT);
            fixture.assertState(first, first, "Left moves the cursor");

            fixture.key(GLFW_KEY_ENTER);
            fixture.assertState(first, null, "Enter ends the typing without starting it again");
            fixture.key(GLFW_KEY_ENTER);
            fixture.key(GLFW_KEY_ESCAPE);
            fixture.assertState(first, null, "Escape");

            fixture.key(GLFW_KEY_ENTER);
            fixture.key(GLFW_KEY_DOWN);
            fixture.assertState(second, null, "Down");
            fixture.key(GLFW_KEY_ENTER);
            fixture.key(GLFW_KEY_UP);
            fixture.assertState(first, null, "Up");

            fixture.key(GLFW_KEY_ENTER);
            fixture.key(GLFW_KEY_TAB);
            fixture.assertState(second, null, "Tab");
            fixture.key(GLFW_KEY_ENTER);
            runner.keyHold(GLFW_KEY_LEFT_SHIFT);
            fixture.update();
            fixture.key(GLFW_KEY_TAB);
            runner.keyRelease(GLFW_KEY_LEFT_SHIFT);
            fixture.update();
            fixture.assertState(first, null, "Shift and Tab");
        });
    }

    @Test
    void inAGroupAClickGoesFromAFieldToTheOther(SceneRunner runner) {
        for (boolean order : new boolean[]{true, false}) {
            withGroup(runner, order, fixture -> {
                fixture.click(Y + 20f);
                fixture.assertState(fixture.first, fixture.first, "first clicked");
                fixture.click(Y + 120f);
                fixture.assertState(fixture.second, fixture.second, "second clicked");
                fixture.type("b");
                assertEquals("", fixture.first.getText());
                assertEquals("b", fixture.second.getText());
                fixture.click(Y + 20f);
                fixture.assertState(fixture.first, fixture.first, "first clicked again");
                fixture.click(Y + 300f);
                fixture.assertState(fixture.first, null, "beside the fields");
            });
        }
    }

    @Test
    void inAGroupTheTypingGoesOnAfterAnotherOwnerOfTheInputs(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            fixture.key(GLFW_KEY_ENTER);
            fixture.type("a");

            // The console opened over the field
            InputFocus focus = fixture.scene.context().getInputManager().focus();
            Object console = new Object();
            focus.request(console);
            fixture.type("x");
            fixture.key(GLFW_KEY_DOWN);
            assertEquals("a", fixture.first.getText());
            assertSame(fixture.first, fixture.group.selected());

            focus.release(console);
            fixture.update();
            fixture.type("b");
            fixture.assertState(fixture.first, fixture.first, "closed");
            assertEquals("ab", fixture.first.getText());
        });
    }

    @Test
    void inAGroupADisabledFieldGivesTheFocusBack(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            fixture.key(GLFW_KEY_ENTER);
            fixture.first.setEnabled(false);
            fixture.assertState(fixture.second, null, "disabled while typing");
            fixture.click(Y + 20f);
            fixture.assertState(fixture.second, null, "clicked while disabled");
        });
    }

    @Test
    void theReleaseOfEnterDoesNotStartTheTypingAgain(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            fixture.group.setTrigger(EInputState.Released);
            fixture.key(GLFW_KEY_ENTER);
            fixture.assertState(fixture.first, fixture.first, "released on the field");
            fixture.key(GLFW_KEY_ENTER);
            fixture.assertState(fixture.first, null, "ended by the press, not started by the release");
            fixture.key(GLFW_KEY_ENTER);
            fixture.assertState(fixture.first, fixture.first, "the next one");
        });
    }

    @Test
    void aTypingStartedByTheCodeSelectsTheField(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            fixture.second.requestFocus();
            fixture.update();
            fixture.assertState(fixture.second, fixture.second, "requested");

            fixture.first.requestFocus();
            fixture.update();
            fixture.assertState(fixture.first, fixture.first, "requested during the typing of the other");
            fixture.key(GLFW_KEY_TAB);
            fixture.assertState(fixture.second, null, "Tab goes on from the field");
        });
    }

    @Test
    void whatAFieldToldDoesNotStayOnceItsGroupStops(SceneRunner runner) {
        withGroup(runner, true, fixture -> {
            fixture.key(GLFW_KEY_ENTER);
            runner.key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertTrue(fixture.first.isSubmitted());
            fixture.group.setActive(false);
            assertFalse(fixture.first.isSubmitted());
            assertEquals(-1, fixture.first.getLeftWith());
        });
    }

    @Test
    void aDisabledOrHiddenFieldNeverTypes(SceneRunner runner) {
        withField(runner, fixture -> {
            for (boolean hidden : new boolean[]{false, true}) {
                fixture.field.setEnabled(hidden).setVisible(!hidden);
                fixture.click(X + 20f, MIDDLE_Y);
                assertFalse(fixture.field.hasFocus(), "clicked");
                fixture.field.requestFocus();
                assertFalse(fixture.field.hasFocus(), "requested");
            }
        });
    }
}
