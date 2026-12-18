package io.github.mightycode.mightylibdemo.scenes.entities;

import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityFactories;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.IArcadeGrid;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Box;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.DemoEntity;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Door;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Exit;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Gem;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Lever;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Plate;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Player;
import io.github.mightycode.mightylibdemo.scenes.entities.DemoEntities.Walker;
import org.joml.Vector4f;

import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

/**
 * The level of the scene of the entities, without GL: rooms made with Tiled (resources/tiled, classes of the project
 * of the demo) read as groups of entities of one world, one room at a time. The player goes from a room to the next by
 * an exit and comes back: what the entities remember (a lever, a door, a gem taken) is kept by the states of the world
 * and written in the data of the player, so a room found again is as it was left; a walker is made again at each
 * entry; a key throws away what a room remembers. A map read again (saved in Tiled, command reload) makes its room
 * again at the next tick, what it remembers kept, the player where it stood unless a block of the new map is on it.
 * <p>
 * A tick ({@link #tick}): the step of the physics, the update of the entities (their signals delivered after it), then
 * the change of room asked during it, at once or played by a transition (a fade, {@link #setTransition}).
 */
public final class EntitiesLevel {
    public static final int PIXELS_PER_UNIT = 16;
    public static final String FIRST_ROOM = "entitiesRoomA";
    public static final String FIRST_SPAWN = "Start";
    /** The file of the data of the player where the states are written. */
    public static final String SAVE_PATH = "entities.json";

    static final float GRAVITY = 40f, RUN_SPEED = 8f, JUMP_SPEED = 16f;

    /** Draws an entity of the level (the view of the scene); the level itself draws nothing. */
    public interface IPainter {
        void paint(Entity entity, EntityKind kind);
    }

    /**
     * Plays a change of room (a fade): calls enter once, when the room may change (the screen covered, its map
     * loaded). The level does not tick meanwhile (see {@link #isChangingRoom}).
     */
    public interface IRoomTransition {
        void play(String room, Runnable enter);
    }

    private final float tickSeconds;
    private final ArcadeWorld2D physics;
    private final EntityWorld world;
    private final EntityStates states;
    private final PlayerData data;
    private final Function<String, TileMap> maps;
    private final EntitiesInput input = new EntitiesInput();
    private final Vector4f box = new Vector4f();
    private final int[] cellBox = new int[4];
    private final Player player;

    private IPainter painter;
    // Null: the room changes at the tick it is asked
    private IRoomTransition transition;
    private boolean changingRoom;
    private TileMap map;
    // The version of the map the room was made from: another one at a tick makes the room again
    private int mapVersion;
    private EntityGroup group;
    private String room, spawn;
    private String nextRoom, nextSpawn;

    /**
     * A level in its first room.
     *
     * @param name        name of its worlds (commands {@code entities} and {@code physics})
     * @param tickSeconds duration of a step of the physics
     * @param maps        gives the map of a room by its name
     * @param data        the data of the player where the states are read now and written, {@code null} for none
     */
    public EntitiesLevel(String name, float tickSeconds, Function<String, TileMap> maps, PlayerData data) {
        this.tickSeconds = tickSeconds;
        this.maps = maps;
        this.data = data;
        states = data == null ? new EntityStates() : EntityStates.Load(data, SAVE_PATH);
        physics = new ArcadeWorld2D(name).setPixelsPerUnit(PIXELS_PER_UNIT).setGravity(0, GRAVITY);
        world = new EntityWorld(name).setFactories(factories()).setStates(states);
        player = new Player(this);
        world.add(player);
        world.update(0);
        enter(FIRST_ROOM, FIRST_SPAWN);
    }

    public ArcadeWorld2D physics() {
        return physics;
    }

    public EntityWorld world() {
        return world;
    }

    public EntityStates states() {
        return states;
    }

    public Entity player() {
        return player;
    }

    /** The box carried above the head of the player, {@code null} for none. */
    public Entity carried() {
        return player.heldBox();
    }

    public String room() {
        return room;
    }

    public TileMap map() {
        return map;
    }

    public int gems() {
        return states.global().getInt("gems", 0);
    }

    /** The painter of the entities, {@code null} to draw nothing (a test). */
    public EntitiesLevel setPainter(IPainter painter) {
        this.painter = painter;
        return this;
    }

    /** The transition of the changes of room, {@code null} (the default) to change at the tick it is asked. */
    public EntitiesLevel setTransition(IRoomTransition transition) {
        this.transition = transition;
        return this;
    }

    /** True while a transition plays a change of room: the game does not tick the level until it enters it. */
    public boolean isChangingRoom() {
        return changingRoom;
    }

    EntitiesInput input() {
        return input;
    }

    void paint(DemoEntity entity) {
        if (painter != null)
            painter.paint(entity, entity.kind());
    }

    // The entities of the classes of the objects of the maps; the others (Spawn) stay data of the map
    private EntityFactories factories() {
        return EntityFactories.builder()
                .add("Box", (object, context) -> context.place(new Box(this, object.name(), context.x(), context.y(),
                        context.width(), context.height())))
                .add("Lever", (object, context) -> context.place(new Lever(this, object.name())))
                .add("Door", (object, context) -> context.place(
                        new Door(this, object.name(), object.properties().getString("topic", ""))))
                .add("Plate", (object, context) -> context.place(
                        new Plate(this, object.name(), object.properties().getString("topic", ""))))
                .add("Enemy", (object, context) -> context.place(
                        new Walker(this, object.name(), object.properties().getFloat("speed", 2f))))
                .add("Gem", (object, context) -> context.place(new Gem(this, object.name())))
                .add("Exit", (object, context) -> context.place(new Exit(this, object.name(),
                        object.properties().getString("room", ""), object.properties().getString("spawn", ""))))
                .build();
    }

    // The rule of the grid: the classes of the project give Solid to the blocks, OneWay to the platforms
    private static EArcadeCell kind(MapProperties tile) {
        if (tile.getBool("Solid", false))
            return EArcadeCell.SOLID;
        return tile.getBool("OneWay", false) ? EArcadeCell.ONE_WAY : EArcadeCell.EMPTY;
    }

    /**
     * Enters a room: the one left is taken out of the world (its entities leave, the states stay), the room is made
     * from its map (what it remembers is found again), the player stands at the point {@code spawn}.
     */
    private void enter(String roomName, String spawnName) {
        room = roomName;
        spawn = spawnName;
        map = maps.apply(roomName);
        makeRoom(true);
    }

    /**
     * The map of the room read again: the room made again from it, what it remembers kept (a door opened, a gem
     * taken), the player stopped where it stood, or at its spawn when a solid cell of the new map is on it.
     */
    private void reloadRoom() {
        float footX = player.x() + player.width() / 2, footY = player.y() + player.height();
        makeRoom(false);
        player.placeAt(footX, footY);
        if (touchesSolid(player.component(ArcadeBodyComponent.class).body()))
            placePlayer();
    }

    // The room made from its map: the entities of the one before leave the world (the states stay), the grid and the
    // layer of the player follow the layers of the map
    private void makeRoom(boolean atSpawn) {
        // Dropped before its group leaves: removed from the world, its body leaves the physics (dropped after, it
        // would come back in it, a body without entity)
        player.drop();
        if (group != null)
            world.removeGroup(group);
        mapVersion = map.getVersion();

        int ground = 0;
        int objects = -1;
        for (int index = 0; index < map.layers().size(); ++index) {
            MapLayer layer = map.layers().get(index);
            if (layer instanceof TileLayer && "Ground".equals(layer.name()))
                ground = ((TileLayer) layer).tileLayerNumber();
            else if (layer instanceof ObjectLayer && objects < 0)
                objects = index;
        }
        // The player is drawn with the entities of the room: over the slices before its object layer, under the
        // others (the grass in front of the room C)
        if (objects >= 0)
            player.setLayer(objects);
        physics.setGrid(TileMapArcadeGrid.ofTileRule(map, TileMapArcadeGrid.CellSizeOf(map, physics),
                EntitiesLevel::kind, ground).setOutside(EArcadeCell.SOLID));

        // At its spawn before the entities of the room update (an exit where the player stood in the room left would
        // send it back at once), and again after (that update gave it the speed of the commands)
        if (atSpawn)
            placePlayer();
        group = world.spawnMap(room, map, 0, 0);
        world.update(0);
        if (atSpawn)
            placePlayer();
    }

    private void placePlayer() {
        if (!placePlayerAtSpawn())
            player.placeAt(1, 1);
    }

    // Whether a solid cell (or a solid box of a cell) of the grid overlaps the body, edges excluded
    private boolean touchesSolid(ArcadeBody body) {
        IArcadeGrid grid = physics.grid();
        int size = grid.cellSize();
        int left = body.pixelX() - grid.originX(), top = body.pixelY() - grid.originY();
        int right = left + body.pixelWidth(), bottom = top + body.pixelHeight();
        for (int row = Math.floorDiv(top, size); row <= Math.floorDiv(bottom - 1, size); ++row) {
            for (int column = Math.floorDiv(left, size); column <= Math.floorDiv(right - 1, size); ++column) {
                if (grid.cell(column, row) != EArcadeCell.SOLID)
                    continue;
                int boxes = grid.boxCount(column, row);
                if (boxes == 0)
                    return true;
                for (int index = 0; index < boxes; ++index) {
                    grid.box(column, row, index, cellBox);
                    int boxLeft = column * size + cellBox[0], boxTop = row * size + cellBox[1];
                    if (boxLeft < right && boxLeft + cellBox[2] > left && boxTop < bottom && boxTop + cellBox[3] > top)
                        return true;
                }
            }
        }
        return false;
    }

    // The player stands, its feet at the point named by the current spawn
    private boolean placePlayerAtSpawn() {
        for (MapLayer layer : map.layers()) {
            if (!(layer instanceof ObjectLayer))
                continue;
            for (MapObject object : ((ObjectLayer) layer).objects()) {
                if ("Spawn".equals(object.className()) && spawn.equals(object.name())) {
                    object.boxInUnits(map, box);
                    player.placeAt(box.x, box.y);
                    return true;
                }
            }
        }
        return false;
    }

    void requestRoom(String room, String spawn) {
        nextRoom = room;
        nextSpawn = spawn;
    }

    void collectGem(Gem gem) {
        states.global().setInt("gems", gems() + 1);
        gem.removeForGood();
    }

    /**
     * The room made again if its map was read again, the commands of the tick, the step of the physics, the entities,
     * then a room change asked.
     */
    public void tick(EntitiesInput commands) {
        if (map.getVersion() != mapVersion)
            reloadRoom();
        input.set(commands);
        physics.step(tickSeconds);
        world.update(tickSeconds);
        if (player.touchesHazard())
            placePlayerAtSpawn();
        if (nextRoom != null) {
            String roomName = nextRoom, spawnName = nextSpawn;
            nextRoom = null;
            nextSpawn = null;
            if (transition == null) {
                enter(roomName, spawnName);
                save();
            } else if (!changingRoom) {
                changingRoom = true;
                transition.play(roomName, () -> {
                    changingRoom = false;
                    enter(roomName, spawnName);
                    save();
                });
            }
        }
    }

    /** The current room made again as new: what it remembered is forgotten. */
    public void resetRoom() {
        states.resetMap(room);
        enter(room, spawn);
        save();
    }

    /** Writes the states in the data of the player (asynchronously); nothing without data. */
    public void save() {
        if (data == null)
            return;
        // A failure is reported by the data of the player (WARNING): nothing to wait for here
        CompletableFuture<Void> ignored = states.save(data, SAVE_PATH);
    }

    /** Takes the worlds out of the lists of the commands. */
    public void unload() {
        world.unregister();
        physics.unregister();
    }
}
