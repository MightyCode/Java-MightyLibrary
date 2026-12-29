package io.github.mightycode.mightylibdemo.scenes.luascripts;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapParticlesFactory;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

import java.util.Locale;

/**
 * The zone factory of LuaScripts2D: a workshop seen from above, made of a map of Tiled (factory.tmj, 88 x 20 tiles) and
 * of scripts (resources/scripts/demo/factory). Conveyor belts of three lengths by one script, a grating with holes
 * repeated both ways, a sliding door whose two leaves go into the walls beside it, opened by a lever even when the
 * camera has left, and the steam: three objects of the map without script, of the same density whatever their size,
 * the last one in a hall far on the right. Only what is near the view is updated.
 */
public final class FactoryZone {
    public static final String MAP = "factory";
    /** What the zone frames: the workshop, without the hall. */
    public static final float WIDTH = 640;
    public static final float HEIGHT = 320;

    // The ids of the objects of the map
    private static final int LEFT_LEAF = 1;
    private static final int RIGHT_LEAF = 2;
    private static final int LEVER = 3;
    // Around the view, units: what comes into view is already updated
    private static final float MARGIN = 32;

    private final EntityWorld world;

    /**
     * @param map the map of this name, loaded by the scene
     * @param x   the left of the zone, in pixels of the world
     * @param y   the top of the zone, in pixels of the world
     */
    public FactoryZone(TileMap map, float x, float y) {
        world = new EntityWorld("factory")
                .setFactories(EntityFactories.builder().add("Steam", new MapParticlesFactory()).build());
        world.spawnMap(world.instance(map), x, y);
    }

    /** Only what is near the view of the camera is updated from now on. */
    public void follow(Camera2D camera) {
        world.followCamera(camera, MARGIN);
    }

    public EntityWorld world() {
        return world;
    }

    /** Pulls the lever, by its script (toggle). */
    public void pullLever() {
        ScriptComponent script = entity(LEVER).component(ScriptComponent.class);
        IScriptFunction toggle = script.isDisabled() ? null : script.function("toggle");
        if (toggle != null)
            toggle.call().arg(script.self()).invoke();
    }

    /** The leaf of the door that goes to the left. */
    public Entity leftLeaf() {
        return entity(LEFT_LEAF);
    }

    /** The leaf of the door that goes to the right. */
    public Entity rightLeaf() {
        return entity(RIGHT_LEAF);
    }

    private Entity entity(int object) {
        return world.find(new EntityId(MAP, object));
    }

    /** What the door and the steam do now. */
    public String status() {
        return String.format(Locale.ROOT, "door leaves at %.1f and %.1f   steam: %d particles", leftLeaf().x(),
                rightLeaf().x(), world.particles().aliveCount());
    }

    public void close() {
        world.clear();
        world.unregister();
    }
}
