package io.github.mightycode.mightylib.sounds;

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
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The module sound of the engine: a sound unknown or not loaded, a gain node unknown, a negative volume refused at
// the line of the script; a sound not loaded is not played
class ScriptSoundModuleTest {
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private final SoundService silent = new SoundService(null, new JSONObject("{\"sfx\": {\"value\": 1}}"),
            new SilentSoundDevice(), 2);
    private LuaScriptService service;
    private IScriptRef helpers;

    @BeforeEach
    void setUp() {
        Logger.AddListener(listener);
        SoundData click = new SoundData("click", "sounds/click.ogg");
        EngineScriptModules.ISounds sounds = new EngineScriptModules.ISounds() {
            @Override
            public ISoundService service() {
                return silent;
            }

            @Override
            public SoundData find(String name) {
                return "click".equals(name) ? click : null;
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
                "  click = function() sound.play('click', 'sfx', 0.5) end,",
                "  node = function() sound.play('click', 'sfxx') end,",
                "  volume = function() sound.play('click', 'sfx', -1) end,",
                "}").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        Logger.RemoveListener(listener);
    }

    private String failure(String helper) {
        logs.clear();
        IScriptFunction function = helpers.function(helper);
        assertFalse(function.invoke());
        List<String> errors = logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR)
                .map(LogEntry::message).collect(Collectors.toList());
        assertEquals(1, errors.size(), errors.toString());
        return errors.get(0);
    }

    @Test
    void aSoundUnknownOrNotLoadedIsRefusedAtTheLineOfTheScript() {
        String unknown = failure("unknown");
        assertTrue(unknown.contains("scripts/sound.lua:2: sound.play: the sound boom is unknown"), unknown);
        String notLoaded = failure("click");
        assertTrue(notLoaded.contains("scripts/sound.lua:3: sound.play: the sound click is not loaded: load it "
                + "with the scene"), notLoaded);
    }

    @Test
    void anUnknownNodeOrANegativeVolumeIsRefusedAtTheLineOfTheScript() {
        String node = failure("node");
        assertTrue(node.contains("scripts/sound.lua:4: sound.play: unknown gain node sfxx"), node);
        String volume = failure("volume");
        assertTrue(volume.contains("scripts/sound.lua:5: sound.play: the volume -1.0 is not a number from 0"),
                volume);
    }

    @Test
    void aSoundNotLoadedIsNotPlayed() {
        silent.playOnce(new SoundData("click", "sounds/click.ogg"), "sfx", 1);
        silent.tick(false, 0.1f);
        assertEquals(0, silent.getUsedVoices());
        assertTrue(silent.getSounds().isEmpty());
    }
}
