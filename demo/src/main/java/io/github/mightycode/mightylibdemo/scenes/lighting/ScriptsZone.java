package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityId;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * The zone scripts of Lighting2D: a room whose entities are all scripts in Lua (lightScripts.tmj, 36 x 20 tiles,
 * resources/scripts/demo/lighting): a lever that lights a lamp with shadows, opens a door (a declared occluder) and
 * lowers a torch whose light is a clip of a set of animations, a stone that carries a declared cutout zone; the room
 * left and entered again finds their saved state.
 */
public final class ScriptsZone {
    public static final String MAP = "lightScripts";
    public static final float WIDTH = 36 * 16;
    public static final float HEIGHT = 20 * 16;

    private final EntityWorld world;
    private final TileMap map;
    private final float x;
    private final float y;
    private EntityGroup room;

    /**
     * @param map the map lightScripts, loaded by the scene
     * @param x   the left of the zone, in pixels of the world
     * @param y   the top of the zone, in pixels of the world
     */
    public ScriptsZone(EntityWorld world, ZoneShapes shapes, TileMap map, float x, float y) {
        this.world = world;
        this.map = map;
        this.x = x;
        this.y = y;
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.5f, 0.47f, 0.42f, 1f));
        shapes.rectangle(x, y + 272, WIDTH, 48, new Color4f(0.35f, 0.3f, 0.27f, 1f));
        room = world.spawnMap(world.instance(map), x, y);
    }

    /** Pulls the lever, by its script (toggle). */
    public void pullLever() {
        Entity lever = world.find(new EntityId(MAP, 1));
        ScriptComponent script = lever == null ? null : lever.component(ScriptComponent.class);
        IScriptFunction toggle = script == null || script.isDisabled() ? null : script.function("toggle");
        if (toggle != null)
            toggle.call().arg(script.self()).invoke();
    }

    /** Leaves the room and enters it again, its state kept. */
    public void enterAgain() {
        world.removeGroup(room);
        room = world.spawnMap(world.instance(map), x, y);
    }
}
