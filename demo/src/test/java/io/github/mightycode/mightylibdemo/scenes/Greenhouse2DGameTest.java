package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhouseOptions;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedGrid;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.CatalogScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedSize;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EGreenhousePhase;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.ESeed;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseOptionsScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.OrdersScreen;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.function.IntConsumer;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * A whole season of Greenhouse2D by each device alone, from its start to the menu of the demo: the options and their
 * confirmation in the pause, the catalog, the sheet of a bed, the harvest, the orders, the result, another season.
 */
@MightySceneTest(config = DemoTestConfig.class)
class Greenhouse2DGameTest {
    private static final int LETTUCES = 6, CARROTS = 2;

    private SceneRunner runner;
    private GreenhouseLevel level;
    private BedGrid grid;
    private ScreenStack screens;
    private EngineOptions options;

    private void open(SceneRunner runner) {
        this.runner = runner;
        options = runner.engine().engine().options();
        options.set(GreenhouseOptions.SEASON, 60);
        runner.start("Greenhouse2D").untilLoaded();
        Greenhouse2D scene = assertInstanceOf(Greenhouse2D.class, runner.scene());
        level = scene.level();
        grid = scene.grid();
        screens = scene.screens();
        runner.mouse(1279, 719).ticks(2);
    }

    @AfterEach
    void tearDown() {
        if (options != null) {
            options.resetAll();
            options.confirm();
        }
    }

    private void until(EBedState state, int bed) {
        for (int i = 0; i < 70 * 30 && level.state(bed) != state; ++i)
            runner.ticks(1);
        assertEquals(state, level.state(bed));
    }

    private void assertSeasonOver() {
        for (int i = 0; i < 70 * 61 && level.phase() == EGreenhousePhase.SEASON; ++i)
            runner.ticks(1);
        runner.ticks(2);
        MenuScreen result = assertInstanceOf(MenuScreen.class, screens.top());
        assertEquals(1, screens.screens().size());
        assertTrue(result.message().startsWith(level.coins() + " coins of "), result.message());
    }

    private void assertAnotherSeason() {
        assertTrue(screens.isEmpty());
        assertEquals(EGreenhousePhase.SEASON, level.phase());
        assertEquals(GreenhouseLevel.START_COINS, level.coins());
        assertEquals(GreenhouseLevel.BEDS, level.count(EBedState.EMPTY));
    }

    private void assertLeft() {
        for (int i = 0; i < 200 && runner.scene() instanceof Greenhouse2D; ++i)
            runner.frames(1);
        assertFalse(runner.scene() instanceof Greenhouse2D);
    }

    // ---- With directions ----

    // The keys, or the buttons of a gamepad
    private static final class Directions {
        final int up, down, left, right, validate, back, pause, details, catalog, orders;
        final IntConsumer press;

        Directions(IntConsumer press, int up, int down, int left, int right, int validate, int back, int pause,
                   int details, int catalog, int orders) {
            this.press = press;
            this.up = up;
            this.down = down;
            this.left = left;
            this.right = right;
            this.validate = validate;
            this.back = back;
            this.pause = pause;
            this.details = details;
            this.catalog = catalog;
            this.orders = orders;
        }

        void press(int... keys) {
            for (int key : keys)
                press.accept(key);
        }
    }

    private void downTo(Directions device, Predicate<GUI> wanted) {
        for (int i = 0; i < 80 && !wanted.test(screens.top().group().selected()); ++i)
            device.press(device.down);
        assertTrue(wanted.test(screens.top().group().selected()));
    }

    private void choose(Directions device, String entry) {
        MenuScreen menu = assertInstanceOf(MenuScreen.class, screens.top());
        for (int i = 0; i < 10 && !menu.menu().selected().label().equals(entry); ++i)
            device.press(device.down);
        assertEquals(entry, menu.menu().selected().label());
        device.press(device.validate);
    }

    private static boolean isLabelled(GUI element, String start) {
        return element instanceof Button && ((Button) element).label().startsWith(start);
    }

    private static boolean isBedSize(GUI element) {
        return element instanceof ValueSelector && ((ValueSelector<?>) element).getSelected() instanceof EBedSize;
    }

    private void play(Directions device) {
        device.press(device.pause);
        float left = level.secondsLeft();
        choose(device, "Options");
        assertInstanceOf(GreenhouseOptionsScreen.class, screens.top());
        downTo(device, Greenhouse2DGameTest::isBedSize);
        device.press(device.right);
        downTo(device, element -> isLabelled(element, "Apply"));
        device.press(device.validate);
        assertInstanceOf(ConfirmOptionsScreen.class, screens.top());
        device.press(device.up, device.validate, device.back);
        choose(device, "Resume");
        assertTrue(screens.isEmpty());
        assertEquals(EBedSize.LARGE, grid.size());
        assertEquals(left, level.secondsLeft(), 0.1f, "no time went by");

        for (int i = 0; i < LETTUCES; ++i)
            device.press(device.validate, device.right);
        device.press(device.catalog);
        assertInstanceOf(CatalogScreen.class, screens.top());
        device.press(device.down, device.validate);
        assertEquals(ESeed.CARROT, level.hand());
        device.press(device.validate, device.right, device.validate, device.details);
        BedScreen sheet = assertInstanceOf(BedScreen.class, screens.top());
        assertEquals(LETTUCES + CARROTS - 1, sheet.bed());
        assertEquals(LETTUCES + CARROTS, level.count(EBedState.GROWING));

        until(EBedState.RIPE, LETTUCES - 1);
        device.press(device.back);
        for (int i = 0; i < CARROTS; ++i)
            device.press(device.left);
        for (int i = 0; i < LETTUCES; ++i)
            device.press(device.validate, device.left);
        assertEquals(LETTUCES, level.stock(ESeed.LETTUCE));
        assertEquals(0, grid.selectedBed());

        device.press(device.orders);
        assertInstanceOf(OrdersScreen.class, screens.top());
        downTo(device, element -> isLabelled(element, "Sell"));
        int coins = level.coins();
        device.press(device.validate);
        assertEquals(coins + LETTUCES * ESeed.LETTUCE.sale(), level.coins());
        device.press(device.back, device.catalog, device.up, device.validate, device.validate);
        assertEquals(ESeed.LETTUCE, level.planted(0));

        assertSeasonOver();
        choose(device, "Again");
        assertAnotherSeason();
        device.press(device.pause);
        choose(device, "Leave");
        assertLeft();
    }

    @Test
    void theKeyboardAlone(SceneRunner runner) {
        open(runner);
        play(new Directions(key -> runner.key(key, 1).ticks(2), GLFW_KEY_UP, GLFW_KEY_DOWN, GLFW_KEY_LEFT,
                GLFW_KEY_RIGHT, GLFW_KEY_ENTER, GLFW_KEY_ESCAPE, GLFW_KEY_ESCAPE, GLFW_KEY_E, GLFW_KEY_C, GLFW_KEY_O));
    }

    @Test
    void aGamepadAlone(SceneRunner runner) {
        open(runner);
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.ticks(1);
            play(new Directions(button -> {
                gamepad.simulateButton(button, 1);
                runner.ticks(2);
            }, Gamepad.BUTTON_DPAD_UP, Gamepad.BUTTON_DPAD_DOWN, Gamepad.BUTTON_DPAD_LEFT, Gamepad.BUTTON_DPAD_RIGHT,
                    Gamepad.BUTTON_SOUTH, Gamepad.BUTTON_EAST, Gamepad.BUTTON_START, Gamepad.BUTTON_WEST,
                    Gamepad.BUTTON_NORTH, Gamepad.BUTTON_BACK));
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.ticks(1);
        }
    }

    // ---- With the mouse ----

    private void click(GUI element, int button) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(button, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).ticks(2);
    }

    // Once a panel stopped sliding, as a player who aims. A menu writes the one under the mouse between ">" and "<"
    private DrawnTexts.Entry text(String words) {
        runner.ticks(12).frames(2);
        for (DrawnTexts.Entry entry : runner.engine().engine().drawnTexts().last()) {
            if (entry.text().equals(words) || entry.text().equals("> " + words + " <"))
                return entry;
        }
        return null;
    }

    private void click(String words) {
        DrawnTexts.Entry entry = text(words);
        assertNotNull(entry, words);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, entry.x() + entry.width() / 2, entry.y() + entry.height() / 2).ticks(2);
    }

    private GUI bed(int number) { return ((Greenhouse2D) runner.scene()).group().elements().get(number); }

    @Test
    void theMouseAlone(SceneRunner runner) {
        open(runner);
        click("Pause");
        float left = level.secondsLeft();
        click("Options");
        assertInstanceOf(GreenhouseOptionsScreen.class, screens.top());
        runner.mouse(300, 300).ticks(1);
        for (int i = 0; i < 40 && text("Beds") == null; ++i)
            runner.scroll(0, -1).ticks(1);
        click(screens.top().group().elements().stream().filter(Greenhouse2DGameTest::isBedSize).findFirst()
                .orElseThrow(), GLFW_MOUSE_BUTTON_LEFT);
        click("Apply");
        assertInstanceOf(ConfirmOptionsScreen.class, screens.top());
        click("Keep");
        click("Back");
        click("Resume");
        assertTrue(screens.isEmpty());
        assertEquals(EBedSize.LARGE, grid.size());
        assertEquals(left, level.secondsLeft(), 0.1f, "no time went by");

        for (int i = 0; i < LETTUCES; ++i)
            click(bed(i), GLFW_MOUSE_BUTTON_LEFT);
        click("Catalog");
        click(((CatalogScreen) screens.top()).group().elements().get(ESeed.CARROT.ordinal()), GLFW_MOUSE_BUTTON_LEFT);
        assertEquals(ESeed.CARROT, level.hand());
        for (int i = 0; i < CARROTS; ++i)
            click(bed(LETTUCES + i), GLFW_MOUSE_BUTTON_LEFT);
        click(bed(0), GLFW_MOUSE_BUTTON_RIGHT);
        BedScreen sheet = assertInstanceOf(BedScreen.class, screens.top());
        assertEquals(0, sheet.bed());

        // From the sheet for the first one
        until(EBedState.RIPE, LETTUCES - 1);
        click(sheet.action(), GLFW_MOUSE_BUTTON_LEFT);
        click("Close");
        assertTrue(screens.isEmpty());
        for (int i = 1; i < LETTUCES; ++i)
            click(bed(i), GLFW_MOUSE_BUTTON_LEFT);
        assertEquals(LETTUCES, level.stock(ESeed.LETTUCE));

        click("Orders (" + level.orders().size() + ")");
        assertInstanceOf(OrdersScreen.class, screens.top());
        int coins = level.coins();
        click("Sell the stock +" + level.stockValue());
        assertEquals(coins + LETTUCES * ESeed.LETTUCE.sale(), level.coins());
        click("Close");

        assertSeasonOver();
        click("Again");
        assertAnotherSeason();
        click("Pause");
        click("Leave");
        assertLeft();
    }
}
