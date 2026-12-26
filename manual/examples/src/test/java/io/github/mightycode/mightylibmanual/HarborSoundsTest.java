package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.ISoundService;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The example of the sounds, without window nor sound card: placed waves, the player who hears, the volumes, the
// descriptions of a file and of the code, the falloff of the game
class HarborSoundsTest {
    private static final Class<SoundData> SOUND = SoundData.class;

    @Test
    void theHarborIsHeard() {
        try (TestEngine engine = MightyTest.headless(HarborSounds.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                HarborSounds.describeGulls(engine.engine());
                for (String name : List.of("gull", "waves", "step", "gulls"))
                    engine.resources().preload(SOUND, name, "test");
            });
            engine.loadUntilDone();
            ISoundService sounds = engine.engine().sound();
            Vector2f player = new Vector2f(0, 0);

            ISound waves = engine.supply(() -> {
                HarborSounds.listenFrom(engine.engine(), out -> out.set(player));
                HarborSounds.cry(engine.engine());
                HarborSounds.step(engine.engine(), 1, 0);
                return HarborSounds.waves(engine.engine(), 0, 9.5f);
            });
            engine.step();
            engine.run(() -> {
                assertEquals("ambience", waves.node());
                // The quay is 8.5 tiles down, heard whole up to 2 tiles, no more from 15
                assertEquals(8.5f, waves.distance(), 1e-3f);
                assertEquals(1 - 6.5f / 13, waves.distanceVolume(), 1e-3f);
                assertEquals(3, sounds.getUsedVoices(), "the gull, the step and the waves");
            });

            player.set(0, 40);
            engine.step();
            assertTrue(engine.supply(waves::isVirtual), "too far");
            engine.run(waves::stop);

            ISound left = engine.supply(() -> HarborSounds.cryFrom(engine.engine(), true));
            ISound right = engine.supply(() -> HarborSounds.cryFrom(engine.engine(), false));
            engine.step();
            assertEquals(-0.7f * ISoundService.DEFAULT_PAN_STRENGTH, engine.supply(left::pan), 1e-3f);
            assertEquals(0.7f * ISoundService.DEFAULT_PAN_STRENGTH, engine.supply(right::pan), 1e-3f);
            assertEquals(1, engine.supply(left::distanceVolume));
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void theVolumesAndTheDescriptionsAreTheOnesOfTheHarbor() {
        try (TestEngine engine = MightyTest.headless(HarborSounds.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                HarborSounds.describeGulls(engine.engine());
                for (String name : List.of("waves", "step", "gulls"))
                    engine.resources().preload(SOUND, name, "test");
            });
            engine.loadUntilDone();
            ISoundService sounds = engine.engine().sound();

            assertEquals(3, engine.resources().getResource(SOUND, "step").description().variants().size());
            engine.run(() -> {
                engine.engine().options().set(HarborSounds.AMBIENCE_VOLUME, 0.5f);
                for (int i = 0; i < 5; ++i)
                    sounds.play(new SoundSettings("gulls").position(1, 0));
            });
            engine.step();
            engine.run(() -> {
                // The gain of the tree, times the square of the volume of the player
                assertEquals(0.8f * 0.6f * 0.25f, sounds.getNodeGain("ambience"), 1e-3f);
                assertEquals(3, sounds.getUsedVoices(), "three gulls at most");
                HarborSounds.dive(engine.engine(), true);
            });
            engine.step(engine.config().getTps());
            engine.run(() -> {
                assertEquals(0.8f * 0.2f, sounds.getNodeGain("sfx"), 1e-3f);
                assertEquals(0.8f * 0.7f, sounds.getNodeGain("music"), 1e-3f);
                HarborSounds.dive(engine.engine(), false);
            });
            engine.step(engine.config().getTps());
            engine.run(() -> {
                assertEquals(0.8f * 0.6f * 0.25f, sounds.getNodeGain("ambience"), 1e-3f, "the volume of the player stays");

                sounds.getListener().setPosition(0, 0);
            });
            ISound tavern = engine.supply(() -> HarborSounds.tavern(engine.engine(), 6, 0));
            engine.step();
            assertEquals(1, engine.supply(tavern::distanceVolume), 1e-3f);
            engine.run(() -> sounds.getListener().setPosition(-3, 0));
            engine.step();
            assertEquals(1 / 3f, engine.supply(tavern::distanceVolume), 1e-3f);
            engine.run(tavern::stop);
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
