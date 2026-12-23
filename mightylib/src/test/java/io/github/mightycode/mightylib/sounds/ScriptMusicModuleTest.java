package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.internal.EngineScriptModules;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.sound.Music;
import io.github.mightycode.mightylib.resources.sound.MusicData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scripting.HostModule;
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

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The module music of the scripts: its arguments, one of them left out, what it returns; a music or a mix unknown, a
 * fade that means nothing refused at the line of the script.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptMusicModuleTest {
    private static final float TICK = 1f / 64;

    @TempDir
    Path folder;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private SoundBench bench;
    private IMusicService music;
    private LuaScriptService service;
    private IScriptRef helpers;

    @BeforeEach
    void setUp() throws Exception {
        Logger.AddListener(listener);
        for (String name : List.of("base", "drums"))
            ToneDecoder.write(folder, name, 20, 0, 20);
        String layers = "\"layers\": [{\"name\": \"base\", \"sound\": \"base\"},"
                + " {\"name\": \"drums\", \"sound\": \"drums\"}]";
        SoundBench.compose(folder, "cave", "{" + layers + ", \"mixes\": {\"calm\": {\"base\": 1}, \"fight\":"
                + " {\"drums\": 1}}, \"mix\": \"calm\", \"bpm\": 60}");
        SoundBench.compose(folder, "town", "{" + layers + "}");
        bench = new SoundBench(folder, 8);
        bench.pump();
        music = bench.music;
        EngineScriptModules.IMusics musics = new EngineScriptModules.IMusics() {
            @Override
            public IMusicService service() {
                return music;
            }

            @Override
            public boolean exists(String name) {
                return bench.resources.isExistingResource(MusicData.class, name)
                        || bench.resources.isExistingResource(SoundData.class, name);
            }

            @Override
            public Music music(String name) {
                return bench.music(name).music();
            }
        };
        IPlugin engine = new IPlugin() {
            @Override
            public String namespace() {
                return Identifier.ENGINE_NAMESPACE;
            }

            @Override
            public void register(EngineRegistry registry) {
                EngineScriptModules.Register(registry.scripting(), () -> null, null, musics, () -> null);
            }
        };
        service = ScriptTestAccess.open(EngineRegistry.Collect(engine, List.of()).scriptModules()
                .toArray(new HostModule[0]));
        helpers = service.load("scripts/music.lua", String.join("\n",
                "return {",
                "  unknown = function() music.play('nothing') end,",
                "  badMix = function() music.play('cave', 1, 'boss') end,",
                "  badFade = function() music.play('cave', -1) end,",
                "  otherMix = function() music.mix('boss') end,",
                "  mixFade = function() music.mix('fight', 0 / 0) end,",
                "  stopFade = function() music.stop(-2) end,",
                "  plain = function() music.play('cave') end,",
                "  all = function() music.play('cave', 0, 'fight') end,",
                "  hole = function() music.play('cave', nil, 'fight') end,",
                "  town = function() music.play('town', 0) end,",
                "  calm = function() music.mix('calm', 0) end,",
                "  fight = function() music.mix('fight') end,",
                "  stop = function() music.stop() end,",
                "  stopNow = function() music.stop(0) end,",
                "  beat = function() assert(music.beat() > 0.9 and music.position() > 0.9) end,",
                "  noBeat = function() assert(music.beat() == nil and music.position() == 0) end,",
                "}").getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void tearDown() {
        service.terminate();
        bench.close();
        Logger.RemoveListener(listener);
    }

    private void refused(String helper, int line, String text) {
        logs.clear();
        assertFalse(helpers.function(helper).invoke());
        List<String> errors = errors();
        assertEquals(1, errors.size(), errors.toString());
        assertTrue(errors.get(0).contains("music.lua:" + line), errors.get(0));
        assertTrue(errors.get(0).contains(text), errors.get(0));
    }

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).map(LogEntry::message)
                .collect(Collectors.toList());
    }

    private void call(String helper) {
        assertTrue(helpers.function(helper).invoke(), () -> errors().toString());
    }

    private void run(float seconds) {
        for (int i = Math.round(seconds / TICK); i > 0; --i)
            bench.tick(TICK);
    }

    @Test
    void whatMeansNothingIsRefusedAtItsLine() {
        refused("unknown", 2, "music.play: the music nothing is unknown");
        refused("badMix", 3, "music.play: the music cave has no mix boss (known: calm, fight)");
        refused("badFade", 4, "music.play: the fade -1.0 is not a number of seconds from 0");
        assertNull(music.current());
        call("plain");
        refused("otherMix", 5, "music.mix: the music cave has no mix boss");
        refused("mixFade", 6, "music.mix: the fade NaN");
        refused("stopFade", 7, "music.stop: the fade -2.0");
        assertEquals("cave", music.current());
        assertEquals("calm", music.currentMix());
    }

    @Test
    void theArgumentsMayBeLeftOut() {
        call("noBeat");
        call("plain");
        assertEquals("cave", music.current());
        assertEquals("calm", music.currentMix());
        run(1);
        call("beat");
        call("hole");
        assertEquals("fight", music.currentMix());
        run(0.25f);
        assertEquals(0.5f, music.layerVolume("drums"), 1e-3f, "in the time of its mixes");
        call("calm");
        assertEquals(0, music.layerVolume("drums"));
        call("fight");
        run(0.5f);
        assertEquals(1, music.layerVolume("drums"));
        call("town");
        assertEquals("town", music.current());
        call("all");
        assertEquals("fight", music.currentMix());
        run(0.5f);
        call("stop");
        assertNull(music.current());
        run(0.5f);
        assertEquals(1, bench.service.getGroups().size());
        call("stopNow");
        run(TICK);
        assertEquals(0, bench.service.getGroups().size());
    }

    @Test
    void withoutMusicItsFunctionsSayIt() {
        music = null;
        refused("plain", 8, "music.play: no music here");
        refused("beat", 16, "music.beat: no music here");
    }
}
