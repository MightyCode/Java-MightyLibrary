package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntitySpawnContext;
import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.MapRoutes;
import io.github.mightycode.mightylib.entities.RouteComponent;
import io.github.mightycode.mightylib.main.PlayerData;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.physics.route.Route;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;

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
        world.spawnMap(map, 0, 0);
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
     * Writes what the entities remember in the data of the player (on a worker, next to the other data). The future
     * completes once the file is written; a failure is already reported by a WARNING.
     */
    public static CompletableFuture<Void> save(EntityWorld world, PlayerData data) {
        return world.states().save(data, "room-states.json");
    }

    /** What was written: nothing yet gives empty states; a world takes them with {@code setStates}. */
    public static EntityStates load(PlayerData data) {
        return EntityStates.Load(data, "room-states.json");
    }
    // @end
}
