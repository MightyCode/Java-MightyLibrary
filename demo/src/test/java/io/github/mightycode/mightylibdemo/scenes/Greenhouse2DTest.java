package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedGrid;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EGreenhousePhase;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.ESeed;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// Greenhouse2D with its keys, its mouse and its screens (the rules are in GreenhouseLevelTest, without GL)
@MightySceneTest(config = DemoTestConfig.class)
class Greenhouse2DTest {
    private static final int COLUMNS = EBedSize.SMALL.columns();

    private SceneRunner runner;
    private Greenhouse2D scene;
    private GreenhouseLevel level;
    private BedGrid grid;
    private ScreenStack screens;
    private EngineOptions options;

    private void open(SceneRunner runner) {
        this.runner = runner;
        options = runner.engine().engine().options();
        runner.start("Greenhouse2D").untilLoaded();
        scene = assertInstanceOf(Greenhouse2D.class, runner.scene());
        level = scene.level();
        grid = scene.grid();
        screens = scene.screens();
        // Out of the elements: the mouse of the test before
        runner.mouse(1279, 719).frames(2);
    }

    // The engine is kept for the next test, and its player with it
    @AfterEach
    void tearDown() {
        if (options != null) {
            options.resetAll();
            options.confirm();
        }
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).ticks(2);
    }

    private void pass(float seconds) { runner.ticks((int) Math.ceil(seconds * 70)); }

    private Clock game() { return runner.engine().engine().time().game(); }

    private void click(GUI element, int button) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(button, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).frames(2);
    }

    // ---- The grid ----

    @Test
    void aBedIsPlantedThenHarvested(SceneRunner runner) {
        open(runner);
        assertEquals(0, grid.selectedBed());
        press(GLFW_KEY_RIGHT, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals(COLUMNS + 1, grid.selectedBed());
        assertEquals(EBedState.GROWING, level.state(COLUMNS + 1));
        pass(ESeed.LETTUCE.growth());
        press(GLFW_KEY_ENTER);
        assertEquals(1, level.stock(ESeed.LETTUCE));

        CommandResult state = runner.execute("greenhouse");
        assertTrue(state.isSuccess(), state.getMessage());
        assertEquals(level.trace(), state.getMessage());
        assertEquals(COLUMNS + 1, state.getData().getInt("selectedBed"));
    }

    @Test
    void theMouseChoosesABedAndNotWhatIsHidden(SceneRunner runner) {
        open(runner);
        GUI third = scene.group().elements().get(3);
        click(third, GLFW_MOUSE_BUTTON_LEFT);
        assertEquals(3, grid.selectedBed());
        assertEquals(EBedState.GROWING, level.state(3));
        // Lines further, at the same place on the screen
        for (int i = 0; i < 5; ++i)
            runner.scroll(0, -1).frames(1);
        click(third, GLFW_MOUSE_BUTTON_LEFT);
        assertEquals(1, level.count(EBedState.GROWING), "above the area: nothing there");
    }

    // The lines out of view are elements as the others for the keys
    @Test
    void theKeysGoThroughEveryLine(SceneRunner runner) {
        open(runner);
        int shown = grid.linesShown();
        press(GLFW_KEY_RIGHT, GLFW_KEY_PAGE_DOWN);
        assertEquals(shown * COLUMNS + 1, grid.selectedBed());
        press(GLFW_KEY_PAGE_DOWN, GLFW_KEY_PAGE_DOWN);
        assertEquals(GreenhouseLevel.BEDS - COLUMNS + 1, grid.selectedBed(), "the last line, same column");
        press(GLFW_KEY_ENTER);
        assertEquals(EBedState.GROWING, level.state(GreenhouseLevel.BEDS - COLUMNS + 1));
        press(GLFW_KEY_PAGE_UP);
        assertEquals(GreenhouseLevel.BEDS - (shown + 1) * COLUMNS + 1, grid.selectedBed());

        runner.keyHold(GLFW_KEY_UP).ticks(200).keyRelease(GLFW_KEY_UP).ticks(2);
        assertEquals(1, grid.selectedBed(), "held, it stops at the end");
    }

    @Test
    void theButtonsAreBesideTheGrid(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_PAGE_DOWN);
        for (int i = 0; i < COLUMNS; ++i)
            press(GLFW_KEY_RIGHT);
        assertInstanceOf(Button.class, scene.group().selected());
        assertEquals(-1, grid.selectedBed());
        press(GLFW_KEY_PAGE_DOWN);
        assertInstanceOf(Button.class, scene.group().selected(), "no bed to go from");
        press(GLFW_KEY_LEFT);
        assertEquals(COLUMNS - 1, grid.selectedBed() % COLUMNS);
    }

    @Test
    void theOptionsChangeTheGrid(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_RIGHT, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        int bed = grid.selectedBed();
        runner.engine().run(() -> options.set(GreenhouseOptions.BED_SIZE, EBedSize.LARGE));
        runner.frames(2);
        assertEquals(EBedSize.LARGE, grid.size());
        assertEquals(bed, grid.selectedBed());
        assertEquals(EBedState.GROWING, level.state(bed), "the same beds");
        press(GLFW_KEY_DOWN);
        assertEquals(bed + EBedSize.LARGE.columns(), grid.selectedBed());

        runner.engine().run(options::revert);
        runner.frames(2);
        assertEquals(EBedSize.SMALL, grid.size());
        assertEquals(bed + EBedSize.LARGE.columns(), grid.selectedBed());
    }

    // ---- The season ----

    @Test
    void theSeasonEndsOnItsResult(SceneRunner runner) {
        runner.engine().run(() -> runner.engine().engine().options().set(GreenhouseOptions.SEASON, 60));
        open(runner);
        press(GLFW_KEY_ENTER);
        pass(60);
        assertEquals(EGreenhousePhase.RESULT, level.phase());
        MenuScreen result = assertInstanceOf(MenuScreen.class, screens.top());
        assertEquals("The season is over", result.title());
        press(GLFW_KEY_ESCAPE);
        assertSame(result, screens.top(), "to be answered");
        press(GLFW_KEY_ENTER);
        assertTrue(screens.isEmpty());
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        assertEquals(GreenhouseLevel.BEDS, level.count(EBedState.EMPTY), "the press planted nothing");
    }

    @Test
    void thePauseStopsTheSeason(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_ENTER, GLFW_KEY_ESCAPE);
        Screen pause = screens.top();
        assertInstanceOf(MenuScreen.class, pause);
        assertTrue(game().isPaused());
        String trace = level.trace();
        pass(10);
        assertEquals(trace, level.trace());
        press(GLFW_KEY_ENTER);
        assertTrue(screens.isEmpty());
        assertEquals(0, grid.selectedBed());
        pass(1);
        assertNotEquals(trace, level.trace());
    }
}
