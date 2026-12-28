package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.text.DrawnTexts;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.EControlStatus;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.inputType.Bindings;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.main.GreenhousePlugin;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.CatalogScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseOptionsScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.OrdersScreen;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.function.IntConsumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * The player changes the inputs of a game played in its menus, by each device alone: actions of a second plugin and two
 * of the menus of the engine, in a page of their own. The game and what it writes on the screen follow, and the next run
 * finds the choices again.
 */
@MightySceneTest(config = DemoTestConfig.class)
class GreenhouseControlsTest {
    private static final InputGroup KEYBOARD = InputGroup.of(InputScheme.KEYBOARD_MOUSE);

    private SceneRunner runner;
    private EngineOptions options;
    private Controls controls;
    private ScreenStack screens;

    private void open(SceneRunner runner) {
        this.runner = runner;
        options = runner.engine().engine().options();
        controls = runner.engine().engine().controls();
        runner.start("Greenhouse2D").untilLoaded();
        screens = runner.scene().screens();
        runner.mouse(1279, 719).ticks(2);
    }

    @AfterEach
    void tearDown() {
        if (options != null) {
            options.resetAll();
            options.confirm();
        }
    }

    private static String input(Controls controls, InputAction action, InputGroup group) {
        return controls.entries(action, group).stream().map(Bindings::format).collect(Collectors.joining(" "));
    }

    private String name(InputAction action) { return runner.inputs().text(action); }

    // What the game writes beside the grid, inside its column and above its last message
    private void assertWritten(String line) {
        runner.frames(2);
        List<DrawnTexts.Entry> drawn = runner.engine().engine().drawnTexts().last();
        for (DrawnTexts.Entry entry : drawn) {
            if (!List.of(entry.text().split("\n")).contains(line))
                continue;
            assertTrue(entry.x() + entry.width() <= 1280, line + ": " + entry.x() + " + " + entry.width());
            assertTrue(entry.y() + entry.height() <= 660, line + ": " + entry.y() + " + " + entry.height());
            return;
        }
        fail(line + " not in " + drawn.stream().map(DrawnTexts.Entry::text).collect(Collectors.toList()));
    }

    private void assertToggles(IntConsumer press, int input, Class<? extends Screen> panel) {
        press.accept(input);
        assertInstanceOf(panel, screens.top());
        press.accept(input);
        assertTrue(screens.isEmpty());
    }

    // ---- The page, by directions ----

    private float top(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        return bounds.y;
    }

    // The first one of the catalog, under the title of the page: other pages show the same input
    private GUI catalogCell() {
        boolean inPage = false;
        for (GUI element : screens.top().group().elements()) {
            String label = element instanceof Button ? ((Button) element).label() : "";
            inPage |= label.equals(GreenhousePlugin.KEYS_PAGE);
            if (inPage && label.equals(name(GreenhousePlugin.CATALOG)))
                return element;
        }
        return fail("No cell " + name(GreenhousePlugin.CATALOG));
    }

    private void choose(IntConsumer press, int down, int validate, String entry) {
        MenuScreen menu = assertInstanceOf(MenuScreen.class, screens.top());
        for (int i = 0; i < 10 && !menu.menu().selected().label().equals(entry); ++i)
            press.accept(down);
        assertEquals(entry, menu.menu().selected().label());
        press.accept(validate);
    }

    // From the game to the game: nothing but the inputs of the device
    private void changeCatalog(IntConsumer press, int pause, int down, int left, int validate, int back, int wanted) {
        press.accept(pause);
        choose(press, down, validate, "Options");
        assertInstanceOf(GreenhouseOptionsScreen.class, screens.top());
        GUI cell = catalogCell();
        for (int i = 0; i < 120 && top(screens.top().group().selected()) != top(cell); ++i)
            press.accept(down);
        for (int i = 0; i < 5 && screens.top().group().selected() != cell; ++i)
            press.accept(left);
        assertSame(cell, screens.top().group().selected());
        press.accept(validate);
        assertTrue(runner.inputs().focus().isHeld(), "waits for an input");
        press.accept(wanted);
        press.accept(back);
        choose(press, down, validate, "Resume");
        assertTrue(screens.isEmpty());
    }

    @Test
    void theKeyboardAlone(SceneRunner runner) {
        open(runner);
        IntConsumer press = key -> runner.key(key, 1).ticks(2);
        press.accept(GLFW_KEY_RIGHT);
        assertWritten(name(GreenhousePlugin.CATALOG) + ": catalog");
        assertToggles(press, GLFW_KEY_C, CatalogScreen.class);

        changeCatalog(press, GLFW_KEY_ESCAPE, GLFW_KEY_DOWN, GLFW_KEY_LEFT, GLFW_KEY_ENTER, GLFW_KEY_ESCAPE,
                GLFW_KEY_F8);
        assertEquals("key:F8", input(controls, GreenhousePlugin.CATALOG, KEYBOARD));
        assertWritten("F8: catalog");
        press.accept(GLFW_KEY_C);
        assertTrue(screens.isEmpty(), "no longer the one of the catalog");
        assertToggles(press, GLFW_KEY_F8, CatalogScreen.class);

        // The longest line, with long names
        assertTrue(controls.choose(MenuActions.PREVIOUS_PAGE, KEYBOARD, 0, Bindings.key(GLFW_KEY_LEFT_SHIFT)).isDone());
        assertTrue(controls.choose(MenuActions.NEXT_PAGE, KEYBOARD, 0, Bindings.key(GLFW_KEY_RIGHT_CONTROL)).isDone());
        assertWritten(name(MenuActions.PREVIOUS_PAGE) + " " + name(MenuActions.NEXT_PAGE) + ": view");
    }

    // The button of another action of the game: they exchange theirs
    @Test
    void aGamepadAlone(SceneRunner runner) {
        open(runner);
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            IntConsumer press = button -> {
                gamepad.simulateButton(button, 1);
                runner.ticks(2);
            };
            press.accept(Gamepad.BUTTON_DPAD_RIGHT);
            String north = name(GreenhousePlugin.CATALOG), select = name(GreenhousePlugin.ORDERS);
            assertWritten(north + ": catalog");
            assertWritten(select + ": orders");

            changeCatalog(press, Gamepad.BUTTON_START, Gamepad.BUTTON_DPAD_DOWN, Gamepad.BUTTON_DPAD_LEFT,
                    Gamepad.BUTTON_SOUTH, Gamepad.BUTTON_EAST, Gamepad.BUTTON_BACK);
            assertEquals("button:BACK", input(controls, GreenhousePlugin.CATALOG, InputGroup.GAMEPADS));
            assertEquals("button:NORTH", input(controls, GreenhousePlugin.ORDERS, InputGroup.GAMEPADS));
            assertWritten(select + ": catalog");
            assertWritten(north + ": orders");
            assertToggles(press, Gamepad.BUTTON_BACK, CatalogScreen.class);
            assertToggles(press, Gamepad.BUTTON_NORTH, OrdersScreen.class);
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.ticks(1);
        }
    }

    // ---- Two runs ----

    @Test
    void theNextRunFindsTheChoices(@TempDir Path player) {
        try (TestEngine engine = MightyTest.headless(config(player)).start()) {
            engine.run(() -> {
                Controls first = engine.engine().controls();
                assertTrue(first.choose(GreenhousePlugin.CATALOG, KEYBOARD, 0, Bindings.key(GLFW_KEY_F8)).isDone());
                assertTrue(first.choose(MenuActions.NEXT_PAGE, KEYBOARD, 0, Bindings.key(GLFW_KEY_F9)).isDone());
                // Without it the menus could no longer be used
                assertEquals(EControlStatus.FIXED, first.choose(GreenhousePlugin.CATALOG, KEYBOARD, 0,
                        Bindings.key(GLFW_KEY_ENTER)).status());
            });
        }
        try (TestEngine engine = MightyTest.headless(config(player)).start()) {
            engine.run(() -> {
                Controls second = engine.engine().controls();
                assertEquals("key:F8", input(second, GreenhousePlugin.CATALOG, KEYBOARD));
                assertEquals("key:F9", input(second, MenuActions.NEXT_PAGE, KEYBOARD));
                assertTrue(second.isDefault(GreenhousePlugin.ORDERS));
                assertEquals(List.of(), second.conflicts());
            });
        }
    }

    private static EngineConfig config(Path player) {
        return new DemoTestConfig().get().setPlayerDataFolder(player.toString());
    }
}
