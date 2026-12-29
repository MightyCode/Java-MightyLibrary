package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapSoundFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

/**
 * The example of the sounds of the entities: a room of Tiled (assets/mill/tiled) with a waterfall, an object that is
 * only a sound, and a mill, its sluice and the miller who hears them, driven by Lua scripts (assets/mill/scripts).
 */
public final class MillSounds {
    private MillSounds() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new MillPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/mill/), the loaders of the sounds and of the maps,
    // and what makes an entity from each object of the class Sound
    private static final class MillPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "mill";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new SoundLoader()).add(new TileMapLoader());
            Tiled.register(registry, "tiled/mill.tiled-project");
            registry.entities().register("Sound", new MapSoundFactory());
        }
    }
    // @end

    /** The room: its waterfall is heard from its first update. */
    public static EntityWorld enter(TileMap map) {
        EntityWorld world = new EntityWorld("mill");
        world.spawnMap(world.instance(map), 0, 0);
        world.update(0);
        return world;
    }

    /** The miller opens or closes the sluice. */
    public static void useSluice(EntityWorld world) {
        ScriptComponent script = world.find("sluice").component(ScriptComponent.class);
        IScriptFunction toggle = script.function("toggle");
        if (toggle != null)
            toggle.call().arg(script.self()).invoke();
    }
}
