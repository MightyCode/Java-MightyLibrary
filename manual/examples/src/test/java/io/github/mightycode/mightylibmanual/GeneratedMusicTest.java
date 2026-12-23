package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The example of the music made by the code, without window nor sound card: it plays, its mix brings the second layer,
// its beat goes on
class GeneratedMusicTest {
    @Test
    void theMusicPlaysAndFollowsTheGame() {
        try (TestEngine engine = MightyTest.headless(GeneratedMusic.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> GeneratedMusic.start(engine.engine()));
            engine.loadUntilDone();
            IMusicService music = engine.engine().music();
            // Its first samples are computed on another thread
            long end = System.nanoTime() + 10_000_000_000L;
            while (engine.supply(() -> Double.isNaN(music.beat())) && System.nanoTime() - end < 0)
                engine.step();

            double beat = engine.supply(() -> {
                assertEquals(GeneratedMusic.NAME, music.current());
                assertEquals("calm", music.currentMix());
                assertEquals(1, music.layerVolume("hum"));
                assertEquals(0, music.layerVolume("pulse"));
                return music.beat();
            });

            engine.run(() -> GeneratedMusic.enemyNear(engine.engine(), true));
            // A second
            engine.step(engine.config().getTps());
            engine.run(() -> {
                assertEquals("danger", music.currentMix());
                assertEquals(1, music.layerVolume("pulse"));
                assertEquals(beat + 2, music.beat(), 0.2, "two beats per second");
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
