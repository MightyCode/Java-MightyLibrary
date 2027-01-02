package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.EIconPlace;
import io.github.mightycode.mightylib.graphics.gui.ETextOverflow;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.test.BatchPictures.inScene;
import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/**
 * A menu of texts driven by the keyboard, the mouse and one player: one entry always selected, its action run once and
 * last, the clicks beside the rows ignored, the hidden entries without a hole, the sounds and the listener. Inputs
 * simulated by the runner, the menu updated in their tick.
 */
@MightySceneTest(config = TextMenuGLTest.Config.class)
class TextMenuGLTest {
    private static final InputAction CLICK = InputAction.of("textmenu:click");
    private static final InputAction UP = InputAction.of("textmenu:up");
    private static final InputAction DOWN = InputAction.of("textmenu:down");
    private static final InputAction ENTER = InputAction.of("textmenu:enter");
    private static final InputAction LESS = InputAction.of("textmenu:less");
    private static final InputAction MORE = InputAction.of("textmenu:more");

    // The center of the first row; rows of 200 x 30, 40 apart
    private static final float X = 300f, Y = 100f, SPACING = 40f, WIDTH = 200f, HEIGHT = 30f;
    // No time goes by for the repeat, unless a test says so
    private static final float NO_TIME = 0f;

    private static final SoundData MOVE = new SoundData("move", "sounds/move.wav");
    private static final SoundData VALIDATE = new SoundData("validate", "sounds/validate.wav");
    // What the menu asked to the service of sound since the start of the test
    private static final List<SoundData> PLAYED = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get().addPlugin(new IPlugin() {
                @Override
                public String namespace() {
                    return "textmenu";
                }

                @Override
                public void register(EngineRegistry registry) {
                    registry.inputs().action(CLICK, new InputSimple(GLFW_MOUSE_BUTTON_1, EInputType.Mouse));
                    registry.inputs().action(UP, new InputSimple(GLFW_KEY_UP, EInputType.Keyboard));
                    registry.inputs().action(DOWN, new InputSimple(GLFW_KEY_DOWN, EInputType.Keyboard));
                    registry.inputs().action(ENTER, new InputSimple(GLFW_KEY_ENTER, EInputType.Keyboard));
                    registry.inputs().action(LESS, new InputSimple(GLFW_KEY_J, EInputType.Keyboard));
                    registry.inputs().action(MORE, new InputSimple(GLFW_KEY_K, EInputType.Keyboard));
                    HeardSounds.Wrap(registry, PLAYED::add);
                }
            });
        }
    }

    private static final class Fixture {
        final SceneRunner runner;
        final Scene scene;
        final TextMenu menu;
        final TextMenuEntry play, options, quit;
        // The actions run, in order
        final List<String> done = new ArrayList<>();
        boolean unloaded;

        Fixture(SceneRunner runner, Scene scene) {
            this.runner = runner;
            this.scene = scene;
            menu = new TextMenu(scene.context());
            menu.setPosition(X, Y).setSpacing(SPACING).setRowSize(WIDTH, HEIGHT)
                    .setupActions(UP, DOWN, ENTER).setClickActions(CLICK)
                    .setMoveSound(MOVE).setValidateSound(VALIDATE);
            play = menu.add("Play", () -> done.add("play"));
            options = menu.add("Options", () -> done.add("options"));
            quit = menu.add("Quit");
        }

        void in(Runnable code) {
            try (Views.Scope ignored = Views.enter(scene)) {
                code.run();
            }
        }

        // One tick with the inputs given before, the menu updated in it
        void update(float seconds) {
            runner.frames(1);
            in(() -> menu.update(seconds));
        }

        void update() {
            update(NO_TIME);
        }

        void key(int key) {
            runner.key(key, 1);
            update();
        }

        void mouseOnRow(int row) {
            runner.mouse(X, Y + SPACING * row);
            update();
        }

        void clickOnRow(int row) {
            runner.click(GLFW_MOUSE_BUTTON_1, X, Y + SPACING * row);
            update();
        }

        void unload() {
            unloaded = true;
            menu.unload();
        }
    }

    // The test with a menu of three entries, the mouse away from it
    private static void withMenu(SceneRunner runner, Consumer<Fixture> test) {
        inScene(runner, scene -> {
            runner.mouse(20f, 400f).frames(2);
            PLAYED.clear();
            Fixture fixture;
            try (Views.Scope ignored = Views.enter(scene)) {
                fixture = new Fixture(runner, scene);
            }
            try {
                test.accept(fixture);
            } finally {
                if (!fixture.unloaded)
                    fixture.in(fixture::unload);
            }
        });
    }

    @Test
    void theFirstEntryIsSelectedFromTheStart(SceneRunner runner) {
        withMenu(runner, fixture -> {
            assertSame(fixture.play, fixture.menu.selected());
            assertEquals(EGUIState.HOVERED, fixture.play.state(), "before the first update");
            assertEquals(EGUIState.NORMAL, fixture.options.state());
            assertEquals(List.of(fixture.play, fixture.options, fixture.quit), fixture.menu.entries());

            fixture.update();
            assertEquals(EGUIState.HOVERED, fixture.play.state());
            assertNull(fixture.menu.activated());
            assertEquals(List.of(), PLAYED, "nothing moved");
        });
    }

    @Test
    void theActionsMoveTheSelectionAndRepeatWhileHeld(SceneRunner runner) {
        withMenu(runner, fixture -> {
            TextMenu menu = fixture.menu.setKeyRepeat(0.5f, 0.1f);
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.options, menu.selected());
            assertEquals(EGUIState.NORMAL, fixture.play.state());
            fixture.key(GLFW_KEY_UP);
            // Released in between, or the second press would be the first one held
            fixture.update();
            fixture.key(GLFW_KEY_UP);
            assertSame(fixture.quit, menu.selected(), "loops");

            menu.setLooping(false);
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.quit, menu.selected(), "stops at the end");
            assertEquals(List.of(MOVE, MOVE, MOVE), PLAYED);

            // Held: a step at the press, one after the delay, one at each interval
            runner.keyHold(GLFW_KEY_UP);
            fixture.update(0.1f);
            assertSame(fixture.options, menu.selected());
            fixture.update(0.4f);
            assertSame(fixture.options, menu.selected());
            fixture.update(0.15f);
            assertSame(fixture.play, menu.selected());
            runner.keyRelease(GLFW_KEY_UP);
            fixture.update(1f);
            assertSame(fixture.play, menu.selected());
        });
    }

    @Test
    void leftAndRightAreToldToTheSelectedEntryOnly(SceneRunner runner) {
        withMenu(runner, fixture -> {
            List<EDirection> told = new ArrayList<>();
            fixture.options.onSide(told::add);
            fixture.key(GLFW_KEY_RIGHT);
            assertSame(fixture.play, fixture.menu.selected(), "an entry without listener keeps the selection");
            assertEquals(List.of(), told);

            fixture.key(GLFW_KEY_DOWN);
            PLAYED.clear();
            fixture.key(GLFW_KEY_LEFT);
            fixture.key(GLFW_KEY_RIGHT);
            assertEquals(List.of(EDirection.Left, EDirection.Right), told);
            assertSame(fixture.options, fixture.menu.selected());
            assertEquals(List.of(), PLAYED, "nor sound");
            assertEquals(List.of(), fixture.done, "nor action");

            fixture.key(GLFW_KEY_ENTER);
            fixture.clickOnRow(1);
            assertEquals(List.of("options", "options"), fixture.done, "validated as any entry");
            assertEquals(2, told.size());

            fixture.options.onSide(null);
            fixture.key(GLFW_KEY_LEFT);
            assertEquals(2, told.size());
        });
    }

    @Test
    void leftAndRightHeldRepeatAtTheirOwnPace(SceneRunner runner) {
        withMenu(runner, fixture -> {
            List<EDirection> told = new ArrayList<>();
            fixture.play.onSide(told::add);
            // The one of Up and Down leaves them alone
            fixture.menu.setKeyRepeat(0.1f, 0.01f);
            runner.keyHold(GLFW_KEY_RIGHT);
            fixture.update(0.1f);
            fixture.update(0.45f);
            assertEquals(1, told.size(), "the press, then the delay");
            fixture.update(0.1f);
            assertEquals(2, told.size());
            fixture.update(0.3f);
            assertEquals(3, told.size());
            runner.keyRelease(GLFW_KEY_RIGHT);
            fixture.update(1f);
            assertEquals(3, told.size());

            fixture.menu.setSideKeyRepeat(0.1f, 0.1f);
            runner.keyHold(GLFW_KEY_RIGHT);
            fixture.update(NO_TIME);
            fixture.update(0.25f);
            assertEquals(6, told.size());
            runner.keyRelease(GLFW_KEY_RIGHT);
            fixture.update();
        });
    }

    @Test
    void theSidesFollowTheActionsOfTheGame(SceneRunner runner) {
        withMenu(runner, fixture -> {
            List<EDirection> told = new ArrayList<>();
            fixture.play.onSide(told::add);
            // Kept by setupActions, whatever the order
            fixture.menu.setSideActions(LESS, MORE).setupActions(UP, DOWN, ENTER);
            fixture.key(GLFW_KEY_J);
            fixture.key(GLFW_KEY_K);
            fixture.key(GLFW_KEY_RIGHT);
            assertEquals(List.of(EDirection.Left, EDirection.Right), told);
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.options, fixture.menu.selected());

            fixture.key(GLFW_KEY_UP);
            fixture.menu.setSideActions(null, null);
            fixture.key(GLFW_KEY_J);
            assertEquals(2, told.size());
        });
    }

    @Test
    void aSideCanUnloadTheMenu(SceneRunner runner) {
        withMenu(runner, fixture -> {
            fixture.play.onSide(direction -> fixture.unload());
            fixture.key(GLFW_KEY_RIGHT);
            assertTrue(fixture.unloaded);
            assertNull(fixture.menu.activated());
        });
    }

    @Test
    void withoutActionsOfTheGameThoseOfTheEngineAreRead(SceneRunner runner) {
        withMenu(runner, fixture -> {
            TextMenu[] made = new TextMenu[1];
            fixture.in(() -> made[0] = new TextMenu(fixture.scene.context()).setPosition(X, Y).setSpacing(SPACING)
                    .setRowSize(WIDTH, HEIGHT).setKeyRepeat(0.5f, 0.1f));
            TextMenu menu = made[0];
            try {
                fixture.in(() -> {
                    menu.add("A");
                    menu.add("B");
                });
                TextMenuEntry first = menu.entries().get(0), second = menu.entries().get(1);
                runner.keyHold(GLFW_KEY_DOWN).frames(1);
                fixture.in(() -> menu.update(NO_TIME));
                assertSame(second, menu.selected());
                // Held: it stops at the end; pressed again, it goes round
                runner.frames(1);
                fixture.in(() -> menu.update(2f));
                assertSame(second, menu.selected());
                runner.keyRelease(GLFW_KEY_DOWN).frames(1);
                fixture.in(() -> menu.update(NO_TIME));
                runner.key(GLFW_KEY_DOWN, 1).frames(1);
                fixture.in(() -> menu.update(NO_TIME));
                assertSame(first, menu.selected());

                runner.key(GLFW_KEY_ENTER, 1).frames(1);
                fixture.in(() -> menu.update(NO_TIME));
                assertSame(first, menu.activated());
                runner.click(GLFW_MOUSE_BUTTON_1, X, Y + SPACING).frames(1);
                fixture.in(() -> menu.update(NO_TIME));
                assertSame(second, menu.activated());
            } finally {
                fixture.in(menu::unload);
            }
        });
    }

    @Test
    void theActionOfTheEntryRunsOnceWhenValidated(SceneRunner runner) {
        withMenu(runner, fixture -> {
            runner.keyHold(GLFW_KEY_ENTER);
            fixture.update();
            assertEquals(List.of("play"), fixture.done);
            assertSame(fixture.play, fixture.menu.activated());
            assertEquals(EGUIState.PRESSED, fixture.play.state());
            fixture.update();
            assertEquals(List.of("play"), fixture.done, "held: once");
            assertNull(fixture.menu.activated());
            runner.keyRelease(GLFW_KEY_ENTER);
            fixture.update();
            assertEquals(List.of(VALIDATE), PLAYED);

            // Without action: read by activated
            fixture.key(GLFW_KEY_UP);
            fixture.key(GLFW_KEY_ENTER);
            assertSame(fixture.quit, fixture.menu.activated());
            assertEquals(List.of("play"), fixture.done);

            // At the release
            fixture.menu.setTrigger(EInputState.Released).select(fixture.options);
            fixture.key(GLFW_KEY_ENTER);
            assertNull(fixture.menu.activated());
            fixture.update();
            assertSame(fixture.options, fixture.menu.activated());
            assertEquals(List.of("play", "options"), fixture.done);
            assertThrows(IllegalArgumentException.class, () -> fixture.menu.setTrigger(EInputState.Press));
        });
    }

    @Test
    void anActionCanUnloadTheMenu(SceneRunner runner) {
        withMenu(runner, fixture -> {
            List<String> order = new ArrayList<>();
            fixture.menu.onSelectionChanged(entry -> order.add(entry.label()));
            fixture.options.setAction(() -> {
                order.add("unload");
                fixture.unload();
            });
            fixture.update();
            runner.key(GLFW_KEY_DOWN, 1).key(GLFW_KEY_ENTER, 1);
            fixture.update();
            assertTrue(fixture.unloaded);
            assertEquals(List.of("Options", "unload"), order, "the action last");
            assertEquals(List.of(MOVE, VALIDATE), PLAYED);
        });
    }

    @Test
    void aClickValidatesTheRowUnderTheMouseOnly(SceneRunner runner) {
        withMenu(runner, fixture -> {
            fixture.clickOnRow(1);
            assertEquals(List.of("options"), fixture.done);
            assertSame(fixture.options, fixture.menu.selected());

            // Below the menu, between two rows, beside the column: nothing, the selection stays
            fixture.clickOnRow(3);
            runner.click(GLFW_MOUSE_BUTTON_1, X, Y + SPACING * 0.5f);
            fixture.update();
            runner.click(GLFW_MOUSE_BUTTON_1, X + WIDTH * 0.5f + 5f, Y + SPACING);
            fixture.update();
            assertEquals(List.of("options"), fixture.done);
            assertSame(fixture.options, fixture.menu.selected());
            assertEquals(EGUIState.HOVERED, fixture.options.state(), "a click elsewhere does not press it");

            // The mouse left on a row, the keyboard elsewhere: a click takes the row under it
            fixture.mouseOnRow(0);
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.options, fixture.menu.selected());
            fixture.clickOnRow(0);
            assertEquals(List.of("options", "play"), fixture.done);

            // A disabled row
            fixture.options.setEnabled(false);
            fixture.clickOnRow(1);
            assertEquals(List.of("options", "play"), fixture.done);
            assertSame(fixture.play, fixture.menu.selected());
        });
    }

    @Test
    void theMouseAtRestLeavesTheSelectionToTheKeyboard(SceneRunner runner) {
        withMenu(runner, fixture -> {
            fixture.mouseOnRow(2);
            assertSame(fixture.quit, fixture.menu.selected());
            assertEquals(List.of(MOVE), PLAYED);

            fixture.key(GLFW_KEY_UP);
            fixture.update();
            assertSame(fixture.options, fixture.menu.selected(), "the mouse did not move");
            assertEquals(EGUIState.NORMAL, fixture.quit.state(), "a single entry shown selected");

            // Out of the menu: the selection stays
            runner.mouse(20f, 400f);
            fixture.update();
            assertSame(fixture.options, fixture.menu.selected());

            fixture.menu.setMouse(null);
            fixture.mouseOnRow(0);
            fixture.clickOnRow(0);
            assertSame(fixture.options, fixture.menu.selected(), "no mouse");
            assertEquals(List.of(), fixture.done);
        });
    }

    @Test
    void aHiddenEntryLeavesNoHoleAndADisabledOneIsSkipped(SceneRunner runner) {
        withMenu(runner, fixture -> {
            // Quit takes the second row
            fixture.options.setVisible(false);
            assertFalse(fixture.options.isVisible());
            fixture.clickOnRow(1);
            assertSame(fixture.quit, fixture.menu.activated());
            fixture.clickOnRow(2);
            assertNull(fixture.menu.activated());

            fixture.options.setVisible(true).setEnabled(false);
            assertEquals(EGUIState.DISABLED, fixture.options.state());
            fixture.key(GLFW_KEY_UP);
            assertSame(fixture.play, fixture.menu.selected());
            fixture.key(GLFW_KEY_DOWN);
            assertSame(fixture.quit, fixture.menu.selected());
            assertFalse(fixture.menu.select(fixture.options));

            // The selected entry disabled by the code: the previous one is shown selected at once
            fixture.quit.setEnabled(false);
            assertSame(fixture.play, fixture.menu.selected());
            assertEquals(EGUIState.HOVERED, fixture.play.state());
            fixture.play.setVisible(false);
            assertNull(fixture.menu.selected());
            fixture.key(GLFW_KEY_ENTER);
            assertNull(fixture.menu.activated());
        });
    }

    @Test
    void theListenerHearsEveryChangeAndTheSoundsTheMoves(SceneRunner runner) {
        withMenu(runner, fixture -> {
            List<String> heard = new ArrayList<>();
            fixture.menu.onSelectionChanged(entry -> heard.add(entry == null ? "none" : entry.label()));
            fixture.update();
            assertEquals(List.of(), heard, "not the one the menu opens with");

            fixture.key(GLFW_KEY_DOWN);
            assertEquals(List.of("Options"), heard);
            assertEquals(List.of(MOVE), PLAYED);

            // By the code: told at the next update, without a sound
            assertTrue(fixture.menu.select(fixture.quit));
            fixture.quit.setLabel("Leave");
            fixture.update();
            assertEquals(List.of("Options", "Leave"), heard);
            fixture.play.setEnabled(false);
            fixture.options.setEnabled(false);
            fixture.quit.setEnabled(false);
            fixture.update();
            fixture.update();
            assertEquals(List.of("Options", "Leave", "none"), heard);
            assertEquals(List.of(MOVE), PLAYED);

            fixture.menu.setMoveSound(null);
            fixture.play.setEnabled(true);
            fixture.quit.setEnabled(true);
            fixture.key(GLFW_KEY_DOWN);
            assertEquals(List.of(MOVE), PLAYED);
        });
    }

    @Test
    void aMenuReadsTheInputsOfItsPlayer(SceneRunner runner) {
        withMenu(runner, fixture -> {
            fixture.menu.setInputs(runner.player(1).inputs()).setMouse(null);
            runner.player(0).press(DOWN, 1);
            fixture.update();
            assertSame(fixture.play, fixture.menu.selected(), "another player");

            runner.player(1).press(DOWN, 1);
            fixture.update();
            assertSame(fixture.options, fixture.menu.selected());
            runner.player(1).press(ENTER, 1);
            fixture.update();
            assertEquals(List.of("options"), fixture.done);
        });
    }

    @Test
    void theRowsAreAsWideAsTheWidestLabelWithItsDecoration(SceneRunner runner) {
        withMenu(runner, fixture -> {
            TextMenu menu = fixture.menu.setRowSize(0, 0).setFontSize(20f).setAlignment(ETextAlignment.Left);
            assertEquals(ETextAlignment.Left, menu.style().textAlign());
            fixture.mouseOnRow(2);

            // Beside "Play", in the width of "> Options <": on the row, from the left side
            float width = widthOf(fixture, "> Options <");
            assertPointed(fixture, X + width - 2f, 0, true);
            assertPointed(fixture, X + width + 2f, 0, false);
            assertPointed(fixture, X - 2f, 0, false);

            menu.setAlignment(ETextAlignment.Right);
            assertPointed(fixture, X - width + 2f, 0, true);
            assertPointed(fixture, X - width - 2f, 0, false);
            assertPointed(fixture, X + 2f, 0, false);

            // A shorter label, a style given without decoration, its padding counted
            fixture.options.setLabel("Opt");
            ButtonStyle style = new ButtonStyle().setPadding(10, 0, 20, 0);
            menu.setStyle(style).setAlignment(ETextAlignment.Left);
            assertEquals(ETextAlignment.Center, style.textAlign(), "a style given keeps its own");
            float padded = Math.max(widthOf(fixture, "Play"), widthOf(fixture, "Quit")) + 30f;
            assertPointed(fixture, X + padded - 2f, 0, true);
            assertPointed(fixture, X + padded + 2f, 0, false);
            fixture.in(() -> runner.captureDrawing(menu::display));
        });
    }

    // Draws nothing: where it was asked to, the last time
    private static final class Picture implements IGUIDrawable {
        float x, y, width, height;
        EGUIState state;
        boolean unloaded;

        @Override
        public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.state = state;
        }

        @Override
        public void unload() {
            unloaded = true;
        }

        void assertAt(float left, EGUIState expected) {
            assertEquals(left, x, 0.01f);
            assertEquals(Y - height * 0.5f, y, 0.01f, "in the middle of the row");
            assertEquals(expected, state);
        }
    }

    @Test
    void thePicturesOfAnEntryStayAgainstItsText(SceneRunner runner) {
        withMenu(runner, fixture -> {
            TextMenu menu = fixture.menu.setRowSize(0, 0).setFontSize(20f).setAlignment(ETextAlignment.Left);
            fixture.options.setVisible(false);
            fixture.quit.setLabel("Q");
            float text = widthOf(fixture, "> Play <"), gap = menu.style().iconGap();
            Picture star = new Picture(), lock = new Picture();
            assertSame(fixture.play, fixture.play.setIconAfter(star, 12, 14));

            // At the same place whether the entry is selected or not, in its state
            fixture.update();
            fixture.in(() -> runner.captureDrawing(menu::display));
            star.assertAt(X + text + gap, EGUIState.HOVERED);
            assertEquals(12, star.width);
            assertEquals(14, star.height);
            menu.select(fixture.quit);
            fixture.update();
            fixture.in(() -> runner.captureDrawing(menu::display));
            star.assertAt(X + text + gap, EGUIState.NORMAL);

            // The row goes to its end
            assertPointed(fixture, X + text + gap + 10f, 0, true);
            assertPointed(fixture, X + text + gap + 14f, 0, false);

            // Both, by alignment: one block with the text, that starts after the first one
            fixture.play.setIconBefore(lock, 20, 10);
            float block = 20 + gap + text + gap + 12;
            fixture.play.setEnabled(false);
            fixture.update();
            CapturedImage[] image = new CapturedImage[1];
            fixture.in(() -> image[0] = runner.captureDrawing(menu::display).image());
            lock.assertAt(X, EGUIState.DISABLED);
            star.assertAt(X + block - 12, EGUIState.DISABLED);
            int first = firstColumn(image[0]);
            assertTrue(first >= X + 20 + gap - 1 && first < X + 20 + gap + 6, "the text at " + first);

            menu.setAlignment(ETextAlignment.Right);
            fixture.in(() -> runner.captureDrawing(menu::display));
            lock.assertAt(X - block, EGUIState.DISABLED);
            star.assertAt(X - 12, EGUIState.DISABLED);
            menu.setAlignment(ETextAlignment.Center);
            fixture.in(() -> runner.captureDrawing(menu::display));
            lock.assertAt(X - block * 0.5f, EGUIState.DISABLED);
            star.assertAt(X + block * 0.5f - 12, EGUIState.DISABLED);

            // Alone, without label nor gap; then taken away
            fixture.play.setLabel("").setIconBefore(null, 0, 0);
            fixture.in(() -> runner.captureDrawing(menu::display));
            star.assertAt(X - 6, EGUIState.DISABLED);
            fixture.play.setIconAfter(null, 0, 0);
            star.state = null;
            fixture.in(() -> runner.captureDrawing(menu::display));
            assertNull(star.state);

            assertThrows(IllegalArgumentException.class, () -> fixture.play.setIconAfter(star, -1, 5));
            fixture.play.setIconAfter(star, 12, 14);
            fixture.in(fixture::unload);
            assertFalse(star.unloaded, "it belongs to the game");
        });
    }

    // The first column of the first row where something is drawn
    private static int firstColumn(CapturedImage image) {
        int background = image.rgb(5, 5);
        for (int x = 0; x < image.width(); ++x) {
            for (int y = Math.round(Y - SPACING / 2); y < Y + SPACING / 2; ++y) {
                if (image.rgb(x, y) != background)
                    return x;
            }
        }
        return -1;
    }

    private static float widthOf(Fixture fixture, String text) {
        float[] width = new float[1];
        fixture.in(() -> {
            Text measured = new Text();
            measured.setReferenceCamera(Views.current().screenCamera2D());
            measured.setFontSize(20f);
            width[0] = measured.measureWidth(text);
            measured.unload();
        });
        return width[0];
    }

    // The mouse moved there from the last row (selected): whether it selects the first entry
    private static void assertPointed(Fixture fixture, float x, int row, boolean expected) {
        fixture.menu.select(fixture.quit);
        fixture.runner.mouse(20f, 400f);
        fixture.update();
        fixture.runner.mouse(x, Y + SPACING * row);
        fixture.update();
        assertSame(expected ? fixture.play : fixture.quit, fixture.menu.selected(), "at x = " + x);
    }

    @Test
    void aRowOfTheWidthOfItsLabelIsNeverCut(SceneRunner runner) {
        withMenu(runner, fixture -> {
            TextMenu menu = fixture.menu.setAlignment(ETextAlignment.Left).setRowSize(0, 0);
            menu.style().setTextOverflow(ETextOverflow.ELLIPSIS).setIcon(new Picture()).setIconSize(9.3f, 7f)
                    .setIconPlace(EIconPlace.RIGHT).setPadding(3.7f, 0, 1.3f, 0);
            // The widest entry: a label cut would bring its picture closer
            Picture star = new Picture();
            fixture.options.setIconAfter(star, 12, 14);
            for (int size = 7; size < 40; ++size) {
                menu.setFontSize(size);
                fixture.update();
                fixture.in(() -> runner.captureDrawing(menu::display));
                float expected = X + 3.7f + widthOf(fixture, "> Options <") * size / 20f + menu.style().iconGap();
                assertEquals(expected, star.x, 0.01f, "at the size " + size);
            }
        });
    }

    @Test
    void anEntryIsSetApartByItsSpace(SceneRunner runner) {
        withMenu(runner, fixture -> {
            assertEquals(0f, fixture.quit.spaceBefore());
            fixture.quit.setSpaceBefore(50f);
            fixture.mouseOnRow(1);
            assertSame(fixture.options, fixture.menu.selected(), "the rows above stay");
            fixture.mouseOnRow(2);
            assertSame(fixture.options, fixture.menu.selected(), "in the space");
            runner.mouse(X, Y + SPACING * 2 + 50f);
            fixture.update();
            assertSame(fixture.quit, fixture.menu.selected());

            // The first entry shown is at the position of the menu, whatever its space
            fixture.play.setVisible(false);
            fixture.options.setVisible(false);
            fixture.mouseOnRow(0);
            assertSame(fixture.quit, fixture.menu.selected());
            assertPointedFirst(fixture);
            assertEquals(0f, fixture.quit.setSpaceBefore(-3f).spaceBefore());
        });
    }

    // Alone in the menu, the entry is on the first row: a click there validates it
    private static void assertPointedFirst(Fixture fixture) {
        fixture.clickOnRow(0);
        assertSame(fixture.quit, fixture.menu.activated());
    }

    @Test
    void anEntryOfAnotherMenuIsRefused(SceneRunner runner) {
        withMenu(runner, fixture -> fixture.in(() -> {
            TextMenu other = new TextMenu(fixture.scene.context());
            TextMenuEntry entry = other.add("Play");
            try {
                assertThrows(IllegalArgumentException.class, () -> fixture.menu.select(entry));
            } finally {
                other.unload();
            }
        }));
    }
}
