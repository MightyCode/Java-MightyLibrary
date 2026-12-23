package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.sounds.IMusicService;
import io.github.mightycode.mightylib.sounds.SoundBenchEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.lang.reflect.Proxy;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** The command music: what it plays, its layers and those that leave; what it asks for, and what is unknown. */
@ExtendWith(BareEngineExtension.class)
class MusicGenComTest {
    private static CommandResult run(String command) {
        return Engine.current().commands().execute(command);
    }

    private static JSONObject done(String command) {
        CommandResult result = run(command);
        assertTrue(result.isSuccess(), result.getMessage());
        return result.getData();
    }

    @Test
    void itPlaysMixesAndStops(@TempDir Path folder) throws Exception {
        for (String name : new String[]{"base", "drums"})
            SoundBenchEngine.writeTone(folder, name, 20, 0, 20);
        String layers = "\"layers\": [{\"name\": \"base\", \"sound\": \"base\"},"
                + " {\"name\": \"drums\", \"sound\": \"drums\"}], \"node\": \"full\"";
        SoundBenchEngine.writeMusic(folder, "cave", "{" + layers + ", \"mixes\": {\"calm\": {\"base\": 1},"
                + " \"fight\": {\"base\": 1, \"drums\": 1}}, \"mix\": \"calm\", \"bpm\": 60}");
        SoundBenchEngine.writeMusic(folder, "town", "{" + layers + "}");
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 8);
             Views.Scope ignored = Views.enter(Engine.current())) {
            JSONObject none = done("music");
            assertTrue(none.isNull("current"));
            assertTrue(none.isNull("beat"));
            assertEquals("No music", run("music").getMessage());
            assertFalse(run("music mix calm").isSuccess());

            assertEquals("cave", done("music play cave").getString("current"));
            bench.tick(0.01f);
            bench.tick(1);
            done("music mix fight 2");
            bench.tick(1);
            JSONObject data = done("music");
            assertEquals("fight", data.getString("mix"));
            assertEquals(2, data.getDouble("position"));
            assertEquals(2, data.getDouble("beat"));
            assertEquals(2, data.getInt("voices"));
            assertFalse(data.getBoolean("waiting"));
            JSONObject drums = data.getJSONArray("musics").getJSONObject(0).getJSONArray("layers").getJSONObject(1);
            assertEquals(0.5, drums.getDouble("volume"));
            assertEquals(1, drums.getDouble("target"));
            assertEquals(0.5, drums.getDouble("finalVolume"));
            assertEquals("Music cave, mix fight, at 2.00 s, beat 2.00\n  cave, playing, level 1.00, 2 voice(s): base "
                    + "1.00, drums 0.50 to 1.00", run("music").getMessage());

            done("music play town 2");
            bench.tick(0.01f);
            bench.tick(1);
            data = done("music");
            assertEquals(2, data.getJSONArray("musics").length());
            assertTrue(data.getJSONArray("musics").getJSONObject(0).getBoolean("leaving"));
            assertEquals(4, data.getInt("voices"));

            assertFalse(run("music mix boss").isSuccess());
            assertFalse(run("music play nothing").isSuccess());
            done("music play town");
            assertTrue(run("music stop 0").getMessage().contains("town"));
            assertTrue(done("music").isNull("current"));
            assertFalse(run("music stop -1").isSuccess());
        }
    }

    // Only what the interface tells
    @Test
    void theServiceOfAGameIsNotWaitedFor(@TempDir Path folder) throws Exception {
        SoundBenchEngine.writeTone(folder, "base", 20, 0, 20);
        SoundBenchEngine.writeMusic(folder, "town", "{\"layers\": [{\"name\": \"base\", \"sound\": \"base\"}]}");
        try (SoundBenchEngine bench = new SoundBenchEngine(folder, 8, music -> (IMusicService) Proxy.newProxyInstance(
                getClass().getClassLoader(), new Class<?>[]{IMusicService.class},
                (proxy, method, arguments) -> method.invoke(music, arguments)));
             Views.Scope ignored = Views.enter(Engine.current())) {
            done("music play town");
            bench.tick(0.01f);
            bench.tick(1);
            JSONObject data = done("music");
            assertEquals("town", data.getString("current"));
            assertTrue(data.getJSONArray("musics").isEmpty());
            assertFalse(data.has("waiting"));
            assertEquals("Music town, at 1.00 s", run("music").getMessage());
        }
    }
}
