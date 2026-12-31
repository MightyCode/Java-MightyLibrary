package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeZoneComponent: the entities told in and out during the update of the entity of the zone, one exit per entry
@ExtendWith(BareEngineExtension.class)
class EntityZoneTest {
    private static final float TICK = 1 / 60f;

    private final List<String> events = new ArrayList<>();
    private ArcadeWorld2D physics;
    private EntityWorld world;

    @BeforeEach
    void setUp() {
        physics = new ArcadeWorld2D();
        world = new EntityWorld().setPhysics(physics);
    }

    private class Recorder implements IZoneListener {
        @Override
        public void onZoneEnter(Entity other) { events.add("+" + other.name()); }

        @Override
        public void onZoneExit(Entity other) { events.add("-" + other.name() + (other.isInWorld() ? "" : " gone")); }
    }

    private Entity entity(String name, float x, float y, float width, float height) {
        Entity entity = new Entity(name);
        entity.setBox(x, y, width, height);
        return entity;
    }

    private Entity actor(String name, float x) {
        Entity actor = entity(name, x, 0, 8, 8);
        actor.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(actor);
        return actor;
    }

    private ArcadeZoneComponent zone(float x, float width) {
        ArcadeZoneComponent zone = new ArcadeZoneComponent().setListener(new Recorder());
        Entity owner = entity("zone", x, 0, width, 20);
        owner.add(zone);
        world.add(owner);
        return zone;
    }

    private static ArcadeBody body(Entity entity) {
        return entity.component(ArcadeBodyComponent.class).body();
    }

    // The events told by one tick
    private List<String> tick() {
        events.clear();
        physics.step(TICK);
        world.update(TICK);
        return new ArrayList<>(events);
    }

    private List<String> update() {
        events.clear();
        world.update(TICK);
        return new ArrayList<>(events);
    }

    @Test
    void entersThenExits() {
        ArcadeZoneComponent zone = zone(20, 20);
        Entity a = actor("a", 0);
        body(a).setVelocity(60 * 13, 0);
        assertEquals(List.of("+a"), tick());
        assertEquals(List.of(a), zone.entities());
        assertTrue(zone.contains(a));
        assertEquals(List.of(), tick());
        assertEquals(List.of(), tick());
        assertEquals(List.of("-a"), tick());
        assertTrue(zone.entities().isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> zone.entities().add(a));
    }

    @Test
    void anEntityDestroyedInTheZone() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity a = actor("a", 0);
        Entity b = actor("b", 20);
        assertEquals(List.of("+a", "+b"), tick());

        // Its removal asked: gone already, before its body leaves the physics
        world.remove(a);
        assertEquals(List.of("-a gone"), tick());
        assertEquals(List.of(b), zone.entities());
        assertEquals(List.of(), tick());
    }

    @Test
    void severalExitsAreTakenOutOneAtATime() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity a = actor("a", 0);
        Entity b = actor("b", 20);
        tick();
        zone.setListener(new IZoneListener() {
            @Override
            public void onZoneExit(Entity other) { events.add(other.name() + zone.entities().size()); }
        });
        world.remove(a);
        world.remove(b);
        assertEquals(List.of("a1", "b0"), tick());
    }

    @Test
    void aBodyPutBackBeforeAStepNeverLeft() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity a = actor("a", 0);
        tick();
        a.component(ArcadeBodyComponent.class).setSolid(false).setSolid(true);
        assertEquals(List.of(), update());
        assertEquals(List.of(a), zone.entities());
        assertEquals(List.of(), tick());

        // Its body made again, elsewhere: the next step knows
        a.remove(a.component(ArcadeBodyComponent.class));
        a.setPosition(500, 0);
        a.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        assertEquals(List.of(), update());
        assertEquals(List.of("-a"), tick());

        // A zone disabled empties whatever the body
        a.component(ArcadeBodyComponent.class).body().setPosition(0, 0);
        assertEquals(List.of("+a"), tick());
        a.component(ArcadeBodyComponent.class).setSolid(false).setSolid(true);
        zone.setEnabled(false);
        assertEquals(List.of("-a"), update());
    }

    @Test
    void aListenerThatThrowsTakesItsEntityOut() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity owner = zone.entity();
        actor("a", 0);
        zone.setListener(new IZoneListener() {
            @Override
            public void onZoneEnter(Entity other) { throw new IllegalStateException("enter"); }
        });
        tick();
        assertFalse(owner.isInWorld());
        tick();
        assertTrue(physics.zones().isEmpty());
        assertTrue(zone.entities().isEmpty());
    }

    @Test
    void anObjectPickedUpThenPutDown() {
        zone(0, 50);
        Entity a = actor("a", 0);
        tick();
        a.component(ArcadeBodyComponent.class).setSolid(false);
        assertEquals(List.of("-a"), tick());
        a.component(ArcadeBodyComponent.class).setSolid(true);
        assertEquals(List.of("+a"), tick());
    }

    @Test
    void followsTheBodyOfItsEntityToTheEndOfTheStep() {
        Entity guard = entity("guard", 0, 0, 8, 8);
        // The zone added before the body, the body with an offset
        ArcadeZoneComponent sight = guard.add(new ArcadeZoneComponent().setBox(8, 0, 10, 8)
                .setListener(new Recorder()));
        ArcadeBody guardBody = physics.createActor(2, 0, 4, 8);
        guard.add(new ArcadeBodyComponent(guardBody).setOffset(2, 0));
        world.add(guard);
        guardBody.setVelocity(600, 0);
        actor("a", 26);

        // The guard at 10 at the end of the step: its sight from 18 to 28, itself not noticed
        assertEquals(List.of("+a"), tick());
        assertEquals(18, sight.zone().x());
        assertSame(guardBody, sight.zone().attachedTo());
        assertSame(guard, sight.zone().userData());

        // The body taken out: where the entity is
        guard.component(ArcadeBodyComponent.class).setSolid(false);
        guard.setPosition(100, 0);
        update();
        assertNull(sight.zone().attachedTo());
        assertEquals(108, sight.zone().x());
        assertEquals(List.of("-a"), tick());
    }

    @Test
    void severalBoxesCountOnce() {
        ArcadeZoneComponent zone = zone(0, 50).setDetects(SOLID_BIT);
        assertEquals(SOLID_BIT, zone.detects());
        Entity door = entity("door", 0, 0, 8, 8);
        ArcadeBodyComponent boxes = new ArcadeBodyComponent(physics.createKinematic(0, 0, 8, 8));
        boxes.addPart(physics.createKinematic(30, 0, 8, 8));
        door.add(boxes);
        world.add(door);
        assertEquals(List.of("+door"), tick());
        // The first box out, the other still in, then both
        door.component(ArcadeBodyComponent.class).body().setPosition(-20, 0);
        assertEquals(List.of(), tick());
        door.component(ArcadeBodyComponent.class).body().setPosition(-60, 0);
        assertEquals(List.of("-door"), tick());
    }

    @Test
    void itsOwnBoxesAreNeverNoticed() {
        Entity door = entity("door", 0, 0, 8, 8);
        ArcadeBodyComponent boxes = new ArcadeBodyComponent(physics.createKinematic(0, 0, 8, 8));
        boxes.addPart(physics.createKinematic(30, 0, 8, 8));
        door.add(boxes);
        ArcadeZoneComponent zone = door.add(new ArcadeZoneComponent().setBox(-10, -10, 100, 100)
                .setDetects(ACTOR_BIT | SOLID_BIT).setListener(new Recorder()));
        world.add(door);
        assertEquals(List.of(), tick());
        assertTrue(zone.entities().isEmpty());
        assertTrue(zone.zone().isEmpty());
    }

    @Test
    void carriedByAnEntityUpdatedAfterIt() {
        ArcadeZoneComponent zone = zone(0, 10);
        Entity carrier = new Entity("carrier") {
            @Override
            protected void update(float seconds) { setPosition(x() + 100, 0); }
        };
        world.add(carrier);
        world.update(TICK);
        zone.entity().attachTo(carrier, 5, 0);
        update();
        // At the end of the pass, where the carrier moved it
        assertEquals(carrier.x() + 5, zone.zone().x());
        actor("a", carrier.x() + 5);
        update();
        physics.step(TICK);
        assertEquals(carrier.x() + 5, zone.zone().x());
    }

    @Test
    void carriedFollowsTheBodyOfItsCarrierToTheEndOfTheStep() {
        ArcadeZoneComponent zone = zone(0, 10);
        Entity guard = entity("guard", 0, 0, 8, 8);
        ArcadeBody guardBody = physics.createActor(2, 0, 4, 8);
        guard.add(new ArcadeBodyComponent(guardBody).setOffset(2, 0));
        world.add(guard);
        // Held by a hand without body, itself held by the guard
        Entity hand = entity("hand", 0, 0, 1, 1);
        world.add(hand);
        hand.attachTo(guard, 8, 0);
        zone.entity().attachTo(hand, 4, 0);
        update();
        assertSame(guardBody, zone.zone().attachedTo());
        assertEquals(12, zone.zone().x());

        // The guard at 10 at the end of the step: the zone from 22 to 32, in the same step
        guardBody.setVelocity(600, 0);
        actor("a", 26);
        assertEquals(List.of("+a"), tick());
        assertEquals(22, zone.zone().x());
        assertEquals(22, zone.entity().x());

        // Put down: where the entity is
        guardBody.setVelocity(0, 0);
        zone.entity().detach();
        update();
        assertNull(zone.zone().attachedTo());
        assertEquals(22, zone.zone().x());
    }

    @Test
    void carriedNoticesItsCarrier() {
        ArcadeZoneComponent zone = zone(0, 10);
        Entity guard = actor("guard", 0);
        zone.entity().attachTo(guard, 0, 0);
        update();
        assertEquals(List.of("+guard"), tick());
        assertNull(zone.zone().excluded());
    }

    @Test
    void carriedByABodyOutOfThePhysics() {
        ArcadeZoneComponent zone = zone(0, 10);
        Entity crate = actor("crate", 0);
        Entity guard = actor("guard", 50);
        crate.component(ArcadeBodyComponent.class).setSolid(false);
        crate.attachTo(guard, 0, -8);
        zone.entity().attachTo(crate, 2, 0);
        update();
        assertSame(body(guard), zone.zone().attachedTo());
        assertEquals(52, zone.zone().x());
        assertEquals(-8, zone.zone().y());
    }

    @Test
    void carriedByAnEntityAsleep() {
        ArcadeZoneComponent zone = zone(0, 10);
        Entity guard = actor("guard", 0);
        zone.entity().attachTo(guard, 20, 0);
        world.setActiveArea(1000, 0, 10, 10);
        update();
        body(guard).setVelocity(600, 0);
        tick();
        tick();
        assertEquals(body(guard).x() + 20, zone.zone().x());
    }

    @Test
    void theBoxOfTheEntityWhenItChanges() {
        ArcadeZoneComponent zone = zone(0, 10);
        actor("a", 20);
        assertEquals(List.of(), tick());
        zone.entity().setSize(30, 10);
        tick();
        assertEquals(30, zone.zone().width());
        assertEquals(List.of("+a"), tick());
        zone.setBox(-50, 0, 10, 10);
        assertEquals(-50, zone.zone().x());
        assertEquals(List.of("-a"), tick());
    }

    @Test
    void asleepOutOfTheActiveAreaThenTheDifference() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity a = actor("a", 0);
        Entity b = actor("b", 20);
        Entity c = actor("c", 300);
        assertEquals(List.of("+a", "+b"), tick());

        world.setActiveArea(1000, 0, 10, 10);
        body(a).setPosition(200, 0);
        assertEquals(List.of(), tick());
        body(b).setPosition(200, 0);
        body(c).setPosition(0, 0);
        assertEquals(List.of(), tick());
        body(b).setPosition(20, 0);
        assertEquals(List.of(), tick());
        assertEquals(List.of(a, b), zone.entities());

        world.clearActiveArea();
        assertEquals(List.of("-a", "+c"), tick());
        assertEquals(List.of(b, c), zone.entities());
    }

    @Test
    void severalStepsInATick() {
        zone(20, 20);
        Entity a = actor("a", 0);
        body(a).setVelocity(60 * 50, 0);
        // In at the first step, out at the second one: not told
        body(a).setPosition(-20, 0);
        events.clear();
        physics.step(TICK);
        physics.step(TICK);
        world.update(TICK);
        assertEquals(List.of(), events);
        // In at the last one: told once
        body(a).setVelocity(0, 0).setPosition(20, 0);
        physics.step(TICK);
        physics.step(TICK);
        world.update(TICK);
        assertEquals(List.of("+a"), events);
    }

    @Test
    void disabledThenEnabled() {
        ArcadeZoneComponent zone = zone(0, 50);
        actor("a", 0);
        tick();
        zone.setEnabled(false);
        assertFalse(zone.isEnabled());
        // Told without waiting for a step
        assertEquals(List.of("-a"), update());
        assertEquals(List.of(), tick());
        zone.setEnabled(true);
        assertEquals(List.of(), update());
        assertEquals(List.of("+a"), tick());

        // Off and on before a step: nobody left
        zone.setEnabled(false).setEnabled(true);
        assertEquals(List.of(), update());
        assertEquals(List.of(), tick());
    }

    @Test
    void aCallbackChangesTheWorld() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity a = actor("a", 0);
        Entity b = actor("b", 10);
        Entity c = actor("c", 20);
        zone.setListener(new Recorder() {
            @Override
            public void onZoneEnter(Entity other) {
                super.onZoneEnter(other);
                if (other == a)
                    world.remove(b);
            }
        });
        // b removed before its entry: neither in nor out
        assertEquals(List.of("+a", "+c"), tick());

        // The entity of the zone removed at the first exit: the end
        zone.setListener(new Recorder() {
            @Override
            public void onZoneExit(Entity other) {
                super.onZoneExit(other);
                world.remove(zone.entity());
            }
        });
        body(a).setPosition(500, 0);
        body(c).setPosition(500, 0);
        assertEquals(List.of("-a"), tick());
        assertNull(zone.zone());
        assertTrue(zone.entities().isEmpty());
        assertTrue(physics.zones().isEmpty());
        assertEquals(List.of(), tick());
    }

    @Test
    void theComponentTakenOutByItsCallback() {
        ArcadeZoneComponent zone = zone(0, 50);
        actor("a", 0);
        actor("b", 10);
        zone.setListener(new Recorder() {
            @Override
            public void onZoneEnter(Entity other) {
                super.onZoneEnter(other);
                zone.entity().remove(zone);
            }
        });
        Entity owner = zone.entity();
        assertEquals(List.of("+a"), tick());
        assertTrue(owner.isInWorld());
        assertTrue(physics.zones().isEmpty());
        assertEquals(List.of(), tick());
    }

    @Test
    void anEntityThatComesBack() {
        ArcadeZoneComponent zone = zone(0, 50);
        Entity owner = zone.entity();
        actor("a", 0);
        tick();
        world.remove(owner);
        assertEquals(List.of(), tick());
        assertTrue(physics.zones().isEmpty());
        world.add(owner);
        assertEquals(1, physics.zones().size());
        assertEquals(List.of("+a"), tick());
        assertEquals(1, zone.entities().size());
    }

    @Test
    void refusals() {
        ArcadeZoneComponent zone = new ArcadeZoneComponent();
        assertThrows(IllegalArgumentException.class, () -> zone.setBox(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> zone.setBox(0, 0, 1, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> zone.setBox(Float.POSITIVE_INFINITY, 0, 1, 1));
        assertNull(zone.zone());
        assertNull(zone.listener());

        // Without physics: the entity does not stay
        EntityWorld without = new EntityWorld();
        Entity owner = entity("zone", 0, 0, 10, 10);
        owner.add(new ArcadeZoneComponent());
        without.add(owner);
        assertFalse(owner.isInWorld());
        without.update(TICK);
        assertEquals(0, without.size());
    }
}
