package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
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
import java.util.stream.Collectors;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// Signals: through the links of a map and on the bus, queued and delivered after the update, in their order
@ExtendWith(BareEngineExtension.class)
class EntitySignalsTest {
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

    private List<String> warnings() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING
                && entry.category().equals("entities")).map(LogEntry::message).collect(Collectors.toList());
    }

    static final class Lever extends Entity {
        boolean pulled;

        @Override
        protected void update(float seconds) {
            if (pulled) {
                pulled = false;
                emit("toggle", null);
            }
        }
    }

    static final class Door extends Entity {
        boolean open;
        int updatesAtToggle = -1;
        int updates;

        @Override
        protected void update(float seconds) { ++updates; }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            if (signal.equals("toggle")) {
                open = !open;
                updatesAtToggle = updates;
            }
        }
    }

    // Writes every signal it receives
    static final class Journal extends Entity {
        final List<String> journal;

        Journal(String name, List<String> journal) {
            super(name);
            this.journal = journal;
        }

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            journal.add(name() + "<" + signal + (value != null ? "=" + value : "")
                    + (sender != null ? " from " + sender.name() : ""));
        }
    }

    // A map whose lever 1 targets the door 2, the lever 3 targets an object without entity (4)
    private static TileMap leverAndDoor() {
        TileMap map = new TileMap("hall", "hall.tmj");
        map.setLayers(new Vector2i(4, 4), List.of(new ObjectLayer(new MapLayer.Attributes().id(1), List.of(
                MapObject.builder(1).className("Lever").point(0, 0)
                        .properties(MapProperties.builder().object("target", 2).build()).build(),
                MapObject.builder(2).className("Door").rectangle(16, 0, 16, 32).build(),
                MapObject.builder(3).className("Lever").point(0, 0)
                        .properties(MapProperties.builder().object("target", 4).build()).build(),
                MapObject.builder(4).className("Light").point(0, 0).build()))));
        return map;
    }

    private static EntityWorld hall() {
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Lever()))
                .add("Door", (object, context) -> context.place(new Door()))
                .build());
        world.spawnMap(world.instance(leverAndDoor()), 0, 0);
        return world;
    }

    @Test
    void aLeverOpensItsDoorAfterTheUpdate() {
        EntityWorld world = hall();
        Lever lever = (Lever) world.find(new EntityId("hall", 1));
        Door door = (Door) world.find(new EntityId("hall", 2));

        lever.pulled = true;
        world.update(TICK);
        assertTrue(door.open);
        assertEquals(1, door.updatesAtToggle, "delivered after the update of every entity");
        assertEquals(0, world.signals().pending());

        lever.pulled = true;
        world.update(TICK);
        assertFalse(door.open);
    }

    @Test
    void aMissingTargetReceivesNothing() {
        EntityWorld world = hall();
        Lever dark = (Lever) world.find(new EntityId("hall", 3));
        assertEquals(0, dark.emit("toggle", null));
        assertFalse(dark.send("target", "toggle", null));

        // A target removed from the world
        Lever lever = (Lever) world.find(new EntityId("hall", 1));
        Door door = (Door) world.find(new EntityId("hall", 2));
        assertTrue(lever.send("target", "toggle", null));
        world.remove(door);
        world.update(TICK);
        assertFalse(door.open, "queued then removed: not delivered");
        assertEquals(0, lever.emit("toggle", null));

        assertThrows(IllegalStateException.class, () -> new Entity().emit("toggle", null));
    }

    /*
     * A list of objects: the lever 1 opens the doors 2 and 3 (and 9, of no entity), its list "mixed" holds an object
     * and a number (data, no link), "none" is empty
     */
    private static EntityWorld gallery(List<String> journal) {
        TileMap map = new TileMap("gallery", "gallery.tmj");
        MapProperties properties = MapProperties.builder()
                .list("doors", MapPropertyList.builder().object(3).object(9).object(2).build())
                .list("mixed", MapPropertyList.builder().object(2).integer(5).build())
                .list("none", MapPropertyList.EMPTY)
                .object("single", 2)
                .build();
        map.setLayers(new Vector2i(4, 4), List.of(new ObjectLayer(new MapLayer.Attributes().id(1), List.of(
                MapObject.builder(1).className("Lever").point(0, 0).properties(properties).build(),
                MapObject.builder(2).className("Door").name("a").point(0, 0).build(),
                MapObject.builder(3).className("Door").name("b").point(0, 0).build()))));
        EntityWorld world = new EntityWorld().setFactories(EntityFactories.builder()
                .add("Lever", (object, context) -> context.place(new Journal("lever", journal)))
                .add("Door", (object, context) -> context.place(new Journal(object.name(), journal)))
                .build());
        world.spawnMap(world.instance(map), 0, 0);
        return world;
    }

    @Test
    void aListOfObjectsLinksEachOfItsEntities() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = gallery(journal);
        Entity lever = world.find(new EntityId("gallery", 1));
        Entity a = world.find(new EntityId("gallery", 2));
        Entity b = world.find(new EntityId("gallery", 3));

        assertEquals(List.of("doors", "single"), lever.linkNames(), "each name once; a mixed or empty list: data");
        assertSame(b, lever.link("doors"), "the first of the list");
        List<Entity> out = new ArrayList<>(List.of(lever));
        assertSame(out, lever.links("doors", out));
        assertEquals(List.of(b, a), out, "in the order of the list, the object of no entity left out");
        assertNull(lever.link("mixed"));
        assertTrue(lever.links("mixed", out).isEmpty());

        assertTrue(lever.send("doors", "open", null));
        world.update(TICK);
        assertEquals(List.of("b<open from lever", "a<open from lever"), journal);

        journal.clear();
        assertEquals(3, lever.emit("ping", null), "every link: the two of the list and the single one");
        world.update(TICK);
        assertEquals(List.of("b<ping from lever", "a<ping from lever", "a<ping from lever"), journal);

        // The first one removed: the next one is the link, sent to the others only
        journal.clear();
        world.remove(b);
        world.update(TICK);
        assertSame(a, lever.link("doors"));
        assertEquals(List.of(a), lever.links("doors", out));
        assertTrue(lever.send("doors", "open", null));
        world.remove(a);
        world.update(TICK);
        assertEquals(List.of(), journal, "queued to a then removed: not delivered");
        assertFalse(lever.send("doors", "open", null), "none left");
        assertNull(lever.link("doors"));
    }

    @Test
    void deliveredInTheOrderOfEmission() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Journal a = new Journal("a", journal);
        Journal b = new Journal("b", journal);
        world.add(a);
        world.add(b);
        world.signals().subscribe("alarm", b);
        world.signals().subscribe("alarm", a);
        world.signals().subscribe("alarm", (topic, value, sender) -> journal.add("listener<" + topic));

        world.signals().send(b, "first", 1, a);
        world.signals().publish("alarm", null);
        world.signals().send(a, "last", null, null);
        assertTrue(journal.isEmpty(), "queued, not delivered");
        world.update(TICK);
        assertEquals(List.of("b<first=1 from a", "b<alarm", "a<alarm", "listener<alarm", "a<last"), journal);
    }

    @Test
    void aSignalEmittedDuringTheDeliveryArrivesInTheSameTick() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Journal end = new Journal("end", journal);
        Entity relay = new Entity("relay") {
            @Override
            protected void onSignal(String signal, Object value, Entity sender) {
                journal.add("relay<" + signal);
                world().signals().send(end, signal + "+", null, this);
            }
        };
        world.add(relay);
        world.add(end);
        world.signals().send(relay, "ping", null, null);
        world.signals().send(end, "direct", null, null);
        world.update(TICK);
        assertEquals(List.of("relay<ping", "end<direct", "end<ping+ from relay"), journal);
        assertTrue(warnings().isEmpty());
    }

    @Test
    void aLoopIsBoundedAndNamed() {
        EntityWorld world = new EntityWorld();
        world.signals().setMaxRounds(3);
        int[] received = new int[1];
        Entity echo = new Entity("echo") {
            @Override
            protected void onSignal(String signal, Object value, Entity sender) {
                ++received[0];
                world().signals().send(this, signal, null, this);
            }
        };
        world.add(echo);
        world.signals().send(echo, "ping", null, null);
        world.update(TICK);
        assertEquals(3, received[0]);
        assertEquals(1, world.signals().pending(), "the rest waits for the next tick");
        List<String> warnings = warnings();
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("\"ping\"") && warnings.get(0).contains("echo"), warnings.get(0));

        world.update(TICK);
        assertEquals(6, received[0]);
    }

    @Test
    void subscriptionsLeaveWithTheEntity() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Journal a = new Journal("a", journal);
        world.add(a);
        world.signals().subscribe("alarm", a);
        world.signals().subscribe("alarm", a);
        assertEquals(1, world.signals().subscriberCount("alarm"));
        world.remove(a);
        assertEquals(0, world.signals().subscriberCount("alarm"));
        world.signals().publish("alarm", null);
        world.update(TICK);
        assertTrue(journal.isEmpty());

        // Back in the world: not subscribed anymore
        world.add(a);
        world.signals().publish("alarm", null);
        world.update(TICK);
        assertTrue(journal.isEmpty());

        assertThrows(IllegalArgumentException.class, () -> world.signals().subscribe("alarm", new Entity()));
        world.signals().subscribe("alarm", a);
        assertTrue(world.signals().unsubscribe("alarm", a));
        assertFalse(world.signals().unsubscribe("alarm", a));
    }

    @Test
    void unsubscribedDuringTheDelivery() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Journal b = new Journal("b", journal);
        Entity a = new Entity("a") {
            @Override
            protected void onSignal(String signal, Object value, Entity sender) {
                journal.add("a<" + signal);
                world().signals().unsubscribe("alarm", b);
                world().signals().unsubscribe("alarm", this);
            }
        };
        world.add(a);
        world.add(b);
        world.signals().subscribe("alarm", a);
        world.signals().subscribe("alarm", b);
        world.signals().publish("alarm", null);
        world.update(TICK);
        assertEquals(List.of("a<alarm"), journal);
        assertEquals(0, world.signals().subscriberCount("alarm"));
    }

    // Counts the signals it receives and sends one back to its partner, until the budget of the tick is spent
    static final class Pinger extends Entity {
        Pinger partner;
        int received;
        int budget;

        @Override
        protected void onSignal(String signal, Object value, Entity sender) {
            ++received;
            if (--budget > 0)
                world().signals().send(partner, signal, null, this);
        }
    }

    @Test
    void aSignalDeliveredAllocatesNothing() {
        EntityWorld world = new EntityWorld();
        world.signals().setMaxRounds(1_000_000);
        Pinger a = new Pinger();
        Pinger b = new Pinger();
        a.partner = b;
        b.partner = a;
        world.add(a);
        world.add(b);
        Entity listener = new Entity("listener");
        world.add(listener);
        world.signals().subscribe("tick", listener);
        Allocations.assertNoAllocationPerOperation(count -> {
            a.budget = count;
            b.budget = count;
            world.signals().send(a, "ping", null, null);
            world.signals().publish("tick", Boolean.TRUE);
            world.update(TICK);
        }, 500);
    }

    @Test
    void anEntityRemovedBeforeItsAdditionLeavesTheTopicsItSubscribedTo() {
        EntityWorld world = new EntityWorld();
        Entity first = new Entity("first");
        world.add(first);
        Entity late = new Entity("late");
        world.add(new Entity("adder") {
            @Override
            protected void update(float seconds) {
                // Added during the pass: pending, in the world of the call
                world.add(late);
                world.signals().subscribe("topic", late);
                assertTrue(world.remove(late));
            }
        });
        world.update(TICK);
        assertEquals(0, world.signals().subscriberCount("topic"));
        assertEquals(0, late.topicCount());
    }
}
