package io.github.mightycode.mightylibdemo.scenes.physicscrates;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.test.MightyEngineTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylibdemo.main.DemoTestConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The script of the scene of the crates paused by the command physics before each of its steps, frames passing as in
// the scene (the input of the step written again at each frame): the same game as without pause
@MightyEngineTest(config = DemoTestConfig.class)
class CratesLevelPauseTest {
    private static final float TICK = 1f / 60f;
    private static final String WORLD = "crates-pause";

    @Test
    void aPauseOfTheCommandPhysicsChangesNothing(TestEngine engine) {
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
        try {
            List<Integer> positions = new ArrayList<>();
            for (int step = 0; step < script.length(); ++step) {
                execute(engine, "physics pause " + WORLD);
                // Frames of the pause: the scene writes the input of the step not played yet and ticks the level
                for (int frame = 0; frame < 3; ++frame)
                    engine.run(() -> {
                        script.write(level.world().stepCount(), input);
                        level.tick(input);
                    });
                assertEquals(step, engine.supply(() -> level.world().stepCount()), "paused at the step " + step);

                execute(engine, "physics resume " + WORLD);
                int played = step;
                engine.run(() -> {
                    script.write(played, input);
                    level.tick(input);
                    record(level, positions);
                });
            }
            assertEquals(expected, positions);
        } finally {
            engine.run(level::unload);
        }
    }

    private static void execute(TestEngine engine, String line) {
        CommandResult result = engine.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result);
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
