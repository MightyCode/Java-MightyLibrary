package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;

/**
 * The example of the pages about entity scripts and the arcade physics: the categories of collision of a game, a room
 * whose physics world the entities receive, a thief whose body its script declares (assets/thief/scripts/thief.lua),
 * a player made in Java that the enemies block, a pressure plate whose zone its script declares (plate.lua).
 */
public final class ThiefScripts {
    private ThiefScripts() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ThiefPlugin());
    }

    // @start region=plugin
    private static final class ThiefPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "thief";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
            // The categories of collision of the game, by name: solid and actor are the engine's
            registry.physics().category("player").category("enemy");
        }
    }
    // @end

    // @start region=room
    /** A room of 20 x 4 units: a floor and two walls; the bodies the scripts declare go to its physics world. */
    public static EntityWorld room(ArcadeWorld2D physics) {
        physics.setGravity(0, 30);
        physics.createKinematic(0, 4, 20, 1);
        physics.createKinematic(-1, 0, 1, 4);
        physics.createKinematic(20, 0, 1, 4);
        EntityWorld world = new EntityWorld("thief-room");
        world.setPhysics(physics);
        return world;
    }
    // @end

    /** A thief at this place, driven by its script; the scripts of the batch thief are loaded before. */
    public static Entity thief(EntityWorld world, float x) {
        Entity thief = new Entity("thief").setBox(x, 3, 1, 1);
        thief.add(new ScriptComponent("thief"));
        world.add(thief);
        return thief;
    }

    /** A pressure plate on the floor at this place, driven by its script. */
    public static Entity plate(EntityWorld world, float x) {
        Entity plate = new Entity("plate").setBox(x, 3, 1, 1);
        plate.add(new ScriptComponent("plate"));
        world.add(plate);
        return plate;
    }

    // @start region=player
    /** The player, its body made in Java: in the category player, stopped by the solids and the enemies. */
    public static Entity player(EntityWorld world, ArcadeWorld2D physics, float x) {
        Entity player = new Entity("player").setBox(x, 2, 1, 2);
        ArcadeBodyComponent component = player.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(player);
        CollisionCategories categories = physics.collisionCategories();
        ArcadeBody body = component.body();
        body.setCategories(categories.bit("player"));
        body.setMask(categories.mask(CollisionCategories.SOLID, "enemy"));
        return player;
    }
    // @end
}
