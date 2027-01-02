package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.RollingScreen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * Texts that go up by themselves: their speed, a direction held, Up that stops them, the end, what closes the screen and its sounds, only
 * what is on the screen drawn, the layout of a game, everything given back.
 */
@MightySceneTest(config = RollingScreenGLTest.Config.class, sources = HeardSounds.SCREEN_SOUNDS)
class RollingScreenGLTest {
    private static final float SPEED = 60;
    // Between the speed asked and the one seen after some ticks, in pixels
    private static final float TOLERANCE = 2;
    private static final List<String> HEARD = new ArrayList<>();

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get()
                    .addPlugin(HeardSounds.Plugin("rollingscreen", sound -> HEARD.add(sound.getDataName())));
        }
    }

    // Three parts drawn by the game, one a screen under the other; tells which ones are drawn, and where
    private static final class Blocks extends RollingScreen {
        static final float HEIGHT = 10;
        final List<Integer> drawn = new ArrayList<>();
        final float[] tops = new float[3];
        int placed, ends;

        @Override
        protected void placeContent() {
            ++placed;
            for (int i = 0; i < tops.length; ++i) {
                int block = i;
                place(i * screenCamera2D().getViewHeight() + 0.4f, HEIGHT, top -> {
                    drawn.add(block);
                    tops[block] = top;
                });
            }
        }

        @Override
        protected void onEnd() { ++ends; }
    }

    private static Scene started(SceneRunner runner) {
        runner.start(EmptyTestScene::new).untilLoaded();
        runner.mouse(10, 10).frames(2);
        HEARD.clear();
        return runner.scene();
    }

    private static <S extends RollingScreen> S opened(SceneRunner runner, S screen) {
        runner.scene().screens().open(screen);
        runner.frames(2);
        assertTrue(screen.isLaunched());
        return screen;
    }

    private static RollingScreen credits() {
        return new RollingScreen().setSpeed(SPEED).addTitle("Title").add("One\nTwo").addSpace(300).add("Three")
                .setValidateSound("validate").setBackSound("back");
    }

    // How far it goes in half a second
    private static float moved(SceneRunner runner, RollingScreen screen) {
        float before = screen.scrolled();
        runner.ticks(30);
        return screen.scrolled() - before;
    }

    @Test
    void itGoesUpByItselfAndADirectionHeldDrivesIt(SceneRunner runner) {
        Scene scene = started(runner);
        RollingScreen screen = opened(runner, credits());
        float ticks = 30 * scene.engine().time().fixedDeltaTime();
        assertEquals(SPEED * ticks, moved(runner, screen), TOLERANCE);
        assertEquals(0, scene.engine().time().deltaTime(), "the game is paused meanwhile");

        runner.hold(MenuActions.DOWN);
        assertEquals(6 * SPEED * ticks, moved(runner, screen), 6 * TOLERANCE);
        screen.setHeldFactor(2);
        assertEquals(2 * SPEED * ticks, moved(runner, screen), 2 * TOLERANCE);
        runner.release(MenuActions.DOWN);

        screen.setSpeed(0);
        runner.ticks(1);
        assertEquals(0, moved(runner, screen));

        // Never before its start
        screen.setSpeed(10_000);
        runner.hold(MenuActions.UP);
        runner.ticks(10);
        assertEquals(0, screen.scrolled());
        runner.release(MenuActions.UP);
    }

    // Up held, then released: back by some pixels
    private static void goBack(SceneRunner runner, RollingScreen screen) {
        float before = screen.scrolled();
        runner.hold(MenuActions.UP);
        runner.ticks(10);
        runner.release(MenuActions.UP);
        assertTrue(screen.scrolled() < before, "back from " + before + " to " + screen.scrolled());
        runner.ticks(1);
    }

    @Test
    void upStopsItUntilDownWhenAsked(SceneRunner runner) {
        Scene scene = started(runner);
        RollingScreen screen = opened(runner, credits());
        float ticks = 30 * scene.engine().time().fixedDeltaTime();
        runner.ticks(90);

        // By default, it goes on
        goBack(runner, screen);
        assertEquals(SPEED * ticks, moved(runner, screen), TOLERANCE);

        // The Up of before does not count
        screen.setStopsOnUp(true);
        assertEquals(SPEED * ticks, moved(runner, screen), TOLERANCE);

        goBack(runner, screen);
        assertTrue(screen.scrolled() > 0);
        assertEquals(0, moved(runner, screen));

        // Down held at its usual speed, then it goes up by itself
        runner.hold(MenuActions.DOWN);
        assertEquals(6 * SPEED * ticks, moved(runner, screen), 6 * TOLERANCE);
        runner.release(MenuActions.DOWN);
        runner.ticks(1);
        assertEquals(SPEED * ticks, moved(runner, screen), TOLERANCE);

        // No longer asked: it does not stay stopped
        goBack(runner, screen);
        screen.setStopsOnUp(false);
        assertEquals(SPEED * ticks, moved(runner, screen), TOLERANCE);
    }

    @Test
    void itsEndClosesIt(SceneRunner runner) {
        Scene scene = started(runner);
        RollingScreen screen = opened(runner, credits());
        float half = scene.screenCamera2D().getViewHeight() / 2;
        assertEquals(half + screen.contentHeight(), screen.length(), 0.01f);
        assertTrue(screen.contentHeight() > 300, "the texts and the space");
        screen.setSpeed(10_000);
        runner.frames(20);
        assertTrue(scene.screens().isEmpty());
        assertEquals(List.of(), HEARD, "no sound: the player did nothing");

        // Nothing to show: it does not hold the player
        scene.screens().open(new RollingScreen());
        runner.frames(3);
        assertTrue(scene.screens().isEmpty());
    }

    @Test
    void validatingAClickOrGoingBackClosesItWithItsSound(SceneRunner runner) {
        Scene scene = started(runner);
        opened(runner, credits());
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
        assertTrue(scene.screens().isEmpty());
        assertEquals(List.of("validate"), HEARD);

        opened(runner, credits());
        runner.click(GLFW_MOUSE_BUTTON_LEFT, 20, 20).frames(2);
        assertTrue(scene.screens().isEmpty());
        assertEquals(List.of("validate", "validate"), HEARD);

        opened(runner, credits());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertTrue(scene.screens().isEmpty());
        assertEquals(List.of("validate", "validate", "back"), HEARD);

        // Only its end closes it
        HEARD.clear();
        RollingScreen kept = opened(runner, credits());
        kept.setClosesOnBack(false);
        runner.key(GLFW_KEY_ENTER, 1).frames(2).key(GLFW_KEY_ESCAPE, 1).frames(2);
        assertSame(kept, scene.screens().top());
        assertEquals(List.of(), HEARD);
    }

    @Test
    void onlyWhatIsOnTheScreenIsDrawnAtWholePixels(SceneRunner runner) {
        Scene scene = started(runner);
        float height = scene.screenCamera2D().getViewHeight();
        Blocks blocks = new Blocks();
        blocks.setSpeed(0).setStart(0);
        opened(runner, blocks);
        assertEquals(1, blocks.placed);
        blocks.drawn.clear();
        runner.frames(1);
        assertEquals(List.of(0), blocks.drawn, "the second one starts under the screen");
        assertEquals(0, blocks.tops[0]);
        assertEquals(2 * height + Blocks.HEIGHT, blocks.contentHeight(), 1);

        // Until the first one is out
        blocks.setSpeed(SPEED);
        while (blocks.scrolled() < Blocks.HEIGHT + 1)
            runner.ticks(1);
        blocks.setSpeed(0);
        blocks.drawn.clear();
        runner.frames(1);
        assertEquals(List.of(1), blocks.drawn);
        assertEquals(Math.round(blocks.tops[1]), blocks.tops[1]);
        assertEquals(height - blocks.scrolled(), blocks.tops[1], 1);
    }

    @Test
    void theContentIsPlacedAgainWhenTheSizeOfTheScreenChanges(SceneRunner runner) {
        started(runner);
        Blocks blocks = opened(runner, new Blocks());
        float height = blocks.contentHeight();
        runner.ticks(5);
        assertEquals(1, blocks.placed);
        blocks.screenCamera2D().setZoomLevel(2);
        runner.ticks(5);
        assertEquals(2, blocks.placed);
        assertEquals(height / 2, blocks.contentHeight(), Blocks.HEIGHT);
    }

    @Test
    void theEndIsToldOnceUntilThePlayerBringsItBack(SceneRunner runner) {
        started(runner);
        Blocks blocks = new Blocks();
        blocks.setSpeed(20_000);
        opened(runner, blocks);
        runner.ticks(20);
        assertEquals(1, blocks.ends);
        assertTrue(blocks.isOpen(), "the game closes it when it wants");
        assertEquals(blocks.length(), blocks.scrolled());

        runner.hold(MenuActions.UP);
        runner.ticks(3);
        runner.release(MenuActions.UP);
        runner.ticks(20);
        assertEquals(2, blocks.ends);
    }

    @Test
    void itsTextsAreCenteredFromTheMiddleOfTheScreen(SceneRunner runner) {
        Scene scene = started(runner);
        int width = Math.round(scene.screenCamera2D().getViewWidth());
        int height = Math.round(scene.screenCamera2D().getViewHeight());
        opened(runner, new RollingScreen().setSpeed(0).setTextColor(new Color4f(1, 0, 0, 1)).add("Some words"));
        runner.frames(2);
        CapturedImage image = runner.capture();
        int left = width, right = 0, top = height, bottom = 0;
        for (int y = 0; y < height; ++y) {
            for (int x = 0; x < width; ++x) {
                int color = image.rgb(x, y);
                // The red of the letters, whatever the scene and the veil
                if ((color >> 16 & 0xFF) > 200 && (color & 0xFF) < 100) {
                    left = Math.min(left, x);
                    right = Math.max(right, x);
                    top = Math.min(top, y);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        assertTrue(right > left, "text drawn");
        assertEquals(width / 2f, (left + right) / 2f, width * 0.02f);
        assertTrue(top >= height / 2 && bottom <= height / 2 + height / 12, top + " to " + bottom);
    }

    @Test
    void whatItIsGivenIsChecked(SceneRunner runner) {
        started(runner);
        RollingScreen screen = credits();
        assertEquals(0, screen.length());
        assertThrows(IllegalArgumentException.class, () -> screen.setSpeed(-1));
        assertThrows(IllegalArgumentException.class, () -> screen.setSpeed(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> screen.setHeldFactor(-1));
        assertThrows(IllegalArgumentException.class, () -> screen.setStart(1.1f));
        assertThrows(IllegalArgumentException.class, () -> screen.setFontSize(0));
        assertThrows(IllegalArgumentException.class, () -> screen.addSpace(-1));
        opened(runner, screen);
        assertThrows(IllegalStateException.class, () -> screen.add("Too late"));
    }

    // Two columns, their texts made by the screen
    private static final class Columns extends RollingScreen {
        @Override
        protected void placeContent() {
            Text left = newText().setReference(EDirection.LeftUp).setText("a\nb"), right = newText().setText("c\nd");
            place(left, 10, 0);
            place(right, 200, 0);
        }
    }

    @Test
    void itGivesBackItsTexts(SceneRunner runner) {
        runner.toEmptyScene();
        Map<String, Integer> before = runner.leakSnapshot();
        Scene scene = started(runner);
        opened(runner, credits());
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
        opened(runner, new Columns());
        assertEquals(1, scene.screens().screens().size());
        // Left with the scene
        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }
}
