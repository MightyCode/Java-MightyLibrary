package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.sounds.ESoundPriority;
import io.github.mightycode.mightylib.sounds.ISound;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

// The command sounds: the numbers of the voices and the state of each sound, in an engine without window nor output
class SoundsGenComTest {
    private static final IPlugin PLUGIN = new IPlugin() {
        @Override
        public String namespace() {
            return "soundscommand";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new SoundLoader());
        }
    };

    @TempDir
    Path resources;

    private Engine engine;
    private Views.Scope scope;

    @BeforeEach
    void start() {
        engine = HeadlessEngineTestAccess.start(new EngineConfig().setSoundVoices(1).addPlugin(PLUGIN), resources, true);
        assertNotNull(engine);
        scope = Views.enter(engine);
    }

    @AfterEach
    void stop() {
        scope.close();
        assertEquals(ListError.NO_ERROR, HeadlessEngineTestAccess.shutdown(engine));
    }

    // The beep of the engine: a sound without file
    private static SoundSettings beep() {
        return new SoundSettings(Resources.FALLBACK_NAME).node(null).loop();
    }

    @Test
    void theVoicesAndTheStateOfEachSoundAreGiven() {
        engine.sound().play(beep().volume(0.5f).pitch(2).priority(ESoundPriority.HIGH).acrossScenes());
        engine.sound().play(beep());
        ISound paused = engine.sound().play(beep());
        HeadlessEngineTestAccess.run(engine, engine.sound()::lateUpdate);
        paused.pause();

        CommandResult result = engine.commands().execute("sounds");
        assertTrue(result.isSuccess(), result.getMessage());
        JSONObject data = result.getData();
        assertEquals(3, data.getInt("count"));
        assertEquals(1, data.getInt("voices"));
        assertEquals(1, data.getInt("usedVoices"));
        assertEquals(1, data.getInt("virtual"));
        assertEquals(0, data.getLong("dropped"));
        assertEquals(1, data.getInt("acrossScenes"));
        assertTrue(data.getBoolean("silent"));

        JSONObject music = data.getJSONArray("sounds").getJSONObject(0);
        assertEquals("playing", music.getString("state"));
        assertFalse(music.getBoolean("virtual"));
        assertTrue(music.getBoolean("acrossScenes"));
        assertTrue(music.getBoolean("loop"));
        assertTrue(music.getBoolean("fallback"));
        assertEquals("HIGH", music.getString("priority"));
        assertEquals(2, music.getDouble("pitch"));
        assertEquals(0.5, music.getDouble("finalVolume"));
        assertTrue(music.isNull("node"));
        assertTrue(data.getJSONArray("sounds").getJSONObject(1).getBoolean("virtual"));
        assertEquals("paused", data.getJSONArray("sounds").getJSONObject(2).getString("state"));
    }
}
