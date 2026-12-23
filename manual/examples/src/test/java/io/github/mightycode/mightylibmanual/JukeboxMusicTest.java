package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of a music service of a game: the engine and the scenes ask it
class JukeboxMusicTest {
    @Test
    void theJukeboxPlaysARecordOnce() {
        try (TestEngine engine = MightyTest.headless(JukeboxMusic.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            IMusicService music = engine.engine().music();
            assertInstanceOf(JukeboxMusic.class, music);
            engine.run(() -> engine.resources().preload(SoundData.class, "calm", "test"));
            engine.run(() -> engine.resources().preload(SoundData.class, "storm", "test"));
            engine.loadUntilDone();

            engine.run(() -> music.play("calm"));
            engine.step(10);
            assertEquals("calm", engine.supply(music::current));
            assertEquals("music", engine.supply(() -> engine.engine().sound().getSounds().get(0).node()));
            double position = engine.supply(music::position);
            engine.run(() -> music.play("calm"));
            engine.step();
            assertTrue(engine.supply(music::position) > position, "the same goes on");

            engine.run(music::pause);
            engine.step();
            assertTrue(engine.supply(music::isPaused));
            engine.run(() -> music.play("storm", 0));
            engine.step(3 * engine.config().getTps());
            assertNull(engine.supply(music::current), "played to its end");
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
