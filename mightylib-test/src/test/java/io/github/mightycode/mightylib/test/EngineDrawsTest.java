package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.particles.EmissionShapes;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

// What the engine draws by itself: replayed with the seed, and never in the stream of the game
class EngineDrawsTest {
    @TempDir
    Path folder;

    private static final class Sounds implements IPlugin {
        @Override
        public String namespace() {
            return "enginedraws";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new SoundLoader());
        }
    }

    private TestEngine start() {
        return MightyTest.headless(new EngineConfig().setResourcesFolder(folder.toString()).addPlugin(new Sounds()))
                .start();
    }

    // The places of a burst drawn by the default generator of new particles
    private static List<Float> places() {
        List<Float> places = new ArrayList<>();
        ParticleEmitter emitter = ParticleEmitter.builder().burst(20).lifetime(10)
                .shape(EmissionShapes.circle(100))
                .behavior((particles, seconds) -> {
                    for (int i = 0; i < particles.count(); ++i) {
                        places.add(particles.x(i));
                        places.add(particles.y(i));
                    }
                }).build();
        Particles2D particles = new Particles2D("draws");
        particles.burst(new ParticleEffectData("draws", ParticleEffect.of(emitter)), 0, 0);
        particles.update(1 / 60f);
        particles.unload();
        return places;
    }

    @Test
    void theParticlesAreReplayedWithTheSeedAndLeaveTheGameAsItWas() {
        try (TestEngine engine = start()) {
            engine.run(() -> {
                RandomStreams random = engine.engine().random();
                List<Float> first = places();
                assertFalse(first.isEmpty());
                assertNotEquals(first, places(), "the draws go on");

                random.setSeed(random.seed());
                assertEquals(first, places());
                random.setSeed(random.seed() + 1);
                assertNotEquals(first, places());
                assertEquals(random.game().seed(), random.game().state(), "nothing drawn in the stream of the game");
            });
        }
    }

    @Test
    void theSoundsDrawInTheirOwnStream() throws IOException {
        Files.createDirectories(folder.resolve("sounds"));
        Files.writeString(folder.resolve("sounds/step.sound"), "{\"variants\": [\"" + Resources.FALLBACK_NAME
                + "\"], \"volume\": [0.1, 0.9]}");
        try (TestEngine engine = start()) {
            engine.run(() -> engine.engine().sound().play(new SoundSettings("step")));
            // Drawn when the sound starts, by the tick
            engine.step();

            RandomStreams random = engine.engine().random();
            SeededRandom sounds = random.sounds();
            assertNotEquals(sounds.seed(), sounds.state());
            assertEquals(random.game().seed(), random.game().state());
            assertEquals(random.effects().seed(), random.effects().state());
        }
    }
}
