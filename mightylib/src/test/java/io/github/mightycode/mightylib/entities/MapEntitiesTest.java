package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The entities of a map built in Java: made by their factories, placed, layered, linked, grouped
@ExtendWith(BareEngineExtension.class)
class MapEntitiesTest {
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    static final class Door extends Entity {
        boolean awakeSawLever;
    }

    static final class Lever extends Entity {
        Entity targetAtAwake;
        Entity targetAtAdded;

        @Override
        protected void onAdded(EntityWorld world) {
            targetAtAdded = link("target");
        }

        @Override
        protected void onAwake() {
            targetAtAwake = link("target");
        }
    }

    /*
     * A map of 4 x 2 tiles of 16 pixels at 16 pixels per unit: Back (tiles), Logic (objects), Front (tiles),
     * Actors (objects). Logic: a lever (1) whose target is the door (2), the door, a light (3, no factory), a lever
     * (4) whose target is the light. Actors: a point Spawn (5), a Broken (6) whose factory throws.
     */
    static TileMap room() {
        Vector2i size = new Vector2i(4, 2);
        TileMap map = new TileMap("room", "room.tmj");
        MapObject lever = MapObject.builder(1).className("Lever").rectangle(16, 0, 16, 16)
                .properties(MapProperties.builder().object("target", 2).integer("power", 3).build()).build();
        MapObject door = MapObject.builder(2).className("Door").rectangle(48, 0, 16, 32).build();
        MapObject light = MapObject.builder(3).className("Light").point(8, 8).build();
        MapObject dark = MapObject.builder(4).className("Lever").rectangle(0, 16, 16, 16)
                .properties(MapProperties.builder().object("target", 3).build()).build();
        MapObject spawn = MapObject.builder(5).className("Spawn").point(32, 24).build();
        MapObject broken = MapObject.builder(6).className("Broken").point(0, 0).build();
        map.setLayers(size, List.of(
                new TileLayer(size, new MapLayer.Attributes().id(10).name("Back")),
                new ObjectLayer(new MapLayer.Attributes().id(11).name("Logic"), List.of(lever, door, light, dark)),
                new TileLayer(size, new MapLayer.Attributes().id(12).name("Front")),
                new ObjectLayer(new MapLayer.Attributes().id(13).name("Actors"), List.of(spawn, broken))));
        return map;
    }

    static EntityFactories factories() {
        return EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Lever()))
                .add("Door", (object, context) -> context.place(new Door()))
                .add("Spawn", (object, context) -> context.place(new Entity("spawn")).setSize(1, 2))
                .add("Broken", (object, context) -> {
                    throw new IllegalStateException("broken factory");
                })
                .build();
    }

    @Test
    void entitiesMadeAtTheirPlaceInTheirLayer() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        TileMap map = room();
        assertEquals(1, map.pixelsPerUnit(), 1e-6, "pixels per unit of a map built in Java");
        EntityGroup group = world.spawnMap(world.instance(map), 100, 50);

        assertEquals("room", group.name());
        assertEquals(4, group.entities().size(), "the light has no factory, the broken one threw");
        Lever lever = (Lever) world.find(new EntityId("room", 1));
        assertNotNull(lever);
        assertEquals(new EntityId("room", 1), lever.id());
        assertEquals(116, lever.x());
        assertEquals(50, lever.y());
        assertEquals(16, lever.width());
        assertEquals(1, lever.layer(), "the index of its object layer");
        assertSame(group, lever.group());

        Entity spawn = world.find(new EntityId("room", 5));
        assertEquals(132, spawn.x());
        assertEquals(74, spawn.y());
        assertEquals(1, spawn.width(), "sized by its factory");
        assertEquals(3, spawn.layer());

        assertNull(world.find(new EntityId("room", 3)), "no factory: data of the map");
        long errors = logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().contains("Broken") && entry.message().contains("6")).count();
        assertEquals(1, errors);
    }

    @Test
    void anEntityOfTheMapKeepsItsObject() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        TileMap map = room();
        world.spawnMap(world.instance(map), 0, 0);
        ObjectLayer logic = (ObjectLayer) map.layers().get(1);

        assertSame(logic.objects().get(0), world.find(new EntityId("room", 1)).mapObject());
        assertSame(logic.objects().get(1), world.find(new EntityId("room", 2)).mapObject());

        Entity byCode = new Entity("free");
        world.add(byCode);
        assertNull(byCode.mapObject(), "made by the code");
    }

    @Test
    void linksResolvedBeforeOnAwake() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        world.spawnMap(world.instance(room()), 0, 0);
        Lever lever = (Lever) world.find(new EntityId("room", 1));
        Door door = (Door) world.find(new EntityId("room", 2));
        assertSame(door, lever.link("target"));
        assertSame(door, lever.targetAtAwake, "linked at onAwake");
        assertSame(door, lever.targetAtAdded, "linked from onAdded on, the door maybe not added yet");
        assertEquals(List.of("target"), lever.linkNames());
        assertNull(lever.link("power"), "not an object property");
        assertNull(lever.link("absent"));

        // Target without entity
        Lever dark = (Lever) world.find(new EntityId("room", 4));
        assertNull(dark.link("target"));
        assertNull(dark.targetAtAwake);

        // A target removed is no longer linked
        world.remove(door);
        assertNull(lever.link("target"));
    }

    @Test
    void onAwakeAfterTheWholeGroup() {
        List<String> journal = new ArrayList<>();
        EntityFactories journaling = EntityFactories.builder()
                .add("Lever", (object, context) -> new Entity("lever" + object.id()) {
                    @Override
                    protected void onAdded(EntityWorld world) { journal.add(name() + ".onAdded"); }

                    @Override
                    protected void onAwake() { journal.add(name() + ".onAwake"); }
                })
                .build();
        EntityWorld world = new EntityWorld().setFactories(journaling);
        world.spawnMap(world.instance(room()), 0, 0);
        assertEquals(List.of("lever1.onAdded", "lever4.onAdded", "lever1.onAwake", "lever4.onAwake"), journal);
    }

    @Test
    void aGroupRemovedLeavesTheOthers() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        Entity player = new Entity("player");
        world.add(player);
        EntityGroup first = world.spawnMap(world.instance(room()), 0, 0);
        EntityGroup second = world.spawnMap(world.instance(room()), 64, 0);
        assertEquals(9, world.size());
        assertEquals(List.of(first, second), world.groups());
        // Two groups of one map: the same identifiers, two places
        assertEquals(16, first.entities().get(0).x());
        assertEquals(80, second.entities().get(0).x());
        assertSame(first.entities().get(0), world.find(new EntityId("room", 1)));
        // Links stay in their group
        assertSame(second.entities().get(1), second.entities().get(0).link("target"));

        world.removeGroup(first);
        assertTrue(first.isRemoved());
        assertEquals(List.of(second), world.groups());
        assertEquals(5, world.size());
        assertTrue(player.isInWorld());
        assertSame(second.entities().get(0), world.find(new EntityId("room", 1)));
        assertThrows(IllegalArgumentException.class, () -> new EntityWorld("other").removeGroup(second));

        world.clear();
        assertTrue(second.isRemoved());
        assertTrue(world.groups().isEmpty());
    }

    @Test
    void spawnedDuringAnUpdateAddedAtItsEnd() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        EntityGroup[] spawned = new EntityGroup[1];
        world.add(new Entity("exit") {
            @Override
            protected void update(float seconds) {
                if (spawned[0] == null) {
                    spawned[0] = world().spawnMap("next", world().instance("next", room()), 0, 0);
                    assertEquals(1, world().size(), "not yet in the world");
                }
            }
        });
        world.update(EntityWorldTest.TICK);
        assertEquals(5, world.size());
        Lever lever = (Lever) world.find(new EntityId("next", 1));
        assertSame(world.find(new EntityId("next", 2)), lever.targetAtAwake);
    }

    // The states of the entities and the tiles under one name: reset together
    @Test
    void aMapSpawnedUnderTheNameOfItsInstance() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        assertEquals("cellar", world.spawnMap(world.instance("cellar", room()), 0, 0).name());
        assertEquals("room", world.spawnMap(world.instance(room()), 0, 0).name());
        assertEquals("room", world.spawnMap(new TileMapInstance(room()), 0, 0).name(), "kept by no save");
        assertEquals("attic", world.spawnMap("attic", world.instance("cellar", room()), 0, 0).name());
    }

    @Test
    void namesOfMapsChecked() {
        EntityWorld world = new EntityWorld().setFactories(factories());
        assertThrows(IllegalArgumentException.class, () -> world.spawnMap("a#b", new TileMapInstance(room()), 0, 0));
        assertThrows(IllegalArgumentException.class, () -> world.spawnMap("", new TileMapInstance(room()), 0, 0));
        assertEquals(new EntityId("room", 12), EntityId.parse("room#12"));
        assertEquals("room#12", new EntityId("room", 12).toString());
        assertThrows(IllegalArgumentException.class, () -> EntityId.parse("room"));
        assertThrows(IllegalArgumentException.class, () -> EntityId.parse("room#x"));
    }
}
