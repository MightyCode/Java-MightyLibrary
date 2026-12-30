package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.HeadlessEngineTestAccess;
import io.github.mightycode.mightylib.main.ListError;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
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
        assertFalse(music.getBoolean("placed"));
        assertFalse(music.has("distance"));
        assertEquals(0, music.getDouble("pan"));
    }

    @Test
    void aSideGivenWithoutPlaceIsGiven() {
        engine.sound().play(beep().pan(-1));
        HeadlessEngineTestAccess.run(engine, engine.sound()::lateUpdate);
        CommandResult result = engine.commands().execute("sounds");
        JSONObject sound = result.getData().getJSONArray("sounds").getJSONObject(0);
        assertFalse(sound.getBoolean("placed"));
        assertEquals(-0.8, sound.getDouble("pan"), "with the strength of the pan");
        assertTrue(result.getMessage().contains(", pan -0.8"), result.getMessage());
    }

    @Test
    void theTimeOfATickIsGivenOnceASecondIsOver() {
        assertEquals(-1.0, sounds().getDouble("cpuMs"));
        assertTrue(engine.commands().execute("sounds").getMessage().contains("tick not measured"));

        engine.sound().play(beep());
        engine.sound().play(beep());
        engine.sound().play(beep()).stop();
        HeadlessEngineTestAccess.run(engine, engine.sound()::lateUpdate);
        MainUtilsAccess.stats().endSecond(engine.stats(), 1, 1, 0, 0);
        assertTrue(sounds().getDouble("cpuMs") >= 0);
        assertTrue(engine.commands().execute("sounds").getMessage().contains("ms of CPU per tick"));

        CommandResult stats = engine.commands().execute("stats sound");
        assertTrue(stats.isSuccess(), stats.getMessage());
        JSONObject sound = stats.getData().getJSONObject("sound");
        assertTrue(sound.getDouble("tickCpuMs") >= 0);
        assertEquals(2, sound.getInt("followed"), "the one that ended is forgotten");
        assertEquals(1, sound.getInt("virtual"));
        assertEquals(1, sound.getInt("voices"));
    }

    private JSONObject sounds() {
        CommandResult result = engine.commands().execute("sounds");
        assertTrue(result.isSuccess(), result.getMessage());
        return result.getData();
    }

    @Test
    void thePlaceOfASoundAndTheListenerAreGiven() {
        JSONObject listener = sounds().getJSONObject("listener");
        assertEquals("camera", listener.getString("on"), "the default, without scene too");
        engine.sound().getListener().setPosition(1, 2);
        engine.sound().play(beep().position(5, 6).size(2, 0).range(10).panWidth(6));
        HeadlessEngineTestAccess.run(engine, engine.sound()::lateUpdate);

        JSONObject data = sounds();
        assertEquals("point", data.getJSONObject("listener").getString("on"));
        assertEquals(1, data.getJSONObject("listener").getDouble("x"));
        assertEquals(2, data.getJSONObject("listener").getDouble("y"));
        assertEquals(0.8, data.getDouble("panStrength"));
        assertFalse(data.getBoolean("mono"));
        JSONObject sound = data.getJSONArray("sounds").getJSONObject(0);
        assertTrue(sound.getBoolean("placed"));
        assertEquals(5, sound.getJSONObject("position").getDouble("x"));
        assertEquals(2, sound.getDouble("width"));
        assertEquals(0, sound.getDouble("height"));
        assertEquals(5, sound.getDouble("distance"));
        assertEquals(10, sound.getDouble("range"));
        assertEquals(0.5, sound.getDouble("distanceVolume"));
        assertEquals(0.4, sound.getDouble("pan"));
        assertEquals(0.5, sound.getDouble("finalVolume"));
        assertEquals("point", sound.getString("on"));

        engine.sound().getSounds().get(0).follow(out -> out.set(4, 6));
        assertEquals("target", sounds().getJSONArray("sounds").getJSONObject(0).getString("on"));
        engine.sound().getListener().follow(out -> out.set(0, 0));
        assertEquals("target", sounds().getJSONObject("listener").getString("on"));
    }

    @Test
    void theDrawingIsSwitched() {
        assertFalse(sounds().getBoolean("draw"));
        assertTrue(engine.commands().execute("sounds draw on").isSuccess());
        assertTrue(engine.sound().isDebugDrawEnabled());
        assertTrue(sounds().getBoolean("draw"));
        assertTrue(engine.commands().execute("sounds draw off").isSuccess());
        assertFalse(engine.sound().isDebugDrawEnabled());
    }
}
