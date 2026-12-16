package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.Clock;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The script of the scene of the crates played as the scene does (one tick of the level per step its clock grants),
// its world paused alone by a child clock before each of its steps, ticks of the engine passing meanwhile: the same
// game as without pause
@MightyEngineTest(config = DemoTestConfig.class)
class CratesLevelPauseTest {
    private static final float TICK = 1f / 60f;
    private static final String WORLD = "crates-pause";

    @Test
    void aPauseOfTheClockOfTheWorldChangesNothing(TestEngine engine) {
        CratesScript script = CratesLevel.script();
        CratesInput input = new CratesInput();

        List<Integer> expected = engine.supply(() -> {
            CratesLevel level = new CratesLevel(WORLD, TICK);
            try {
                List<Integer> positions = new ArrayList<>();
                for (int step = 0; step < script.length(); ++step) {
                    script.write(step, input);
                    level.tick(input);
                    record(level, positions);
                }
                return positions;
            } finally {
                level.unload();
            }
        });

        CratesLevel level = engine.supply(() -> new CratesLevel(WORLD, TICK));
        Clock clock = engine.supply(() -> Engine.current().time().game().child());
        engine.run(() -> level.world().setClock(clock));
        try {
            List<Integer> positions = new ArrayList<>();
            for (int step = 0; step < script.length(); ++step) {
                engine.run(clock::pause);
                // Ticks of the pause: the scene asks the steps due, none
                for (int frame = 0; frame < 3; ++frame) {
                    engine.step();
                    engine.run(() -> play(level, script, input, positions));
                }
                assertEquals(step, engine.supply(() -> level.world().stepCount()), "paused at the step " + step);

                engine.run(clock::resume);
                engine.step();
                engine.run(() -> play(level, script, input, positions));
                assertEquals(step + 1, engine.supply(() -> level.world().stepCount()), "one step at " + step);
            }
            assertEquals(expected, positions);
        } finally {
            engine.run(level::unload);
        }
    }

    // The update of the scene: one tick of the level per step due, its input written by the script first
    private static void play(CratesLevel level, CratesScript script, CratesInput input, List<Integer> positions) {
        int steps = level.world().stepsDue();
        for (int i = 0; i < steps; ++i) {
            script.write(level.world().stepCount(), input);
            level.tick(input);
            record(level, positions);
        }
    }

    // The pixel positions of every body, the carried one included
    private static void record(CratesLevel level, List<Integer> positions) {
        List<ArcadeBody> bodies = level.world().bodies();
        for (int i = 0; i < bodies.size(); ++i) {
            positions.add(bodies.get(i).pixelX());
            positions.add(bodies.get(i).pixelY());
        }
        ArcadeBody carried = level.carried();
        positions.add(carried == null ? -1 : carried.pixelX());
        positions.add(carried == null ? -1 : carried.pixelY());
    }
}
