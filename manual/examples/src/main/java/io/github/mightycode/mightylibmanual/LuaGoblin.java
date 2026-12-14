package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

/**
 * The example of the pages about combat and entity scripts: a goblin whose body, hurtbox and hitbox its script
 * declares (assets/goblin/scripts/goblin.lua), in the room of {@link SwordFight}.
 */
public final class LuaGoblin {
    private LuaGoblin() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new GoblinPlugin());
    }

    private static final class GoblinPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "goblin";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
            // The names the script gives to its boxes and its body
            registry.physics().category("enemy");
        }
    }

    // @start region=goblin
    /** A goblin at this place, driven by its script; the scripts of the batch goblin are loaded before. */
    public static Entity goblin(EntityWorld world, float x) {
        Entity goblin = new Entity("goblin").setBox(x, 3, 1, 1);
        goblin.add(new ScriptComponent("goblin"));
        world.add(goblin);
        return goblin;
    }
    // @end
}
