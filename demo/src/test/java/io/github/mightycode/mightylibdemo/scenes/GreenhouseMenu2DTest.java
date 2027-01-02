package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ScrollList;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SlotList;
import io.github.mightycode.mightylib.scenes.screen.AchievementsScreen;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGame;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGames;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.NewGameScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.SeedCatalog;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.WrittenGame;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The menu of the greenhouses with its keys, its mouse and a gamepad, and the way to the game and back (what the lines
// say is in GreenhouseGamesTest, without GL)
@MightySceneTest(config = DemoTestConfig.class)
class GreenhouseMenu2DTest {
    private static final int RESUME = 0, CREATE = 1, PLAY = 2, DELETE = 3, ACHIEVEMENTS = 5;

    private SceneRunner runner;
    private GameSaves saves;
    private GreenhouseMenu2D menu;

    private void with(SceneRunner runner) throws IOException {
        this.runner = runner;
        saves = runner.engine().engine().saves();
        runner.toEmptyScene();
        deleteAll();
    }

    // The engine is kept for the next test, and its player with it
    @AfterEach
    void tearDown() throws IOException {
        if (saves == null)
            return;
        runner.toEmptyScene();
        runner.engine().run(saves::close);
        deleteAll();
    }

    private void deleteAll() throws IOException {
        List<CompletableFuture<Void>> deleted = new ArrayList<>();
        for (String slot : saves.list())
            deleted.add(runner.engine().supply(() -> saves.delete(slot)));
        deleted.forEach(CompletableFuture::join);
    }

    private void put(int number, String title, Instant date) {
        GameSave save = new GameSave();
        GreenhouseGame.Name(save, title);
        GreenhouseLevel level = GreenhouseGame.Open(save, SeedCatalog.OfTheGame(), new SeededRandom(number));
        level.start(180);
        level.act(number % GreenhouseLevel.BEDS);
        GreenhouseGame.Keep(save, level);
        save.summary().setDate(date);
        runner.engine().engine().playerData().write("saves/greenhouse-" + number + ".json", WrittenGame.Json(save).toString())
                .join();
    }

    private void open() {
        runner.start("GreenhouseMenu2D").untilLoaded();
        found();
    }

    // The menu shown now, its list read, the mouse out of its elements
    private void found() {
        menu = assertInstanceOf(GreenhouseMenu2D.class, runner.scene());
        runner.mouse(1279, 719);
        long end = System.nanoTime() + 10_000_000_000L;
        do {
            runner.frames(1);
        } while (menu.games().isReading() && System.nanoTime() - end < 0);
        assertFalse(menu.games().isReading(), "never read");
        runner.frames(2);
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).ticks(2);
    }

    private void click(GUI element) {
        Vector4f bounds = new Vector4f();
        element.bounds(bounds);
        runner.click(GLFW_MOUSE_BUTTON_LEFT, (bounds.x + bounds.z) / 2, (bounds.y + bounds.w) / 2).frames(2);
    }

    private void clickRow(int row) {
        Vector4f bounds = new Vector4f();
        menu.list().bounds(bounds);
        float height = (bounds.w - bounds.y) / menu.list().getVisibleRows();
        runner.click(GLFW_MOUSE_BUTTON_LEFT, bounds.x + 100, bounds.y + (row + 0.5f) * height).frames(2);
    }

    private Button button(int index) { return menu.buttons().get(index); }

    private Greenhouse2D inGame() {
        runner.untilLoaded();
        return assertInstanceOf(Greenhouse2D.class, runner.scene());
    }

    // From the game, by its pause
    private void leaveTheGame() {
        MenuScreen pause = assertInstanceOf(MenuScreen.class, runner.scene().screens().top());
        assertEquals("Pause", pause.title());
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        runner.untilLoaded();
        found();
    }

    @Test
    void aGameFromItsNameToItsDeletionWithTheKeys(SceneRunner runner) throws IOException {
        with(runner);
        open();
        assertFalse(button(RESUME).isEnabled());
        assertSame(button(CREATE), menu.group().selected());
        press(GLFW_KEY_ENTER);
        NewGameScreen name = assertInstanceOf(NewGameScreen.class, menu.screens().top());
        // In the field, whose name proposed is only a hint
        press(GLFW_KEY_UP, GLFW_KEY_ENTER);
        assertTrue(name.name().hasFocus());
        runner.text("Glass palace, too long for its line").ticks(2);
        assertEquals("Glass palace, too long f", name.name().getText());
        press(GLFW_KEY_ENTER);

        Greenhouse2D game = inGame();
        assertTrue(game.screens().isEmpty(), "a new game starts at once");
        press(GLFW_KEY_RIGHT, GLFW_KEY_ENTER);
        assertEquals(EBedState.GROWING, game.level().state(1));
        press(GLFW_KEY_ESCAPE);
        String left = game.level().trace();
        leaveTheGame();

        assertEquals(1, menu.games().lines().size());
        assertTrue(button(RESUME).isEnabled());
        assertSame(button(RESUME), menu.group().selected(), "the obvious one");
        assertEquals("Continue: Glass palace, too long f", button(RESUME).label());
        press(GLFW_KEY_ENTER);
        game = inGame();
        runner.ticks(2);
        assertEquals(left, game.level().trace());
        leaveTheGame();

        press(GLFW_KEY_LEFT);
        assertSame(menu.list(), menu.group().selected());
        press(GLFW_KEY_ENTER);
        assertEquals("greenhouse-1", menu.chosenSlot());
        assertSame(button(PLAY), menu.group().selected());
        press(GLFW_KEY_DOWN);
        assertSame(button(DELETE), menu.group().selected());
        press(GLFW_KEY_ENTER);
        MenuScreen question = assertInstanceOf(MenuScreen.class, menu.screens().top());
        assertTrue(question.title().contains("Glass palace"), question::title);
        // Kept, the entry selected at first
        press(GLFW_KEY_ENTER);
        assertTrue(menu.screens().isEmpty());
        assertTrue(saves.exists("greenhouse-1"));
        press(GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertFalse(saves.exists("greenhouse-1"));
        assertEquals(List.of(), menu.games().lines());
        assertFalse(button(DELETE).isEnabled());
        found();
        assertFalse(button(RESUME).isEnabled());
        assertNotNull(menu.group().selected());
        press(GLFW_KEY_ESCAPE);
        runner.untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    @Test
    void theAchievementsAreListed(SceneRunner runner) throws IOException {
        with(runner);
        open();
        click(button(ACHIEVEMENTS));
        assertInstanceOf(AchievementsScreen.class, menu.screens().top());
        press(GLFW_KEY_ESCAPE);
        assertTrue(menu.screens().isEmpty());
        assertSame(menu, runner.scene());
    }

    @Test
    void aGameChosenWithTheMouse(SceneRunner runner) throws IOException {
        with(runner);
        for (int number = 1; number <= 3; ++number)
            put(number, "House " + number, Instant.parse("2026-01-0" + number + "T00:00:00Z"));
        open();
        clickRow(1);
        assertEquals("greenhouse-2", menu.chosenSlot());
        // Over the other rows on the way to the button
        runner.mouse(300, 88 + 20).frames(2);
        assertEquals("greenhouse-2", menu.chosenSlot());
        click(button(DELETE));
        assertTrue(assertInstanceOf(MenuScreen.class, menu.screens().top()).title().contains("House 2"));
        press(GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals("House 2 is deleted", menu.said());
        assertFalse(saves.exists("greenhouse-2"));
        found();
        clickRow(1);
        assertEquals("greenhouse-1", menu.chosenSlot());
        click(button(PLAY));
        assertEquals(EBedState.GROWING, inGame().level().state(1));
        assertEquals("greenhouse-1", saves.currentSlot());
    }

    // The names are read again in the next ticks: the selection stays where the game was
    @Test
    void theSelectionStaysInItsPlaceAfterADeletion(SceneRunner runner) throws IOException {
        with(runner);
        for (int number = 1; number <= 30; ++number)
            put(number, "House " + number, Instant.parse("2026-01-01T00:00:00Z").plusSeconds(number));
        open();
        press(GLFW_KEY_LEFT);
        assertSame(menu.list(), menu.group().selected());
        for (int i = 0; i < 20; ++i)
            press(GLFW_KEY_DOWN);
        assertEquals("greenhouse-10", rowSelected());
        press(GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertTrue(assertInstanceOf(MenuScreen.class, menu.screens().top()).title().contains("House 10"));
        press(GLFW_KEY_DOWN);
        runner.key(GLFW_KEY_ENTER, 1);
        for (int i = 0; i < 10 && !menu.screens().isEmpty(); ++i)
            runner.ticks(1);
        assertTrue(menu.screens().isEmpty());
        // The time of a tick of a real game: the names are there at the next one, which asked for them before this list
        SlotList after = saves.readList();
        long end = System.nanoTime() + 10_000_000_000L;
        while (!after.isDone() && System.nanoTime() - end < 0)
            Thread.onSpinWait();
        found();
        assertEquals(29, menu.games().lines().size());
        assertSame(menu.list(), menu.group().selected());
        assertEquals("greenhouse-9", rowSelected());
    }

    // The list read again takes "Continue" away for a while: the player, who touched nothing, finds it selected again
    @Test
    void theObviousButtonIsFoundAgainWithoutThePlayer(SceneRunner runner) throws IOException {
        with(runner);
        for (int number = 1; number <= 60; ++number)
            put(number, "House " + number, Instant.parse("2026-01-01T00:00:00Z").plusSeconds(number));
        open();
        assertSame(button(RESUME), menu.group().selected());
        // Not empty, in the place of the copy: the system refuses to delete it
        Path inside = runner.engine().engine().playerData().folder().resolve("saves/greenhouse-60.json.bak/inside");
        Files.createDirectories(inside);
        try {
            CompletableFuture<Void> deleted = runner.engine().supply(() -> menu.games().delete("greenhouse-60"));
            assertThrows(CompletionException.class, deleted::join);
            found();
            assertEquals(60, menu.games().lines().size());
            assertEquals("Continue: House 60", button(RESUME).label());
            assertSame(button(RESUME), menu.group().selected());
        } finally {
            Files.delete(inside);
            Files.delete(inside.getParent());
        }
    }

    // Nothing to type: the name proposed is the one of the button selected
    @Test
    void aGamepadAloneStartsAGame(SceneRunner runner) throws IOException {
        with(runner);
        open();
        GamepadManager gamepads = runner.inputs().getGamepadManager();
        Gamepad gamepad = gamepads.connectVirtual();
        try {
            runner.frames(1);
            for (int i = 0; i < 2; ++i) {
                gamepad.simulateButton(Gamepad.BUTTON_SOUTH, 1);
                runner.frames(3);
            }
            inGame();
            assertEquals("Greenhouse 1", GreenhouseGame.Title(saves.current()));
        } finally {
            gamepads.disconnectVirtual(gamepad);
            runner.frames(1);
        }
    }

    @Test
    void aGameThatCannotBeReadStaysInTheMenu(SceneRunner runner) throws IOException {
        with(runner);
        put(1, "Broken", Instant.parse("2026-01-01T00:00:00Z"));
        String path = "saves/greenhouse-1.json";
        String broken = runner.engine().engine().playerData().readString(path).orElseThrow()
                .replace("\"coins\":18,", "\"coins\":-18,");
        runner.engine().engine().playerData().write(path, broken).join();
        runner.engine().expectProblem(ELogLevel.ERROR, "can't be read, its file stays as it is");
        runner.engine().expectProblem(ELogLevel.WARNING, "can't be played");
        open();
        press(GLFW_KEY_ENTER);
        runner.frames(5);
        assertSame(menu, runner.scene());
        assertTrue(menu.said().contains("Broken can't be read"), menu.said());
        assertFalse(saves.hasCurrent());
    }

    // Three hundred of them: the menu is there at once, its selection on the same game while the files are read
    @Test
    void manyGamesFillTheList(SceneRunner runner) throws IOException {
        with(runner);
        for (int number = 1; number <= 300; ++number)
            put(number, "House " + number, Instant.parse("2026-01-01T00:00:00Z").plusSeconds(number * 37 % 301));
        Map<String, Integer> before = runner.leakSnapshot();
        runner.start("GreenhouseMenu2D").untilLoaded();
        menu = assertInstanceOf(GreenhouseMenu2D.class, runner.scene());
        runner.mouse(1279, 719).frames(1);
        ScrollList list = menu.list();
        String row = null;
        int moves = 0;
        long end = System.nanoTime() + 20_000_000_000L;
        while (menu.games().isReading() && System.nanoTime() - end < 0) {
            runner.frames(1);
            if (menu.games().lines().isEmpty())
                continue;
            if (row == null) {
                // By the keys, as a player: a selection made by the code is not told to the menu, which puts it back
                // on its button as soon as a game read in between changes the list
                press(GLFW_KEY_LEFT, GLFW_KEY_DOWN, GLFW_KEY_DOWN);
                assertSame(list, menu.group().selected());
                row = rowSelected();
            }
            if (!row.equals(rowSelected()))
                ++moves;
        }
        assertFalse(menu.games().isReading(), "never read");
        runner.frames(2);
        assertEquals(300, menu.games().lines().size());
        assertEquals(0, moves);
        if (row != null)
            assertEquals(row, rowSelected());
        assertTrue(button(RESUME).isEnabled());
        assertTrue(menu.games().lines().get(0).title().startsWith("House"));

        runner.toEmptyScene();
        runner.assertNoLeak(before);
    }

    private String rowSelected() {
        List<GreenhouseGames.Line> lines = menu.games().lines();
        return lines.get(menu.list().getSelected()).slot();
    }
}
