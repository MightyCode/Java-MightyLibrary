package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scripting.HostModule;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.scripting.IScriptRef;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The module sound of the engine: its arguments, one of them left out, the place of playAt; a sound unknown or not
// loaded, a gain node unknown, a volume, a pitch or a position that means nothing refused at the line of the script
@ExtendWith(BareEngineExtension.class)
class ScriptSoundModuleTest {
    private static final float TICK = 1f / 64;
    private static final float EPSILON = 1e-5f;

    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private SoundBench bench;
    private LuaScriptService service;
    private IScriptRef helpers;

    @BeforeEach
    void setUp() throws IOException {
        Logger.AddListener(listener);
        bench = new SoundBench(folder, 4);
        bench.service.setPanStrength(1);
        SoundData click = new SoundData("click", "sounds/click.ogg");
        EngineScriptModules.ISounds sounds = new EngineScriptModules.ISounds() {
            @Override
            public ISoundService service() {
                return bench.service;
            }

            @Override
            public SoundData find(String name) {
                return "click".equals(name) ? click : bench.data(name);
            }
        };
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineScriptModules.Register(registry.scripting(), () -> null, sounds, () -> null);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
        helpers = service.load("scripts/sound.lua", String.join("\n",
                "return {",
                "  unknown = function() sound.play('boom') end,",
                "  click = function() sound.play('click', 0.5) end,",
                "  node = function() sound.play('second', 1, 1, 'sfxx') end,",
                "  volume = function() sound.play('second', -1) end,",
                "  pitch = function() sound.playAt('second', 0, 0, 1, 0) end,",
                "  position = function() sound.playAt('second', 0 / 0, 0) end,",
                "  oldOrder = function() sound.play('second', 'noise', 0.5) end,",
                "  plain = function() sound.play('second') end,",
                "  all = function() sound.play('second', 0.5, 2, 'music') end,",
                "  holes = function() sound.play('second', nil, 1.5, nil) end,",
                "  place = function() sound.playAt('second', 25, 0) end,",
                "  placeAll = function() sound.playAt('second', -25, 0, 0.5, nil, 'music') end,",
                "  far = function() sound.playAt('second', 200, 0) end,",
                "  camera = function() sound.listen() end,",
                "  left = function() sound.play('second', nil, nil, nil, -0.7) end,",
                "  side = function() sound.play('second', 1, 1, nil, 2) end,",
                "}").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        bench.close();
        Logger.RemoveListener(listener);
    }

    private String failure(String helper) {
        logs.clear();
        IScriptFunction function = helpers.function(helper);
        assertFalse(function.invoke());
        List<String> errors = errors();
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0);
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    // What the output is told of the sound played by this function: its volume over the gain of its node, its pitch,
    // its side
    private void assertPlayed(String helper, String node, float volume, float pitch, float pan) {
        assertTrue(helpers.function(helper).invoke(), errors().toString());
        bench.tick(TICK);
        assertEquals(1, bench.service.getUsedVoices(), helper);
        assertEquals(volume * bench.service.getNodeGain(node), bench.device.volumes[0], EPSILON, helper);
        assertEquals(pitch, bench.device.pitches[0], helper);
        assertEquals(pan, bench.device.pans[0], EPSILON, helper);
        bench.service.stopSoundsOf("scene");
        bench.tick(TICK);
    }

    @Test
    void theArgumentsAreTheVolumeThePitchThenTheNode() {
        bench.service.changeGain("music", 0.5f);
        assertPlayed("plain", "global", 1, 1, 0);
        assertPlayed("all", "music", 0.5f, 2, 0);
        assertPlayed("holes", "global", 1, 1.5f, 0);
        // The view is 100 units wide
        assertPlayed("place", "global", 0.75f, 1, 0.5f);
        assertPlayed("placeAll", "music", 0.375f, 1, -0.5f);
        assertPlayed("left", "global", 1, 1, -0.7f);
        assertTrue(helpers.function("far").invoke());
        bench.tick(TICK);
        assertEquals(0, bench.service.getUsedVoices(), "out of range");
        assertEquals(List.of(), errors());
    }

    @Test
    void theListenerGoesBackToTheCamera() {
        ISoundListener heardFrom = bench.service.getListener().setPosition(1, 2);
        assertTrue(helpers.function("camera").invoke());
        assertTrue(heardFrom.isOnCamera());
    }

    @Test
    void aSoundUnknownOrNotLoadedIsRefusedAtTheLineOfTheScript() {
        String unknown = failure("unknown");
        assertTrue(unknown.contains("scripts/sound.lua:2: sound.play: the sound boom is unknown"), unknown);
        String notLoaded = failure("click");
        assertTrue(notLoaded.contains("scripts/sound.lua:3: sound.play: the sound click is not loaded: write its name "
                + "in the text of the script (sound.play(\"click\")) or load it in a batch"), notLoaded);
    }

    @Test
    void aValueThatMeansNothingIsRefusedAtTheLineOfTheScript() {
        String node = failure("node");
        assertTrue(node.contains("scripts/sound.lua:4: sound.play: unknown gain node sfxx"), node);
        String volume = failure("volume");
        assertTrue(volume.contains("scripts/sound.lua:5: sound.play: the volume -1.0 is not a number from 0"),
                volume);
        String pitch = failure("pitch");
        assertTrue(pitch.contains("scripts/sound.lua:6: sound.playAt: the pitch 0.0 is not a number above 0"), pitch);
        String position = failure("position");
        assertTrue(position.contains("scripts/sound.lua:7: sound.playAt: a finite position expected"), position);
        String side = failure("side");
        assertTrue(side.contains("scripts/sound.lua:17: sound.play: the pan 2.0 is not a number from -1 (left) to 1"),
                side);
        String oldOrder = failure("oldOrder");
        assertTrue(oldOrder.contains("scripts/sound.lua:8:"), oldOrder);
        bench.tick(TICK);
        assertEquals(0, bench.service.getUsedVoices());
    }

    @Test
    void aSoundNotLoadedIsNotPlayed() {
        bench.service.playOnce(new SoundData("click", "sounds/click.ogg"), "music", 1);
        bench.tick(TICK);
        assertEquals(0, bench.service.getUsedVoices());
        assertTrue(bench.service.getSounds().isEmpty());
    }
}
