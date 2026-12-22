package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The command sounds for the sounds drawn from a description: what was drawn, and those its limits leave out
@ExtendWith(BareEngineExtension.class)
class DescribedSoundsGenComTest {
    private static CommandResult sounds() {
        CommandResult result = Engine.current().commands().execute("sounds");
        assertTrue(result.isSuccess(), result.getMessage());
        return result;
    }

    private static JSONObject sound(int index) {
        return sounds().getData().getJSONArray("sounds").getJSONObject(index);
    }

    @Test
    void theDrawOfASoundAndTheSoundsLimitedAreGiven(@TempDir Path folder) throws IOException {
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 4, "step",
                "{\"variants\": [{\"name\": \"long\", \"pitch\": 2}], \"volume\": 0.5, \"minInterval\": 0.25}");
             Views.Scope ignored = Views.enter(Engine.current())) {
            bench.service().play(new SoundSettings("step").node(SoundBenchEngine.PLAIN).volume(0.8f));
            bench.service().play(new SoundSettings("step"));
            bench.service().play(new SoundSettings(SoundBenchEngine.LONG));
            assertFalse(sound(0).has("variant"), "not drawn yet");
            bench.tick(0.01f);

            CommandResult result = sounds();
            assertEquals(1, result.getData().getInt("limited"));
            assertTrue(result.getMessage().contains("1 limited"), result.getMessage());
            assertEquals("long", sound(0).getString("variant"));
            assertEquals(0.5, sound(0).getDouble("drawnVolume"));
            assertEquals(2, sound(0).getDouble("drawnPitch"));
            assertEquals(1, sound(0).getDouble("pitch"));
            assertEquals(0.4, sound(0).getDouble("finalVolume"));
            assertTrue(result.getMessage().contains("drawn long (volume x0.50, pitch x2.00)"), result.getMessage());
            assertFalse(sound(1).has("variant"), "a single file");
        }
    }
}
