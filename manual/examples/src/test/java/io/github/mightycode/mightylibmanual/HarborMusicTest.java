package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of the music, without window nor sound card: the same music goes on, the storm comes over it, on the beat
class HarborMusicTest {
    @Test
    void theMusicOfTheHarborGoesOnAndFollowsTheWeather() {
        try (TestEngine engine = MightyTest.headless(HarborMusic.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            assertEquals(1, engine.supply(() -> HarborMusic.lantern(engine.engine())));
            engine.run(() -> HarborMusic.enter(engine.engine()));
            engine.loadUntilDone();
            IMusicService music = engine.engine().music();
            // Its first samples are decoded on another thread
            long end = System.nanoTime() + 10_000_000_000L;
            while (engine.supply(() -> Double.isNaN(music.beat())) && System.nanoTime() - end < 0)
                engine.step();

            engine.step(10);
            double beat = engine.supply(() -> {
                assertEquals("harbor", music.current());
                assertEquals("day", music.currentMix());
                assertEquals(0, music.layerVolume("storm"));
                float lantern = HarborMusic.lantern(engine.engine());
                assertTrue(lantern > 1 && lantern <= 1.2f, lantern + "");
                // Another scene of the harbor
                HarborMusic.enter(engine.engine());
                HarborMusic.storm(engine.engine(), true);
                return music.beat();
            });
            engine.step(engine.config().getTps());
            engine.run(() -> {
                assertEquals("tempest", music.currentMix());
                assertEquals(0.5f, music.layerVolume("storm"), 0.05f, "half of the fade");
                assertTrue(music.beat() > beat, "it did not start again");
                music.stop(0);
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
