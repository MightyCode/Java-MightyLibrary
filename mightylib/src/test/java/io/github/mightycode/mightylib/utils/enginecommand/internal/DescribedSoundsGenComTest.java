package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.sounds.SoundGroupSettings;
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

    @Test
    void theGainOfANodeChangesAtOnceOrInAFade(@TempDir Path folder) throws IOException {
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 1);
             Views.Scope ignored = Views.enter(Engine.current())) {
            assertTrue(Engine.current().commands().execute("changegain full 0.5").isSuccess());
            assertEquals(0.5f, bench.service().getNodeGain("full"));
            assertTrue(Engine.current().commands().execute("changegain full 1 2").isSuccess());
            bench.tick(1);
            assertEquals(0.75f, bench.service().getNodeGain("full"));
            assertFalse(Engine.current().commands().execute("changegain absent 1 2").isSuccess());
            assertFalse(Engine.current().commands().execute("changegain full 0 -1").isSuccess());
        }
    }

    @Test
    void aSoundWithoutEndHasNoDuration(@TempDir Path folder) throws Exception {
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 1);
             Views.Scope ignored = Views.enter(Engine.current())) {
            bench.addEndless("wind");
            bench.service().play("wind");
            bench.tick(0.01f);
            assertTrue(sound(0).isNull("duration"));
            assertTrue(sound(0).isNull("loopEnd"));
            assertTrue(sound(0).getBoolean("streamed"));
        }
    }

    @Test
    void theGroupsAndTheirVoicesAreGiven(@TempDir Path folder) throws IOException {
        SoundBenchEngine.writeTone(folder, "base", 20, 0, 20);
        SoundBenchEngine.writeTone(folder, "drums", 20, 0, 20);
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 4);
             Views.Scope ignored = Views.enter(Engine.current())) {
            bench.service().playTogether(new SoundGroupSettings().sound(bench.data("base"))
                    .sound(bench.data("drums"), 0.5f).node(SoundBenchEngine.PLAIN).loop());
            bench.tick(0.01f);
            bench.tick(1);
            JSONObject data = sounds().getData();
            assertEquals(2, data.getInt("usedVoices"));
            assertEquals(0, data.getInt("count"));
            JSONObject group = data.getJSONArray("groups").getJSONObject(0);
            assertEquals("playing", group.getString("state"));
            assertEquals(1, group.getDouble("seconds"));
            assertEquals(2, group.getInt("voices"));
            assertEquals("drums", group.getJSONArray("sounds").getJSONObject(1).getString("sound"));
            assertEquals(0.5, group.getJSONArray("sounds").getJSONObject(1).getDouble("finalVolume"));
            String message = sounds().getMessage();
            assertTrue(message.contains("group playing at 1.00 s, loop, 2 voice(s) (full): base 1.00 -> 1.00, "
                    + "drums 0.50 -> 0.50"), message);
        }
    }

    // A file with loop points, and one of a single pass
    @Test
    void theStreamsAndTheirLoopPointsAreGiven(@TempDir Path folder) throws IOException {
        SoundBenchEngine.writeTone(folder, "music", 20, 5, 15);
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 4);
             Views.Scope ignored = Views.enter(Engine.current())) {
            bench.service().play(new SoundSettings("music").loop());
            bench.service().play(new SoundSettings(SoundBenchEngine.LONG).loop());
            assertFalse(sound(0).getBoolean("streamed"), "not started yet");
            bench.tick(0.01f);

            JSONObject data = sounds().getData();
            assertEquals(1, data.getInt("keptStreams"));
            assertEquals(0, data.getInt("openStreams"), "not decoded without output");
            assertEquals(0, data.getLong("streamUnderruns"));
            assertTrue(sound(0).getBoolean("streamed"));
            assertEquals(20, sound(0).getDouble("duration"));
            assertEquals(5, sound(0).getDouble("loopStart"));
            assertEquals(15, sound(0).getDouble("loopEnd"));
            assertFalse(sound(1).getBoolean("streamed"));
            assertEquals(10, sound(1).getDouble("loopEnd"));
            String message = sounds().getMessage();
            assertTrue(message.contains("streamed, loop from 5.00 to 15.00 s"), message);
            assertTrue(message.contains("s, loop, volume"), "the whole sound: " + message);
        }
    }
}
