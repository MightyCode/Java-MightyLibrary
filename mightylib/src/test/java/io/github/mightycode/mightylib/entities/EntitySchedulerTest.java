package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.scheduling.SavedAction;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The scheduler of an entity: moved by its updates, before its components, cancelled when it leaves its world
@ExtendWith(BareEngineExtension.class)
class EntitySchedulerTest {
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;
    private final List<String> calls = new ArrayList<>();
    private final EntityWorld world = new EntityWorld();

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private final class Recorder extends Entity {
        // Asked while it leaves
        boolean asksWhenRemoved;

        @Override
        protected void update(float seconds) {
            calls.add("update");
        }

        @Override
        protected void onRemoved() {
            calls.add("onRemoved");
            if (asksWhenRemoved)
                scheduler().after(0, call("asked by onRemoved"));
        }
    }

    private Runnable call(String name) {
        return () -> calls.add(name);
    }

    private List<String> update(float seconds) {
        calls.clear();
        world.update(seconds);
        return List.copyOf(calls);
    }

    private Recorder added() {
        Recorder entity = new Recorder();
        world.add(entity);
        return entity;
    }

    @Test
    void itsActionsComeBeforeItsComponentsThenItsUpdate() {
        Recorder entity = added();
        entity.add(new EntityComponent() {
            @Override
            protected void update(float seconds) {
                calls.add("component");
            }
        });
        entity.scheduler().after(1, call("action"));

        assertEquals(List.of("component", "update"), update(0.5f));
        assertEquals(List.of("action", "component", "update"), update(0.5f));
        assertSame(entity.scheduler(), entity.scheduler());
    }

    @Test
    void anActionAskedBeforeTheWorldWaitsForTheFirstUpdate() {
        Recorder entity = new Recorder();
        entity.scheduler().after(0, call("action"));
        world.update(5);
        world.add(entity);
        assertEquals(List.of(), calls);
        assertEquals(List.of("action", "update"), update(0));
    }

    @Test
    void itWaitsOutOfTheActiveArea() {
        Recorder entity = added();
        entity.setBox(100, 0, 1, 1);
        world.setActiveArea(0, 0, 10, 10);
        entity.scheduler().after(1, call("action"));

        assertEquals(List.of(), update(5));
        assertEquals(1, entity.scheduler().actions().get(0).remaining());
        entity.setPosition(0, 0);
        assertEquals(List.of("action", "update"), update(1));
    }

    @Test
    void itWaitsWhileItsWorldIsPaused() {
        ManualClock clock = new ManualClock();
        world.setClock(clock);
        added().scheduler().after(1, call("action"));

        clock.setPaused(true).tick(5);
        world.update();
        assertEquals(List.of(), calls);
        clock.setPaused(false).tick(1);
        world.update();
        assertEquals(List.of("action", "update"), calls);
    }

    @Test
    void aRemovalCancelsItsActions() {
        Recorder entity = added();
        entity.scheduler().after(0, call("action"));
        entity.asksWhenRemoved = true;
        assertTrue(world.remove(entity));

        assertEquals(0, entity.scheduler().size(), "what onRemoved asked included");
        world.add(entity);
        assertEquals(List.of("update"), update(1), "nothing of its last stay in a world");
        entity.scheduler().after(0, call("new"));
        assertEquals(List.of("new", "update"), update(1));
    }

    @Test
    void anEntityRemovedBeforeItEntersHasNoActionLeft() {
        Recorder entity = new Recorder();
        Recorder adder = added();
        adder.scheduler().after(0, () -> {
            world.add(entity);
            entity.scheduler().after(0, call("action"));
            assertTrue(world.remove(entity));
            assertEquals(0, entity.scheduler().size());
        });
        assertEquals(List.of("update"), update(1));
        assertFalse(entity.isInWorld());
    }

    @Test
    void anActionThatRemovesItsEntityIsTheLastOne() {
        Recorder entity = added();
        entity.scheduler().after(0, entity::removeFromWorld);
        entity.scheduler().after(0, call("never"));
        entity.scheduler().sequence().run(call("never")).start();

        assertEquals(List.of("onRemoved"), update(1));
        assertEquals(0, entity.scheduler().size());
        assertNull(entity.world());
    }

    @Test
    void anActionThatThrowsRemovesItsEntityOnly() {
        Recorder entity = added();
        Recorder other = added();
        entity.scheduler().after(0, () -> {
            throw new IllegalArgumentException("broken");
        });
        entity.scheduler().after(0, call("never"));
        other.scheduler().after(0, call("other"));

        assertEquals(List.of("other", "update", "onRemoved"), update(1));
        assertFalse(entity.isInWorld());
        assertTrue(other.isInWorld());
        assertEquals(1, logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR
                && entry.message().contains("scheduler threw")).count(), logs.toString());
    }

    @Test
    void aClearedWorldCancelsEverything() {
        Recorder entity = added();
        entity.scheduler().every(1, call("action"));
        world.clear();
        assertEquals(0, entity.scheduler().size());
    }

    // ---- The actions to save ----

    // A door of a map, shut three seconds after it opened
    private final class Door extends Entity {
        SavedAction shut;

        @Override
        protected void onAwake() {
            shut = scheduler().saved("shut", call("shut"));
        }
    }

    private Door door() {
        Door door = new Door();
        door.setId(new EntityId("room", 1), null);
        world.add(door);
        return door;
    }

    @Test
    void anActionToSaveGoesOnInTheNextVisitAndInTheGameLoaded() {
        Door door = door();
        assertFalse(door.shut.isPending());
        assertFalse(world.states().has(door.id()));
        door.shut.after(3);
        world.update(1);
        assertTrue(world.states().has(door.id()));
        world.remove(door);
        world.update(5);

        door = door();
        assertEquals(2, door.shut.remaining());
        world.update(1);
        world.setStates(EntityStates.FromJson(new JSONObject(world.states().toJson().toString())));
        world.remove(door);
        door = door();
        assertEquals(1, door.shut.remaining());
        calls.clear();
        world.update(1);
        assertEquals(List.of("shut"), calls);
        assertFalse(world.states().has(door.id()));
    }

    @Test
    void anActionToSaveFollowsTheStateOfItsEntity() {
        Door door = door();
        EntityId id = door.id(), other = new EntityId("other", 1);
        door.shut.after(3);
        world.states().renameMap("room", "other");
        assertTrue(world.states().has(other));
        world.states().move(other, id);
        assertTrue(world.states().has(id));
        door.removeForGood();
        assertFalse(world.states().toJson().toString().contains("shut"));

        world.states().setRemovedForGood(id, false);
        door().shut.after(3);
        world.states().resetMap("room");
        assertFalse(world.states().has(id));
        door = door();
        door.shut.after(3);
        world.states().resetMap("room");
        door.shut.after(2);
        assertTrue(world.states().has(id), "asked after its state was forgotten");
        Entity made = new Entity();
        world.add(made);
        assertThrows(IllegalStateException.class, () -> made.scheduler().saved("shut", () -> {}));
    }
}
