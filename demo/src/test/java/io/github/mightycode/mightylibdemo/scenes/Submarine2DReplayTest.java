package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import io.github.mightycode.mightylibdemo.scenes.submarine.EDivePhase;
import io.github.mightycode.mightylibdemo.scenes.submarine.SubmarineLevel;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// A whole dive of Submarine2D, drawn by its random stream: the same seed and the same inputs give it again, tick by tick
@MightySceneTest(config = DemoTestConfig.class)
class Submarine2DReplayTest {
    // More than a minute and a half, by 70 ticks per second
    private static final int LONGEST_DIVE = 7000;

    // Up and down by turns, firing: not drawn, thousands of images would take minutes without graphics card
    private static List<String> play(SceneRunner runner, long seed) {
        runner.toEmptyScene();
        runner.resetGameTime();
        runner.resetRandom();
        runner.engine().run(() -> runner.engine().engine().random().setSeed(seed));
        runner.start("Submarine2D").untilLoaded();
        SubmarineLevel level = assertInstanceOf(Submarine2D.class, runner.scene()).level();
        runner.hold(ActionId.SUBMARINE_FIRE);
        List<String> trace = new ArrayList<>();
        for (int tick = 0; tick < LONGEST_DIVE && level.phase() != EDivePhase.RESULT; ++tick) {
            if (tick % 60 == 0)
                runner.press(tick % 120 == 0 ? ActionId.SUBMARINE_UP : ActionId.SUBMARINE_DOWN, 25);
            runner.ticks(1);
            trace.add(level.trace());
        }
        runner.release(ActionId.SUBMARINE_FIRE);
        runner.releaseInputs();
        assertEquals(EDivePhase.RESULT, level.phase());
        return trace;
    }

    @Test
    void aDiveIsReplayedTickByTick(SceneRunner runner) {
        List<String> first = play(runner, 5);
        List<String> again = play(runner, 5);
        for (int i = 0; i < Math.min(first.size(), again.size()); ++i)
            assertEquals(first.get(i), again.get(i), "tick " + i);
        assertEquals(first.size(), again.size());
        assertNotEquals(first, play(runner, 6));
    }
}
