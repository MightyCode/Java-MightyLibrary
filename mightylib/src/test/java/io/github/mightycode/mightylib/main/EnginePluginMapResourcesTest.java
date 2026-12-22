package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.entities.MapSoundFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.Registrations;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertSame;

// The properties of the map objects the plugin of the engine registers: the script and the sound of an object
class EnginePluginMapResourcesTest {
    @Test
    void theScriptAndTheSoundOfAMapObjectAreResources() {
        EngineConfig config = new EngineConfig();
        Registrations registrations = EngineRegistry.Collect(new EnginePlugin(config, () -> null, () -> null,
                new PlayerData(Path.of(config.getPlayerDataFolder())), false), List.of());
        assertSame(ScriptData.class, registrations.mapResources().type(ScriptComponent.PROPERTY));
        assertSame(ScriptData.class, registrations.mapResources().type("LuaScript"));
        assertSame(SoundData.class, registrations.mapResources().type(MapSoundFactory.PROPERTY));
        assertSame(SoundData.class, registrations.mapResources().type("Sound"));
    }
}
