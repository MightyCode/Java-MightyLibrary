package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntitySpawnContext;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapRoutes;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.saves.ESaveState;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SavedValues;

import java.io.IOException;
import java.util.concurrent.CompletableFuture;

/**
 * The example of the page about entities: a room drawn in Tiled (assets/lever/tiled) with a lever linked to a door,
 * the classes of their objects, and what each remembers in the states of its world.
 */
public final class LeverRoom {
    private LeverRoom() {}

    /** The settings of the game: its plugin makes the entities of the classes of the map. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new RoomPlugin());
    }

    // @start region=entities
    // A door that opens and closes on the signals it receives, and remembers it: its state is saved by the world
    static final class Door extends Entity {
        private boolean open;

        Door(String name) {
            super(name);
        }

        @Override
        protected void onAwake() {
            // A room made again finds the door as it was left
            open = state().getBool("open", false);
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            if ("open".equals(signal) || "close".equals(signal)) {
                open = "open".equals(signal);
                state().setBool("open", open);
            }
        }

        boolean isOpen() {
            return open;
        }
    }

    // A lever that sends open or close along the link "target" of the map each time it receives "toggle"
    static final class Lever extends Entity {
        private boolean on;

        Lever(String name) {
            super(name);
        }

        @Override
        protected void onAwake() {
            on = state().getBool("on", false);
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            if (!"toggle".equals(signal))
                return;
            on = !on;
            state().setBool("on", on);
            send("target", on ? "open" : "close", null);
        }

        boolean isOn() {
            return on;
        }
    }
    // @end

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/lever/), the loader of the maps, the classes of the
    // project of Tiled, and what makes an entity from each class of object of a map
    private static final class RoomPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "lever";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileMapLoader());
            Tiled.register(registry, "tiled/lever.tiled-project");
            registry.entities()
                    .register("Lever", (object, context) -> context.place(new Lever(object.name())))
                    .register("Door", (object, context) -> context.place(new Door(object.name())))
                    .register("Saw", LeverRoom::saw);
        }
    }
    // @end

    // @start region=route
    // A saw on the route of its object: the property Route, a list of points of the map (one may carry Wait and
    // Speed), or a polyline. The properties RouteSpeed, RouteMode... of the object win over the values of the code
    private static Entity saw(MapObject object, EntitySpawnContext context) {
        Entity saw = context.place(new Entity(object.name()));
        Route route = MapRoutes.read(context, MapRoutes.DEFAULT_PROPERTY);
        if (route != null) {
            RouteComponent component = saw.add(new RouteComponent(route).setSpeed(2));
            MapRoutes.configure(component, object.properties(), MapRoutes.DEFAULT_PROPERTY);
        }
        return saw;
    }
    // @end

    // @start region=world
    /** The room: the entities of the map in a new world, the signals of their first tick delivered. */
    public static EntityWorld enter(TileMap map) {
        EntityWorld world = new EntityWorld("lever-room");
        // The objects of the map become entities by their class; the links of the map are resolved before onAwake
        world.spawnMap(world.instance(map), 0, 0);
        world.update(0);
        return world;
    }
    // @end

    // @start region=signal
    /** What the game does when the player pulls the lever: a signal to the lever, delivered by the next update. */
    public static void pull(EntityWorld world, float seconds) {
        world.signals().send(world.find("lever"), "toggle", null, null);
        world.update(seconds);
    }
    // @end

    // @start region=save
    /**
     * Plays the save of a slot, a new game if the slot is empty. Null when the slot holds a save that can't be read,
     * damaged or written by a later version: it is kept until the player agrees to delete it.
     */
    public static GameSave play(GameSaves saves, String slot) throws IOException {
        SaveResult result = saves.load(slot);
        if (result.hasSave())
            return result.save();
        return result.state() == ESaveState.ABSENT ? saves.create(slot) : null;
    }

    /** The room of a game: its entities keep their state in the save, what belongs to the whole game is next to it. */
    public static EntityWorld enter(TileMap map, GameSave save) {
        EntityWorld world = new EntityWorld("lever-room").setStates(save.states());
        world.spawnMap(world.instance(map), 0, 0);
        world.update(0);
        SavedValues game = save.section("lever").values();
        game.setInt("visits", game.getInt("visits", 0) + 1);
        return world;
    }

    /**
     * Writes the save played, on a worker. The future completes once the file is written; a failure is already
     * reported by a WARNING.
     */
    public static CompletableFuture<Void> write(GameSaves saves) {
        return saves.write();
    }
    // @end
}
