package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapParticlesFactory;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;

/**
 * The example of what fills the objects of a map: bridges of any length by one script and a gate that goes into the
 * stone (assets/marsh/scripts), and a fog that is only an object of the map (assets/marsh/tiled).
 */
public final class MarshCrossing {
    private MarshCrossing() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().setPixelsPerUnit(16).addPlugin(new MarshPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/marsh/), the loader of the maps, and what makes an
    // entity from each object of the class Fog
    private static final class MarshPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "marsh";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileMapLoader());
            Tiled.register(registry);
            registry.entities().register("Fog", new MapParticlesFactory());
        }
    }
    // @end

    /** The crossing: its fog is already there at its first update. */
    public static EntityWorld enter(TileMap map) {
        EntityWorld world = new EntityWorld("marsh").setPhysics(new ArcadeWorld2D());
        world.spawnMap(world.instance(map), 0, 0);
        return world;
    }
}
