package io.github.mightycode.mightylibdemo.scenes.platformer;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.IEntitySignalListener;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;

/**
 * The room of LuaPlatformer2D without GL: a map of Tiled (luaPlatformerRoom.tmj) whose every object is an entity of a
 * Lua script named by its class (scripts/demo/platformer), the player included; the ground of the map is the grid of
 * the physics. The exit of the room publishes the topic {@link #EXIT_TOPIC}: at the end of that step the room is taken
 * out of the world and made again from its map, as a game leaves a room and comes back; what the entities of the
 * property Saved keep is in the states. One step of the level: the physics, then the entities. Made on the main thread
 * of an engine whose resources hold the batch {@link #BATCH}.
 */
public final class PlatformerLevel implements AutoCloseable {
    public static final String BATCH = "luaplatformer";
    public static final String MAP = "luaPlatformerRoom";
    /** The topic the exit publishes when the player reaches it. */
    public static final String EXIT_TOPIC = "exit";
    /** The tile layer of the map that gives the ground of the physics. */
    public static final String GROUND = "Ground";
    // Units per second squared
    private static final float GRAVITY = 40;

    private final TileMapInstance tiles;
    private final EntityStates states;
    private final ArcadeWorld2D physics;
    private final EntityWorld world;
    private final IEntitySignalListener exit = (topic, value, sender) -> leaving = true;
    private EntityGroup group;
    private boolean leaving;
    private int visits = 1;
    private long steps;

    /**
     * The room entered for the first time.
     *
     * @param map  the map of the room, {@link #MAP}
     * @param save the save of the game: what the entities keep (their property Saved), changed as the level runs
     * @throws IllegalArgumentException when the map has no tile layer {@link #GROUND}
     */
    public PlatformerLevel(TileMap map, GameSave save) {
        states = save.states();
        int ground = GroundLayer(map);
        physics = new ArcadeWorld2D("platformer").setPixelsPerUnit(map.pixelsPerUnit()).setGravity(0, GRAVITY);
        world = new EntityWorld("platformer").setStates(states);
        // Its tiles changed are in the save
        tiles = world.instance(MAP, map);
        try {
            physics.setGrid(TileMapArcadeGrid.ofTileRule(tiles, TileMapArcadeGrid.CellSizeOf(map, physics),
                    PlatformerLevel::kind, ground).setOutside(EArcadeCell.SOLID));
            // The bodies the scripts declare go to this physics world
            world.setPhysics(physics);
            world.signals().subscribe(EXIT_TOPIC, exit);
            enter();
        } catch (RuntimeException e) {
            // No level to close for the caller: the worlds are closed here
            close();
            throw e;
        }
    }

    /** The map of the room in play: its tiles as the game has changed them. */
    public TileMapInstance tiles() {
        return tiles;
    }

    // The number of the tile layer of the ground, the grid of the physics
    private static int GroundLayer(TileMap map) {
        for (MapLayer layer : map.layers()) {
            if (layer instanceof TileLayer && GROUND.equals(layer.name()))
                return ((TileLayer) layer).tileLayerNumber();
        }
        throw new IllegalArgumentException("The map has no tile layer " + GROUND + ": no ground for the physics");
    }

    // The rule of the grid: the classes of the project give Solid to the blocks, OneWay to the platforms
    private static EArcadeCell kind(MapProperties tile) {
        if (tile.getBool("Solid", false))
            return EArcadeCell.SOLID;
        return tile.getBool("OneWay", false) ? EArcadeCell.ONE_WAY : EArcadeCell.EMPTY;
    }

    // The room made from its map: init of each script runs at the update
    private void enter() {
        group = world.spawnMap(MAP, tiles, 0, 0);
        world.update(0);
    }

    /**
     * One step of the fixed duration of a tick of the engine ({@link GameTime#FixedDeltaTime()}): the physics, the
     * entities, then the exit asked during it. Main thread.
     */
    public void step() {
        float seconds = GameTime.FixedDeltaTime();
        physics.step(seconds);
        world.update(seconds);
        ++steps;
        if (leaving) {
            leaving = false;
            leaveAndReturn();
        }
    }

    /** The room taken out of the world and made again from its map: the entities of the property Saved find their state. */
    public void leaveAndReturn() {
        world.removeGroup(group);
        ++visits;
        enter();
    }

    /** The room as new: what it kept is forgotten, its entities made again. */
    public void resetMap() {
        world.removeGroup(group);
        states.resetMap(MAP);
        enter();
    }

    /** The entity of this name in the room, {@code null} for none. */
    public Entity find(String name) {
        return world.find(name);
    }

    /**
     * What a function of the script of the entity of this name answers, called with self (isOn, isOpen...): false when
     * there is no such entity, its script does not run or does not define the function, or the answer is not true.
     */
    public boolean ask(String name, String function) {
        Entity entity = world.find(name);
        ScriptComponent script = entity == null ? null : entity.component(ScriptComponent.class);
        IScriptFunction defined = script == null || script.isDisabled() ? null : script.function(function);
        if (defined == null)
            return false;
        IScriptCall call = defined.call().arg(script.self());
        return call.invoke(1) && call.bool(0);
    }

    /** How many times the room was entered, the first one included. */
    public int visits() {
        return visits;
    }

    public long steps() {
        return steps;
    }

    public EntityWorld world() {
        return world;
    }

    public ArcadeWorld2D physics() {
        return physics;
    }

    public TileMap map() {
        return tiles.map();
    }

    /** Main thread: the entities leave (what they write in self.saved at their onRemoved is kept), the worlds close. */
    @Override
    public void close() {
        world.signals().unsubscribe(EXIT_TOPIC, exit);
        world.clear();
        world.unregister();
        physics.unregister();
    }
}
