package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputGroup;
import io.github.mightycode.mightylib.inputs.InputScheme;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.screen.OptionsScreen;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Locale;
import java.util.function.Supplier;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.*;
import static org.lwjgl.glfw.GLFW.*;

/*
 * Bench of a page of 500 actions the player may change: the first opening of the screen on a small page, its own (the ticks that launch the screen, the first one
 * then the median of the next ones), the tick after a choice, and a tick at rest. Only with -Dmightylib.bench=true: it
 * measures, it checks nothing. One JSON line, in milliseconds.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
@MightySceneTest(config = ControlsPageCostBenchTest.Config.class)
class ControlsPageCostBenchTest {
    private static final int ACTIONS = 500, OPENINGS = 15, TICKS = 100;

    private static InputAction action(int index) { return InputAction.of("many:action_" + index); }

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig().setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "many"; }

                        // Combinations: there are not 500 keys
                        @Override
                        public void register(EngineRegistry registry) {
                            int[] held = {GLFW_KEY_LEFT_CONTROL, GLFW_KEY_LEFT_ALT, GLFW_KEY_LEFT_SHIFT, GLFW_KEY_TAB};
                            for (int i = 0; i < ACTIONS; ++i) {
                                int first = held[i / 26 % 4], second = held[(i / 26 / 4 + 1 + i / 26) % 4];
                                registry.inputs().action(action(i), first == second ? key(GLFW_KEY_A + i % 26)
                                        : all(key(first), key(second), key(GLFW_KEY_A + i % 26)))
                                        .remappable(action(i), "Action number " + i, "Many")
                                        .heading("Group " + i / 20, action(i));
                            }
                        }
                    });
        }
    }

    private static double millis(Runnable work) {
        long start = System.nanoTime();
        work.run();
        return (System.nanoTime() - start) / 1e6;
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    @Test
    void aPageOfManyActions(SceneRunner runner) {
        runner.toEmptyScene();
        // The code of the screen, loaded at its first opening whatever the page
        runner.scene().screens().open(new OptionsScreen().setFirstPage("Sound"));
        double anotherPage = millis(() -> runner.frames(2));
        runner.scene().screens().closeAll();
        runner.frames(3);

        double[] openings = new double[OPENINGS];
        for (int i = 0; i < OPENINGS; ++i) {
            runner.scene().screens().open(new OptionsScreen().setFirstPage("Many"));
            openings[i] = millis(() -> runner.frames(2));
            if (i < OPENINGS - 1) {
                runner.scene().screens().closeAll();
                runner.frames(3);
            }
        }

        double[] choices = new double[OPENINGS], rests = new double[TICKS];
        for (int i = 0; i < OPENINGS; ++i) {
            int key = GLFW_KEY_F13 + i % 2;
            runner.engine().engine().controls().choose(action(0), InputGroup.of(InputScheme.KEYBOARD_MOUSE), 0, key(key));
            choices[i] = millis(() -> runner.frames(1));
        }
        for (int i = 0; i < TICKS; ++i)
            rests[i] = millis(() -> runner.frames(1));
        runner.scene().screens().closeAll();
        runner.frames(2);
        runner.engine().engine().controls().resetAll();
        System.out.println(String.format(Locale.ROOT, "{\"bench\": \"controlsPage\", \"actions\": %d, \"screen\": %.1f, "
                + "\"firstOpening\": %.1f, \"opening\": %.1f, \"choice\": %.1f, \"rest\": %.2f}", ACTIONS, anotherPage,
                openings[0], median(openings), median(choices), median(rests)));
    }
}
