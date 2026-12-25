package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.throwing.EThrowPhase;
import io.github.mightycode.mightylibdemo.scenes.throwing.ThrowLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// Throw2D with its menus and its keys, from the start to the result (the rules are in ThrowLevelTest, without GL)
@MightySceneTest(config = DemoTestConfig.class)
class Throw2DTest {
    private static final int LONGEST_TURN = 1500;

    private Throw2D scene;
    private ThrowLevel level;

    private void open(SceneRunner runner) {
        runner.start("Throw2D").untilLoaded();
        scene = assertInstanceOf(Throw2D.class, runner.scene());
        level = scene.level();
        runner.frames(2);
        assertEquals(EThrowPhase.MENU, level.phase());
    }

    // Down to this entry of the menu shown, then validated
    private void choose(SceneRunner runner, String label) {
        for (int i = 0; i < 10 && !selected().equals(label); ++i)
            runner.key(GLFW_KEY_DOWN, 1).frames(2);
        assertEquals(label, selected());
        runner.key(GLFW_KEY_ENTER, 1).frames(2);
    }

    private String selected() {
        TextMenuEntry selected = scene.menus().shown().selected();
        return selected.label();
    }

    private void until(SceneRunner runner, EThrowPhase phase) {
        for (int i = 0; i < LONGEST_TURN && level.phase() != phase; ++i)
            runner.frames(1);
        assertEquals(phase, level.phase());
    }

    private static void press(SceneRunner runner, int ticks) {
        runner.key(GLFW_KEY_SPACE, ticks).frames(ticks + 2);
    }

    // Every turn thrown, the winds met
    private List<Float> playToTheResult(SceneRunner runner) {
        List<Float> winds = new ArrayList<>();
        for (int turn = 0; turn < level.playerCount() * ThrowLevel.ROUNDS; ++turn) {
            winds.add(level.wind());
            until(runner, EThrowPhase.AIM);
            press(runner, 10);
            until(runner, EThrowPhase.LANDED);
            for (int i = 0; i < LONGEST_TURN && level.phase() == EThrowPhase.LANDED; ++i)
                runner.frames(1);
        }
        assertEquals(EThrowPhase.RESULT, level.phase());
        return winds;
    }

    @Test
    void aGameGoesFromTheMenuToTheResult(SceneRunner runner) {
        open(runner);
        choose(runner, "1 player");
        assertEquals(1, level.playerCount());
        playToTheResult(runner);
        assertEquals(ThrowLevel.ROUNDS, level.distances(0).size());
        choose(runner, "Menu");
        assertEquals(EThrowPhase.MENU, level.phase());
        runner.key(GLFW_KEY_ESCAPE, 1).frames(2).untilLoaded();
        assertInstanceOf(Menu2D.class, runner.scene());
    }

    @Test
    void theSameWindIsPlayedAgainAndAnotherOne(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        assertEquals(2, level.playerCount());
        long seed = scene.seed();
        List<Float> winds = playToTheResult(runner);
        assertEquals(2 * ThrowLevel.ROUNDS, winds.stream().distinct().count());
        float ground = level.ground(10);

        choose(runner, "Same wind again");
        assertEquals(seed, scene.seed());
        assertEquals(ground, level.ground(10));
        assertEquals(winds, playToTheResult(runner));

        choose(runner, "New wind");
        assertNotEquals(seed, scene.seed());
        assertNotEquals(ground, level.ground(10));
        assertEquals(2, level.playerCount());
        assertNotEquals(winds, playToTheResult(runner));
    }

    @Test
    void theSharedKeyboardGoesToThePlayerOfTheTurnThenBack(SceneRunner runner) {
        open(runner);
        choose(runner, "2 players");
        until(runner, EThrowPhase.AIM);
        assertEquals(0, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        press(runner, 5);
        until(runner, EThrowPhase.LANDED);
        until(runner, EThrowPhase.AIM);
        assertEquals(1, level.player());
        assertEquals(1, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        press(runner, 5);
        until(runner, EThrowPhase.LANDED);
        assertEquals(1, level.distances(1).size());

        until(runner, EThrowPhase.AIM);
        press(runner, 5);
        until(runner, EThrowPhase.LANDED);
        until(runner, EThrowPhase.AIM);
        assertEquals(1, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
        runner.toEmptyScene();
        assertEquals(0, runner.inputs().players().playerOf(InputScheme.KEYBOARD_MOUSE));
    }

    @Test
    void theTextsFollowTheGame(SceneRunner runner) {
        open(runner);
        assertTrue(texts(runner).contains("Throwing contest"));
        choose(runner, "1 player");
        String playing = texts(runner);
        assertTrue(playing.contains("Player 1") && playing.contains("Wind number " + scene.seed()), playing);
        playToTheResult(runner);
        runner.frames(1);
        String result = texts(runner);
        assertTrue(result.contains("Ranking") && result.contains("Record"), result);
    }

    private static String texts(SceneRunner runner) {
        runner.frames(2);
        return runner.execute("gl text").getData().toString();
    }
}
