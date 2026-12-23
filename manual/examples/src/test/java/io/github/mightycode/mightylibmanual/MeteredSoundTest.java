package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.sounds.SilentSoundDevice;
import io.github.mightycode.mightylib.sounds.SoundLoadInfo;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The example of an output of a game, over the silent one: its level is the one of the sounds that play. The test kit
// plays nothing: the device is used here as the service does
class MeteredSoundTest {
    private static SoundLoadInfo second() {
        return new SoundLoadInfo(1, 8000, BufferUtils.createShortBuffer(8000), false);
    }

    @Test
    void theLevelIsTheOneOfTheVoices() {
        try (TestEngine engine = MightyTest.headless(HarborSounds.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            MeteredSound.LevelMeter meter = new MeteredSound.LevelMeter(new SilentSoundDevice());
            engine.run(() -> {
                assertEquals(2, meter.openVoices(2));
                int waves = meter.createBuffer(second());
                assertEquals(0, meter.level());
                meter.play(0, waves, 0, true, 0.3f, 1);
                meter.play(1, waves, 0, true, 1, 1);
                meter.setVolume(1, 0.4f);
                assertEquals(0.5f, meter.level(), 1e-6f);
                meter.stop(0);
                assertEquals(0.4f, meter.level(), 1e-6f);
                meter.closeVoices();
                meter.deleteBuffer(waves);
                meter.terminate();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }

    @Test
    void theGameStartsWithItsOutput() {
        try (TestEngine engine = MightyTest.headless(MeteredSound.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())).start()) {
            assertTrue(engine.engine().sound().isSilent(), "the test kit has no output");
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
