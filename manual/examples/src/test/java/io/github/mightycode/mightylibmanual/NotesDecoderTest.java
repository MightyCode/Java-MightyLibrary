package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of a file format of a game: the melody is a sound as the others
class NotesDecoderTest {
    @Test
    void theNotesAreASound() {
        try (TestEngine engine = MightyTest.headless(NotesDecoder.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            engine.run(() -> engine.resources().preload(SoundData.class, "noon", "test"));
            engine.loadUntilDone();
            assertEquals(1.2f, engine.resources().getResource(SoundData.class, "noon").duration(), 1e-3f);
            SoundLoadInfo info = new NotesDecoder().decode(engine.resources().sources(), "sounds/noon.notes", () -> {});
            assertEquals(1, info.getChannels());
            assertTrue(info.getBuffer().get(10) != 0);
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
