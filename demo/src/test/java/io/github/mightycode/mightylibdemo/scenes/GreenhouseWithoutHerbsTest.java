package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.HerbsPlugin;
import io.github.mightycode.mightylibdemo.main.WithoutHerbsConfig;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.BedScreen;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.EBedState;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseGame;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.GreenhouseLevel;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.SeedCatalog;
import io.github.mightycode.mightylibdemo.scenes.greenhouse.WrittenGame;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// A greenhouse with basil opened by a player who took its mod out: said by the menu, asked before it is lost (what the
// save keeps is in HerbsPluginTest, without GL)
@MightySceneTest(config = WithoutHerbsConfig.class)
class GreenhouseWithoutHerbsTest {
    private static final String SLOT = "greenhouse-1";

    private SceneRunner runner;
    private GameSaves saves;

    @AfterEach
    void tearDown() {
        if (saves == null)
            return;
        runner.toEmptyScene();
        runner.engine().run(saves::close);
        runner.engine().supply(() -> saves.delete(SLOT)).join();
    }

    private void press(int... keys) {
        for (int key : keys)
            runner.key(key, 1).ticks(2);
    }

    // As the demo with its mod wrote it: basil in the first bed
    private void putABasil() {
        GameSave save = new GameSave();
        GreenhouseGame.Name(save, "Herbs");
        GreenhouseLevel level = GreenhouseGame.Open(save, SeedCatalog.OfTheGame().add(HerbsPlugin.BASIL),
                new SeededRandom(1));
        level.start(180);
        level.hold(HerbsPlugin.BASIL);
        level.act(0);
        GreenhouseGame.Keep(save, level);
        save.get(HerbsPlugin.Almanac.SAVED);
        save.summary().setDate(Instant.parse("2026-01-01T00:00:00Z"));
        runner.engine().engine().playerData().write("saves/" + SLOT + ".json", WrittenGame.Json(save).toString())
                .join();
    }

    @Test
    void theModIsNamedThenItsPlantIsPulledOutOnceAgreed(SceneRunner runner) {
        this.runner = runner;
        saves = runner.engine().engine().saves();
        putABasil();
        runner.start("GreenhouseMenu2D").untilLoaded();
        runner.mouse(1279, 719);
        GreenhouseMenu2D menu = assertInstanceOf(GreenhouseMenu2D.class, runner.scene());
        for (int i = 0; i < 1000 && menu.games().isReading(); ++i)
            runner.frames(1);
        runner.frames(2);
        assertTrue(menu.games().lines().get(0).text().endsWith("(without greenhouse_herbs)"),
                menu.games().lines().get(0).text());

        press(GLFW_KEY_ENTER);
        MenuScreen question = assertInstanceOf(MenuScreen.class, menu.screens().top());
        assertTrue(question.title().contains("greenhouse_herbs"), question.title());
        press(GLFW_KEY_ENTER);
        assertFalse(saves.hasCurrent(), "not now, the entry selected at first");
        press(GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        runner.untilLoaded();

        Greenhouse2D game = assertInstanceOf(Greenhouse2D.class, runner.scene());
        runner.frames(2);
        press(GLFW_KEY_ENTER);
        assertTrue(game.screens().isEmpty());
        assertEquals(EBedState.UNKNOWN, game.level().state(0));
        assertEquals("Unknown plant", game.grid().hint(0));
        press(GLFW_KEY_E);
        BedScreen sheet = assertInstanceOf(BedScreen.class, game.screens().top());
        assertEquals("Pull it out", sheet.action().label());
        press(GLFW_KEY_ESCAPE, GLFW_KEY_ENTER);
        assertInstanceOf(MenuScreen.class, game.screens().top());
        press(GLFW_KEY_ENTER);
        assertEquals(EBedState.UNKNOWN, game.level().state(0), "kept");
        press(GLFW_KEY_ENTER, GLFW_KEY_DOWN, GLFW_KEY_ENTER);
        assertEquals(EBedState.EMPTY, game.level().state(0));
    }
}
