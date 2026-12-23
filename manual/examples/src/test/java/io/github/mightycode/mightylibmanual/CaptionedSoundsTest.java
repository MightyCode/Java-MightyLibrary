package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The example of what a game puts around the sound: every sound launched is noted, and plays as without it
class CaptionedSoundsTest {
    @Test
    void theLastSoundsAreCaptioned() {
        try (TestEngine engine = MightyTest.headless(CaptionedSounds.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> {
                for (String name : List.of("gull", "waves", "step1", "step2"))
                    engine.resources().preload(SoundData.class, name, "test");
            });
            engine.loadUntilDone();
            CaptionedSounds.Captions captions = engine.engine().service(CaptionedSounds.Captions.KEY);
            ISound waves = engine.supply(() -> {
                engine.engine().sound().play("gull");
                engine.engine().sound().playOnce(engine.resources().getResource(SoundData.class, "step1"));
                engine.engine().sound().playOnce(engine.resources().getResource(SoundData.class, "step2"), 0, 0);
                return engine.engine().sound().play("waves");
            });
            engine.step();
            assertEquals(List.of("step1", "step2", "waves"), captions.names());
            assertFalse(engine.supply(waves::isVirtual), "played too");
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
