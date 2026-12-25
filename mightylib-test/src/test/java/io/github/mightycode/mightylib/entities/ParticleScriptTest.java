package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// entities.burst in a whole engine without window: the effect found by its name with nothing registered by the game,
// loaded with the script that names it
class ParticleScriptTest {
    @Test
    void aScriptBurstsAnEffectOfItsGame() {
        EngineConfig config = new EngineConfig()
                .setResourcesFolder(Paths.get("src", "test", "resources", "particle-scripts").toString());
        try (TestEngine engine = MightyTest.headless(config).start()) {
            engine.loadUntilDone();
            engine.run(() -> {
                EntityWorld world = new EntityWorld();
                Entity bomb = new Entity("bomb").setBox(10, 20, 1, 1);
                ScriptComponent script = bomb.add(new ScriptComponent("bomb"));
                world.add(bomb);
                try {
                    Particles2D particles = world.particles();
                    assertTrue(script.function("explode").call().arg(script.self()).invoke(), script.failure());
                    assertEquals(3, particles.aliveCount());
                    world.update(0.1f);
                    world.draw();
                    assertEquals(3, particles.aliveCount());
                    assertEquals(0, particles.drawnCount(), "nothing drawn without window");

                    engine.expectProblem(ELogLevel.ERROR, "burst: no particle effect 'nope'");
                    assertFalse(script.function("unknown").call().arg(script.self()).invoke());
                } finally {
                    world.clear();
                    world.unregister();
                }
            });
        }
    }
}
