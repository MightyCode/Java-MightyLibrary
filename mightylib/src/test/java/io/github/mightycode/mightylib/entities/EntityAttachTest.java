package io.github.mightycode.mightylib.entities;

import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// One entity carried by another: placed at the end of the update of its carrier, let go when the carrier leaves
class EntityAttachTest {
    // Moves by (dx, dy) at each update
    static final class Walker extends Entity {
        final float dx;
        final float dy;

        Walker(String name, float dx, float dy) {
            super(name);
            this.dx = dx;
            this.dy = dy;
        }

        @Override
        protected void update(float seconds) {
            moveBy(dx, dy);
        }
    }

    // Reads the position of the entity it watches at its update
    static final class Watcher extends Entity {
        final Entity watched;
        float seenX;

        Watcher(Entity watched) {
            this.watched = watched;
        }

        @Override
        protected void update(float seconds) {
            seenX = watched.x();
        }
    }

    @Test
    void theCarriedEntityFollowsItsCarrierInTheSameTick() {
        EntityWorld world = new EntityWorld();
        Walker player = new Walker("player", 2, 0);
        player.setBox(10, 20, 1, 2);
        Entity crate = new Entity("crate").setSize(1, 1);
        world.add(player);
        world.add(crate);
        Watcher watcher = new Watcher(crate);
        world.add(watcher);

        crate.attachTo(player, 0, -1);
        // Placed at once
        assertEquals(10, crate.x());
        assertEquals(19, crate.y());
        assertSame(player, crate.carrier());
        assertEquals(List.of(crate), player.carried());

        world.update(TICK);
        assertEquals(12, crate.x());
        assertEquals(19, crate.y());
        // An entity updated after the carrier sees the carried one where it is this tick
        assertEquals(12, watcher.seenX);
    }

    @Test
    void aChainOfCarriersAndNoCycle() {
        EntityWorld world = new EntityWorld();
        Walker a = new Walker("a", 1, 0);
        Entity b = new Entity("b");
        Entity c = new Entity("c");
        world.add(a);
        world.add(b);
        world.add(c);
        b.attachTo(a, 0, -1);
        c.attachTo(b, 0, -1);
        world.update(TICK);
        assertEquals(1, c.x());
        assertEquals(-2, c.y());

        assertThrows(IllegalArgumentException.class, () -> a.attachTo(c, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> a.attachTo(a, 0, 0));
    }

    @Test
    void attachingAgainChangesTheCarrierAndDetachLetsGo() {
        EntityWorld world = new EntityWorld();
        Walker first = new Walker("first", 1, 0);
        Walker second = new Walker("second", 0, 1);
        second.setPosition(100, 100);
        Entity crate = new Entity("crate");
        world.add(first);
        world.add(second);
        world.add(crate);

        crate.attachTo(first, 0, 0);
        crate.attachTo(second, 1, 1);
        assertTrue(first.carried().isEmpty());
        assertEquals(List.of(crate), second.carried());
        assertEquals(101, crate.x());

        crate.detach();
        assertNull(crate.carrier());
        assertEquals(0, crate.carryOffsetX());
        world.update(TICK);
        assertEquals(101, crate.x());
        assertEquals(101, crate.y());
    }

    @Test
    void aRemovedCarrierLetsGoOfWhatItCarries() {
        EntityWorld world = new EntityWorld();
        Walker player = new Walker("player", 1, 0);
        Entity crate = new Entity("crate");
        world.add(player);
        world.add(crate);
        crate.attachTo(player, 0, -1);

        world.remove(player);
        assertNull(crate.carrier());
        assertTrue(player.carried().isEmpty());
        // Not removed with it
        assertTrue(crate.isInWorld());

        // A removed carried entity lets go of its carrier too
        world.add(player);
        crate.attachTo(player, 0, -1);
        world.remove(crate);
        assertTrue(player.carried().isEmpty());
        assertNull(crate.carrier());
    }

    @Test
    void entitiesOfTwoWorldsCantBeAttached() {
        EntityWorld first = new EntityWorld();
        EntityWorld second = new EntityWorld("second");
        Entity a = new Entity("a");
        Entity b = new Entity("b");
        first.add(a);
        second.add(b);
        assertThrows(IllegalArgumentException.class, () -> a.attachTo(b, 0, 0));
    }
}
