package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The world of entities: hooks in their order, changes deferred to the end of a pass, components, failures
@ExtendWith(BareEngineExtension.class)
class EntityWorldTest {
    static final float TICK = 1 / 60f;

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

    private List<String> errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR && entry.category().equals("entities"))
                .map(LogEntry::message).collect(Collectors.toList());
    }

    // An entity that writes its hooks in a shared journal
    static class Recorder extends Entity {
        final List<String> journal;
        Consumer<Recorder> onUpdate = ignored -> {};

        Recorder(String name, List<String> journal) {
            super(name);
            this.journal = journal;
        }

        @Override
        protected void onAdded(EntityWorld world) { journal.add(name() + ".onAdded"); }

        @Override
        protected void onAwake() { journal.add(name() + ".onAwake"); }

        @Override
        protected void update(float seconds) {
            journal.add(name() + ".update");
            onUpdate.accept(this);
        }

        @Override
        protected void draw() { journal.add(name() + ".draw"); }

        @Override
        protected void onRemoved() { journal.add(name() + ".onRemoved"); }
    }

    static class RecordingComponent extends EntityComponent {
        final String name;
        final List<String> journal;

        RecordingComponent(String name, List<String> journal) {
            this.name = name;
            this.journal = journal;
        }

        @Override
        protected void onAdded(Entity entity) { journal.add(name + ".onAdded"); }

        @Override
        protected void update(float seconds) { journal.add(name + ".update"); }

        @Override
        protected void draw() { journal.add(name + ".draw"); }

        @Override
        protected void onRemoved() { journal.add(name + ".onRemoved"); }
    }

    @Test
    void hooksRunInTheirOrder() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder a = new Recorder("a", journal);
        a.add(new RecordingComponent("a1", journal));
        a.add(new RecordingComponent("a2", journal));
        world.add(a);
        assertEquals(List.of("a1.onAdded", "a2.onAdded", "a.onAdded", "a.onAwake"), journal);
        assertSame(world, a.world());
        assertTrue(a.isInWorld());

        journal.clear();
        world.update(TICK);
        world.draw();
        assertEquals(List.of("a1.update", "a2.update", "a.update", "a1.draw", "a2.draw", "a.draw"), journal);

        journal.clear();
        assertTrue(world.remove(a));
        assertEquals(List.of("a.onRemoved", "a1.onRemoved", "a2.onRemoved"), journal);
        assertNull(a.world());
        assertFalse(a.isInWorld());
        assertEquals(0, world.size());
    }

    @Test
    void updatedInTheOrderOfAddition() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        for (String name : List.of("c", "a", "b"))
            world.add(new Recorder(name, journal));
        journal.clear();
        world.update(TICK);
        assertEquals(List.of("c.update", "a.update", "b.update"), journal);
    }

    @Test
    void anAdditionDuringTheUpdateIsUpdatedFromTheNextTick() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder spawner = new Recorder("spawner", journal);
        Recorder spawned = new Recorder("spawned", journal);
        spawner.onUpdate = self -> {
            if (spawned.world() == null)
                self.world().add(spawned);
        };
        world.add(spawner);
        journal.clear();

        world.update(TICK);
        assertEquals(List.of("spawner.update", "spawned.onAdded", "spawned.onAwake"), journal);
        assertEquals(2, world.size());

        journal.clear();
        world.update(TICK);
        assertEquals(List.of("spawner.update", "spawned.update"), journal);
    }

    @Test
    void aRemovalDuringTheUpdateStopsTheEntityAtOnceAndLeavesAtTheEnd() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder killer = new Recorder("killer", journal);
        Recorder victim = new Recorder("victim", journal);
        killer.onUpdate = self -> {
            assertTrue(world.remove(victim));
            // Still in the list until the end of the pass
            assertEquals(2, world.size());
            assertFalse(victim.isInWorld());
        };
        world.add(killer);
        world.add(victim);
        journal.clear();

        world.update(TICK);
        assertEquals(List.of("killer.update", "victim.onRemoved"), journal);
        assertEquals(List.of(killer), world.entities());
    }

    @Test
    void anEntityRemovedTwiceLeavesOnce() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder a = new Recorder("a", journal);
        world.add(a);
        journal.clear();

        assertTrue(world.remove(a));
        assertFalse(world.remove(a));
        assertFalse(a.removeFromWorld());
        assertEquals(List.of("a.onRemoved"), journal);

        // Twice during a pass: one removal too
        Recorder b = new Recorder("b", journal);
        world.add(b);
        journal.clear();
        b.onUpdate = self -> {
            assertTrue(self.removeFromWorld());
            assertFalse(self.removeFromWorld());
        };
        world.update(TICK);
        assertEquals(List.of("b.update", "b.onRemoved"), journal);
    }

    @Test
    void anEntityAddedThenRemovedInTheSamePassGetsNoHook() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder spawner = new Recorder("spawner", journal);
        Recorder ghost = new Recorder("ghost", journal);
        spawner.onUpdate = self -> {
            world.add(ghost);
            assertTrue(world.remove(ghost));
        };
        world.add(spawner);
        journal.clear();
        world.update(TICK);
        assertEquals(List.of("spawner.update"), journal);
        assertNull(ghost.world());
    }

    @Test
    void anEntityIsInOneWorldAtATime() {
        EntityWorld first = new EntityWorld();
        EntityWorld second = new EntityWorld("second");
        Entity entity = new Entity("e");
        first.add(entity);
        assertThrows(IllegalStateException.class, () -> second.add(entity));
        assertThrows(IllegalStateException.class, () -> first.add(entity));
        assertFalse(second.remove(entity));

        first.remove(entity);
        second.add(entity);
        assertSame(second, entity.world());
    }

    @Test
    void componentsAddedAndRemovedInAWorld() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder a = new Recorder("a", journal);
        world.add(a);
        journal.clear();

        RecordingComponent c1 = a.add(new RecordingComponent("c1", journal));
        assertEquals(List.of("c1.onAdded"), journal);
        assertSame(a, c1.entity());
        assertSame(c1, a.component(RecordingComponent.class));

        journal.clear();
        assertTrue(a.remove(c1));
        assertFalse(a.remove(c1));
        assertEquals(List.of("c1.onRemoved"), journal);
        assertTrue(a.components().isEmpty());
        assertNull(a.component(RecordingComponent.class));

        // Belongs to one entity for its whole life
        assertThrows(IllegalStateException.class, () -> new Entity().add(c1));
    }

    @Test
    void aComponentRemovedDuringTheUpdateOfItsEntity() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder a = new Recorder("a", journal);
        RecordingComponent first = a.add(new RecordingComponent("first", journal));
        RecordingComponent second = a.add(new RecordingComponent("second", journal) {
            @Override
            protected void update(float seconds) {
                super.update(seconds);
                entity().remove(first);
                entity().remove(this);
            }
        });
        world.add(a);
        journal.clear();

        world.update(TICK);
        assertEquals(List.of("first.update", "second.update", "first.onRemoved", "second.onRemoved", "a.update"),
                journal);
        assertTrue(a.components().isEmpty());
        assertSame(a, second.entity());
    }

    @Test
    void aFailingHookIsAnErrorThatRemovesTheEntity() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Recorder broken = new Recorder("broken", journal);
        broken.onUpdate = self -> {
            throw new IllegalStateException("boom");
        };
        Recorder healthy = new Recorder("healthy", journal);
        world.add(broken);
        world.add(healthy);
        journal.clear();

        world.update(TICK);
        assertEquals(List.of("broken.update", "healthy.update", "broken.onRemoved"), journal);
        assertEquals(List.of(healthy), world.entities());
        List<String> errors = errors();
        assertEquals(1, errors.size(), errors.toString());
        assertTrue(errors.get(0).contains("Recorder \"broken\"") && errors.get(0).contains("update"), errors.get(0));

        // The game goes on
        journal.clear();
        world.update(TICK);
        assertEquals(List.of("healthy.update"), journal);
    }

    @Test
    void aFailingOnAddedRemovesTheEntityWithoutOnRemoved() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        Entity entity = new Entity("e");
        entity.add(new RecordingComponent("ok", journal));
        entity.add(new RecordingComponent("bad", journal) {
            @Override
            protected void onAdded(Entity entity) {
                super.onAdded(entity);
                throw new IllegalArgumentException("no");
            }
        });
        entity.add(new RecordingComponent("never", journal));
        world.add(entity);

        assertEquals(List.of("ok.onAdded", "bad.onAdded", "ok.onRemoved", "bad.onRemoved"), journal);
        assertEquals(0, world.size());
        assertEquals(1, errors().size());
    }

    @Test
    void updateDuringAPassIsRefused() {
        EntityWorld world = new EntityWorld();
        Recorder entity = new Recorder("e", new ArrayList<>());
        List<RuntimeException> refused = new ArrayList<>();
        entity.onUpdate = self -> {
            try {
                world.update(TICK);
            } catch (IllegalStateException e) {
                refused.add(e);
            }
        };
        world.add(entity);
        world.update(TICK);
        assertEquals(1, refused.size());
    }

    @Test
    void clearRemovesEverything() {
        List<String> journal = new ArrayList<>();
        EntityWorld world = new EntityWorld();
        world.add(new Recorder("a", journal));
        world.add(new Recorder("b", journal));
        journal.clear();
        world.clear();
        assertEquals(List.of("a.onRemoved", "b.onRemoved"), journal);
        assertEquals(0, world.size());
    }

    // An entity with a component, both counting
    static final class Counter extends Entity {
        int updates;

        @Override
        protected void update(float seconds) { ++updates; }
    }

    static final class CountingComponent extends EntityComponent {
        int updates;

        @Override
        protected void update(float seconds) { ++updates; }
    }

    @Test
    void anUpdateAllocatesNothing() {
        EntityWorld world = new EntityWorld();
        for (int i = 0; i < 500; ++i) {
            Counter counter = new Counter();
            counter.add(new CountingComponent());
            counter.setName("counter" + (i % 10));
            world.add(counter);
        }
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.update(TICK);
        }, 2000);
    }
}
