package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.replay.ReplayReport;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// Each scene of the demo, played at random (keys, mouse, a gamepad), does the same thing when its run is played again
@MightySceneTest(config = DemoTestConfig.class)
class DemoReplaysGLTest {
    private static final int TICKS = 240;
    // Few images: the CI draws them on its processors
    private static final int TICKS_PER_FRAME = 20;
    // Neither Escape nor Enter, that leave some scenes, nor the keys of the debug tools
    private static final int[] KEYS = { GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN,
            GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_S, GLFW.GLFW_KEY_D, GLFW.GLFW_KEY_E,
            GLFW.GLFW_KEY_R, GLFW.GLFW_KEY_X, GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_V, GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2 };

    // Where E starts another engine: the loop of a game, not of a test
    private static final String ENGINES_SCENE = Windows2D.class.getSimpleName();

    static List<String> scenes() {
        return SmokeRun.Scenes(false).stream().map(SmokeRun::SceneOf).distinct().collect(Collectors.toList());
    }

    private static void play(SceneRunner runner, Random random, boolean engines) {
        switch (random.nextInt(8)) {
            case 0:
                runner.mouse(random.nextInt(1000), random.nextInt(600));
                break;
            case 1:
                runner.click(GLFW.GLFW_MOUSE_BUTTON_LEFT, random.nextInt(1000), random.nextInt(600));
                break;
            case 2:
                runner.scroll(0, random.nextInt(3) - 1);
                break;
            case 3:
                Gamepad gamepad = gamepad(runner);
                gamepad.simulateAxis(random.nextInt(4), random.nextFloat() * 2 - 1, 1 + random.nextInt(30));
                gamepad.simulateButton(random.nextInt(4), 1 + random.nextInt(10));
                break;
            default:
                int key = KEYS[random.nextInt(KEYS.length)];
                if (!engines || key != GLFW.GLFW_KEY_E)
                    runner.key(key, 1 + random.nextInt(30));
                break;
        }
    }

    private static Gamepad gamepad(SceneRunner runner) {
        List<Gamepad> connected = runner.inputs().players().gamepads().getConnectedGamepads();
        return connected.isEmpty() ? runner.inputs().players().gamepads().connectVirtual() : connected.get(0);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("scenes")
    void theSameRunAgain(String name, SceneRunner runner) {
        SmokeCases.Case smokeCase = SmokeRun.CaseOf(name);
        if (smokeCase.demoAssets)
            DemoAssets.assumePresent();
        for (int i = 0; i < smokeCase.expectedLevels.size(); ++i)
            runner.engine().expectProblem(smokeCase.expectedLevels.get(i), smokeCase.expectedPatterns.get(i));

        Random random = new Random(name.hashCode());
        runner.record().start(name, smokeCase.args).untilLoaded();
        Scene scene = runner.scene();
        for (int tick = 0; tick < TICKS && runner.scene() == scene; ++tick) {
            if (random.nextInt(8) == 0)
                play(runner, random, name.contains(ENGINES_SCENE));
            if (tick % TICKS_PER_FRAME == 0)
                runner.frames(1);
            else
                runner.ticks(1);
        }
        Replay replay = runner.engine().supply(() -> runner.scene() == scene
                ? runner.engine().engine().replays().take() : runner.engine().engine().replays().previousTake());
        runner.releaseInputs();
        assertNotNull(replay);

        ReplayReport report = runner.replay(replay);
        assertTrue(report.isIdentical(), report::toString);
        assertTrue(report.isComplete(), report::toString);
        assertEquals(replay.ticks(), report.checkedTicks());
    }
}
