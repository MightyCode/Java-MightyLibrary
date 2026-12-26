package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.test.TestEngine;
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
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;

// The bricks of Throw2D together: the same seed and the same keys give the same game, tick after tick
@MightySceneTest(config = DemoTestConfig.class)
class Throw2DReplayTest {
    private static final int LONGEST_TURN = 1500;
    // Ticks each throw is held: weak, strong, past the full strength
    private static final int[] HELD = {12, 70, 105, 150, 95, 40};

    private final List<String> trace = new ArrayList<>();
    private SceneRunner runner;
    private ThrowLevel level;

    // Not drawn: thousands of images would take minutes without graphics card
    private void ticks(int count) {
        for (int i = 0; i < count; ++i) {
            runner.ticks(1);
            trace.add(level.trace());
        }
    }

    private void until(EThrowPhase phase) {
        for (int i = 0; i < LONGEST_TURN && level.phase() != phase; ++i)
            ticks(1);
        assertEquals(phase, level.phase());
    }

    private void key(int key, int ticks) {
        runner.key(key, ticks);
        ticks(ticks + 2);
    }

    // Two players, the heavy stone at their second turn, from the choice of the first one to the result
    private void playTheTurns() {
        for (int turn = 0; turn < HELD.length; ++turn) {
            until(EThrowPhase.CHOICE);
            ticks(3);
            if (turn / 2 == 1)
                key(GLFW_KEY_DOWN, 1);
            key(GLFW_KEY_SPACE, 1);
            assertEquals(EThrowPhase.AIM, level.phase());
            key(GLFW_KEY_SPACE, HELD[turn]);
            until(EThrowPhase.LANDED);
        }
        until(EThrowPhase.RESULT);
    }

    // The menu, a game, "Same wind again", the same game; the trace of each tick
    private List<String> play(SceneRunner runner, long seed) {
        this.runner = runner;
        trace.clear();
        runner.toEmptyScene();
        TestEngine engine = runner.engine();
        engine.resetRandom();
        engine.resetGameTime();
        if (seed != TestEngine.RANDOM_SEED)
            engine.run(() -> engine.engine().random().setSeed(seed));

        runner.start("Throw2D").untilLoaded();
        level = assertInstanceOf(Throw2D.class, runner.scene()).level();
        ticks(5);
        key(GLFW_KEY_DOWN, 1);
        key(GLFW_KEY_SPACE, 1);
        assertEquals(2, level.playerCount());
        playTheTurns();
        int first = trace.size();
        List<Float> distances = level.distances(0);
        key(GLFW_KEY_SPACE, 1);
        playTheTurns();
        assertEquals(distances, level.distances(0), "the same keys in the same wind");
        assertTrue(trace.size() > first);
        return List.copyOf(trace);
    }

    // The first tick that differs says more than two lists of thousands of lines
    private static void assertSame(List<String> expected, List<String> actual) {
        for (int i = 0; i < Math.min(expected.size(), actual.size()); ++i)
            assertEquals(expected.get(i), actual.get(i), "tick " + i);
        assertEquals(expected.size(), actual.size());
    }

    @Test
    void aGameIsReplayedTickAfterTick(SceneRunner runner) {
        List<String> first = play(runner, TestEngine.RANDOM_SEED);
        assertTrue(first.stream().anyMatch(line -> line.startsWith("FLIGHT")));
        assertTrue(first.stream().anyMatch(line -> line.contains("heavy")));
        assertSame(first, play(runner, TestEngine.RANDOM_SEED));
    }

    @Test
    void anotherSeedIsAnotherGame(SceneRunner runner) {
        List<String> first = play(runner, TestEngine.RANDOM_SEED);
        assertNotEquals(first, play(runner, 2));
    }

    // Without sounds, their draws are not made: those of the game do not move
    @Test
    void theSoundsChangeNothing(SceneRunner runner) {
        SeededRandom sounds = runner.engine().engine().random().sounds();
        List<String> heard = play(runner, TestEngine.RANDOM_SEED);
        long drawn = sounds.state();
        float gain = runner.engine().engine().sound().getNodeGain("global");
        assertTrue(runner.execute("changegain global 0").isSuccess());
        try {
            assertSame(heard, play(runner, TestEngine.RANDOM_SEED));
            assertNotEquals(drawn, sounds.state(), "the variants of the impacts are not drawn");
        } finally {
            assertTrue(runner.execute("changegain global " + gain).isSuccess());
        }
    }
}
