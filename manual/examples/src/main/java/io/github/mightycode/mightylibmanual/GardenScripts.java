package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

/**
 * The example of the page about entity scripts for the reload of a script, its tweaks and its commands: a sprinkler
 * whose speed and range are tweaks (assets/garden/scripts/garden/sprinkler.lua), a gardener whose command plants
 * more (gardener.lua). The batch garden lists both scripts.
 */
public final class GardenScripts {
    private GardenScripts() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "garden";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().classpath();
            }
        });
    }

    /** An entity of a script of the garden at this place ("garden/sprinkler", "garden/gardener"). */
    public static Entity place(EntityWorld world, String script, float x, float y) {
        Entity entity = new Entity(script.substring(script.indexOf('/') + 1)).setBox(x, y, 1, 1);
        entity.add(new ScriptComponent(script));
        world.add(entity);
        return entity;
    }
}
