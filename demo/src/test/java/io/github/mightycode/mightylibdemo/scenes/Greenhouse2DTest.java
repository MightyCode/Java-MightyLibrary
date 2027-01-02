package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.achievements.EngineAchievements;
import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhouseAchievements;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedGrid;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.CatalogScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedAct;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EGreenhousePhase;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.Order;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.OrdersScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.Seed;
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
        pass(Seed.LETTUCE.growth());
        press(GLFW_KEY_ENTER);
        assertEquals(1, level.stock(Seed.LETTUCE));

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

    // ---- The panels ----

    @Test
    void theTimeGoesByUnderTwoPanels(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_RIGHT, GLFW_KEY_RIGHT, GLFW_KEY_E);
        BedScreen sheet = assertInstanceOf(BedScreen.class, screens.top());
        assertEquals(2, sheet.bed());
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertInstanceOf(CatalogScreen.class, screens.top());
        assertEquals(2, screens.screens().size());
        float left = level.secondsLeft();
        pass(1);
        assertFalse(game().isPaused());
        assertEquals(left - 1, level.secondsLeft(), 0.05f);

        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals(Seed.CARROT, level.hand());
        assertSame(sheet, screens.top());
        assertSame(sheet.seed(), sheet.group().selected(), "as the player left it");
        press(GLFW_KEY_ESCAPE);
        assertTrue(screens.isEmpty());
        assertEquals(2, grid.selectedBed());
        press(GLFW_KEY_ENTER);
        assertEquals(Seed.CARROT, level.planted(2));
    }

    // The button goes and comes back as the plant grows, the selection with it
    @Test
    void theSheetLivesWithItsBed(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_E);
        BedScreen sheet = assertInstanceOf(BedScreen.class, screens.top());
        assertSame(sheet.action(), sheet.group().selected());
        press(GLFW_KEY_ENTER);
        assertEquals(EBedState.GROWING, level.state(0));
        assertEquals("Growing", sheet.action().label());
        assertFalse(sheet.action().isEnabled());
        assertSame(sheet.seed(), sheet.group().selected(), "disabled under the selection: the next one");

        pass(Seed.LETTUCE.growth());
        assertEquals("Harvest", sheet.action().label());
        assertSame(sheet.seed(), sheet.group().selected());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertEquals(1, level.stock(Seed.LETTUCE));
        assertEquals("Plant: Lettuce -2", sheet.action().label());
        // The action that opened it
        press(GLFW_KEY_E);
        assertTrue(screens.isEmpty());
    }

    // Eight lettuces in stock, more than any order asks for: until one of lettuces comes, whatever the draws
    private OrdersScreen openWithADelivery() {
        for (int bed = 0; bed < 8; ++bed)
            level.act(bed);
        pass(Seed.LETTUCE.growth());
        for (int bed = 0; bed < 8; ++bed)
            level.act(bed);
        for (int second = 0; second < 150 && level.orders().stream().noneMatch(level::canDeliver); ++second)
            pass(1);
        press(GLFW_KEY_O);
        return assertInstanceOf(OrdersScreen.class, screens.top());
    }

    private int selectedOrder(OrdersScreen panel) { return panel.buttons().indexOf(panel.group().selected()); }

    @Test
    void anOrderIsDeliveredFromItsPanel(SceneRunner runner) {
        open(runner);
        OrdersScreen panel = openWithADelivery();
        int index = selectedOrder(panel);
        assertTrue(index >= 0, "the first that can be delivered");
        Order order = level.orders().get(index);
        for (int i = 0; i < level.orders().size(); ++i)
            assertEquals(level.canDeliver(level.orders().get(i)), panel.buttons().get(i).isEnabled());
        int coins = level.coins();
        EngineAchievements achievements = runner.engine().engine().achievements();
        assertTrue(runner.execute("achievement reset --all").isSuccess());
        press(GLFW_KEY_ENTER);
        assertTrue(achievements.isUnlocked(GreenhouseAchievements.FIRST_ORDER));
        assertEquals(1, achievements.value(GreenhouseAchievements.ORDERS));
        assertEquals(coins + order.pays(), level.coins());
        assertEquals(1, level.delivered());
        assertEquals(level.orders().size(), panel.buttons().size());
    }

    @Test
    void anOrderThatEndsLeavesItsPanel(SceneRunner runner) {
        open(runner);
        OrdersScreen panel = openWithADelivery();
        Order order = level.orders().get(selectedOrder(panel));
        pass(level.secondsLeft(order) + 0.1f);
        assertFalse(level.orders().contains(order));
        assertEquals(level.orders().size(), panel.buttons().size());
        assertNotNull(panel.group().selected(), "removed under the selection: another one");
        int coins = level.coins();
        int stock = level.stockValue();
        assertTrue(panel.group().selected().isEnabled());
        assertEquals(-1, selectedOrder(panel), "no other can be delivered: the sale of the stock");
        assertTrue(stock > 0);
        press(GLFW_KEY_ENTER);
        assertEquals(coins + stock, level.coins());
        assertEquals(0, level.stockValue());
        assertSame(panel, screens.top());
    }

    @Test
    void thePauseOpensOverAPanel(SceneRunner runner) {
        open(runner);
        press(GLFW_KEY_C, GLFW_KEY_DOWN);
        CatalogScreen panel = assertInstanceOf(CatalogScreen.class, screens.top());
        GUI selected = panel.group().selected();
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
            assertEquals(2, screens.screens().size());
            assertTrue(game().isPaused());
            gamepad.simulateButton(Gamepad.BUTTON_START, 1);
            runner.frames(2);
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
        assertSame(panel, screens.top());
        assertSame(selected, panel.group().selected());
        assertFalse(game().isPaused());

        runner.loseFocus().frames(2);
        assertInstanceOf(MenuScreen.class, screens.top());
        assertTrue(game().isPaused());
        runner.focusMainWindow().frames(2);
        press(GLFW_KEY_ENTER);
        assertSame(panel, screens.top());
        // Escape closes the panel, and pauses only after
        press(GLFW_KEY_ESCAPE);
        assertTrue(screens.isEmpty());
        press(GLFW_KEY_ESCAPE);
        assertInstanceOf(MenuScreen.class, screens.top());
    }

    @Test
    void aRightClickIsForTheBedUnderTheMouse(SceneRunner runner) {
        open(runner);
        click(scene.group().elements().get(4), GLFW_MOUSE_BUTTON_RIGHT);
        assertEquals(4, assertInstanceOf(BedScreen.class, screens.top()).bed());
        press(GLFW_KEY_ESCAPE);
        runner.click(GLFW_MOUSE_BUTTON_RIGHT, 1270, 700).frames(2);
        assertTrue(screens.isEmpty(), "beside the beds");
    }

    @Test
    void theSeasonClosesItsPanels(SceneRunner runner) {
        runner.engine().run(() -> runner.engine().engine().options().set(GreenhouseOptions.SEASON, 60));
        open(runner);
        press(GLFW_KEY_E, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals(2, screens.screens().size());
        pass(60);
        runner.frames(2);
        assertEquals(1, screens.screens().size());
        assertInstanceOf(MenuScreen.class, screens.top());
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

    // By the rules of the game as they are: each season told with its greenhouse
    @Test
    void aSeasonAtItsGoalWithoutAWitheredPlantIsAnAchievement(SceneRunner runner) {
        runner.engine().run(() -> runner.engine().engine().options().set(GreenhouseOptions.SEASON, 180));
        open(runner);
        assertTrue(runner.execute("achievement reset --all").isSuccess());
        EngineAchievements achievements = runner.engine().engine().achievements();
        playSeason(true);
        assertTrue(level.isGoalReached(), level::trace);
        assertFalse(achievements.isUnlocked(GreenhouseAchievements.GREEN_THUMB), "a plant left to wither");

        press(GLFW_KEY_ENTER);
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        playSeason(false);
        assertTrue(level.isGoalReached(), level::trace);
        assertTrue(achievements.isUnlocked(GreenhouseAchievements.GREEN_THUMB));
    }

    // Lettuces sold as soon as they are ripe, until the goal is well behind, then nothing but the plant left
    private void playSeason(boolean leavesAPlant) {
        while (level.coins() < GreenhouseLevel.GOAL + 20 && level.phase() == EGreenhousePhase.SEASON) {
            int beds = Math.min(20, level.coins() / Seed.LETTUCE.price());
            for (int bed = 0; bed < beds; ++bed)
                assertEquals(EBedAct.PLANTED, level.act(bed));
            pass(Seed.LETTUCE.growth() + 0.1f);
            for (int bed = 0; bed < beds; ++bed)
                assertEquals(EBedAct.HARVESTED, level.act(bed));
            level.sellStock();
        }
        if (leavesAPlant)
            level.act(0);
        pass(level.secondsLeft() + 0.1f);
        assertEquals(EGreenhousePhase.RESULT, level.phase());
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
