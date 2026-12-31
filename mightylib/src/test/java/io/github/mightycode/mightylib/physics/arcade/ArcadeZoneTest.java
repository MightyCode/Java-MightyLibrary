package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.ALL_BITS;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeZone: the bodies in it at the end of each step, and one exit for each entry
class ArcadeZoneTest {
    // 1 pixel per step at a speed of 60
    private static final float TICK = 1 / 60f;

    private final List<String> events = new ArrayList<>();
    private final IArcadeZoneListener recorder = new IArcadeZoneListener() {
        @Override
        public void onZoneEnter(ArcadeZone zone, ArcadeBody body) { events.add(zone.name() + "+" + body.name()); }

        @Override
        public void onZoneExit(ArcadeZone zone, ArcadeBody body) { events.add(zone.name() + "-" + body.name()); }
    };

    private final ArcadeWorld2D world = new ArcadeWorld2D();

    private ArcadeZone zone(String name, float x, float y, float width, float height) {
        return world.createZone(x, y, width, height).setName(name).setListener(recorder);
    }

    private ArcadeBody actor(String name, float x, float y) {
        return world.createActor(x, y, 8, 8).setName(name);
    }

    // The events of one step
    private List<String> step() {
        events.clear();
        world.step(TICK);
        return new ArrayList<>(events);
    }

    @Test
    void entersAndExitsAtTheStepOfTheFirstPixel() {
        ArcadeZone zone = zone("z", 10, 0, 10, 10);
        ArcadeBody body = actor("a", 0, 0).setVelocity(60, 0);

        // Right side at 9 then 10: only touches the zone
        assertEquals(List.of(), step());
        assertEquals(List.of(), step());
        assertTrue(zone.isEmpty());
        assertEquals(List.of("z+a"), step());
        assertTrue(zone.contains(body));
        assertEquals(List.of(body), zone.bodies());

        // Inside until its left side is at 20
        for (int x = 4; x < 20; ++x)
            assertEquals(List.of(), step(), "x " + x);
        assertEquals(List.of("z-a"), step());
        assertTrue(zone.isEmpty());
        assertFalse(zone.contains(body));
    }

    @Test
    void theZoneBlocksNothingAndNoSearchFindsIt() {
        zone("z", 10, 0, 10, 10).setMask(ALL_BITS);
        ArcadeBody body = actor("a", 0, 0).setVelocity(60, 0);
        for (int i = 0; i < 30; ++i)
            step();
        assertEquals(30, body.pixelX());
        assertEquals(1, world.bodies().size());
        assertEquals(0, world.bodiesIn(10, 0, 10, 10, ALL_BITS, null, new ArrayList<>()));
    }

    @Test
    void actorsByDefaultTheOthersByTheMask() {
        ArcadeZone zone = zone("z", 0, 0, 10, 10);
        assertEquals(ACTOR_BIT, zone.mask());
        actor("a", 0, 0);
        world.createKinematic(0, 0, 8, 8).setName("k");
        assertEquals(List.of("z+a"), step());

        zone.setMask(SOLID_BIT);
        assertEquals(List.of("z-a", "z+k"), step());
        zone.setMask(ACTOR_BIT | SOLID_BIT);
        assertEquals(List.of("z+a"), step());
        zone.setMask(0);
        assertEquals(List.of("z-k", "z-a"), step());
    }

    @Test
    void theExcludedBodyWithAllItsBoxes() {
        ArcadeZone zone = zone("z", 0, 0, 100, 100).setMask(ALL_BITS);
        ArcadeBody door = world.createKinematic(0, 0, 8, 8).setName("door");
        ArcadeBody part = world.createKinematic(20, 0, 8, 8).setName("part").attachTo(door);
        ArcadeBody rider = actor("rider", 40, 0).attachTo(door);

        // By the solid, by its part: the actor attached is not a part
        zone.setExcluded(door);
        assertEquals(List.of("z+rider"), step());
        zone.setExcluded(part);
        assertEquals(List.of(), step());
        assertEquals(List.of(rider), zone.bodies());
        zone.setExcluded(rider);
        assertEquals(List.of("z-rider", "z+door", "z+part"), step());
        zone.setExcluded(null);
        assertEquals(List.of("z+rider"), step());
        assertNull(zone.excluded());
    }

    @Test
    void aBodyTakenOutLeavesAtOnceAndIsToldAtTheNextStep() {
        ArcadeZone zone = zone("z", 0, 0, 50, 50);
        ArcadeBody a = actor("a", 0, 0);
        ArcadeBody b = actor("b", 20, 0);
        assertEquals(List.of("z+a", "z+b"), step());

        world.remove(a);
        assertEquals(List.of(b), zone.bodies());
        assertEquals(List.of("z-a"), step());

        // Out and back between two steps: nothing changed for the listener
        world.remove(b);
        world.add(b);
        assertTrue(zone.isEmpty());
        assertEquals(List.of(), step());
        assertEquals(List.of(b), zone.bodies());
    }

    @Test
    void aZoneTakenOutSaysNothingThenTheDifference() {
        ArcadeZone zone = zone("z", 0, 0, 50, 50);
        ArcadeBody a = actor("a", 0, 0);
        actor("b", 20, 0);
        step();

        assertTrue(world.remove(zone));
        assertFalse(world.remove(zone));
        assertFalse(zone.isInWorld());
        assertTrue(zone.isEmpty());
        assertTrue(world.zones().isEmpty());
        a.setPosition(200, 0);
        actor("c", 30, 0);
        assertEquals(List.of(), step());

        world.add(zone);
        assertEquals(List.of(zone), world.zones());
        assertEquals(List.of("z-a", "z+c"), step());
        assertThrows(IllegalStateException.class, () -> world.add(zone));
    }

    @Test
    void aZoneEmptiedThenBackDuringTheStepSaysNothing() {
        ArcadeZone zone = zone("z", 0, 0, 50, 50);
        ArcadeZone other = zone("other", 0, 0, 50, 50);
        ArcadeBody a = actor("a", 0, 0);
        step();

        // By the listener of the bodies, once the zones are read: they are empty until the next step
        world.createKinematic(0, 8, 50, 8);
        world.setGravity(0, 60);
        world.setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                zone.setEnabled(false).setEnabled(true);
                world.remove(other);
                world.add(other);
                events.add("land");
            }
        });
        assertEquals(List.of("land"), step());
        assertTrue(zone.isEmpty());
        assertEquals(List.of(), step());
        assertTrue(zone.contains(a));
        assertTrue(other.contains(a));
    }

    @Test
    void disabledItIsEmptyAndItsExitsAreTold() {
        ArcadeZone zone = zone("z", 0, 0, 50, 50);
        ArcadeBody a = actor("a", 0, 0);
        step();

        zone.setEnabled(false);
        assertFalse(zone.isEnabled());
        assertTrue(zone.isEmpty());
        assertEquals(List.of("z-a"), step());
        assertEquals(List.of(), step());
        zone.setEnabled(true);
        assertTrue(zone.isEmpty());
        assertEquals(List.of("z+a"), step());

        // Off and on between two steps: nothing changed for the listener
        zone.setEnabled(false).setEnabled(true);
        assertEquals(List.of(), step());
        assertTrue(zone.contains(a));
    }

    @Test
    void attachedItIsReadWhereTheBodyEndsTheStep() {
        ArcadeBody guard = actor("guard", 0, 0).setVelocity(600, 0);
        ArcadeZone sight = zone("z", 0, 0, 10, 8).attachTo(guard, 8, 0).setExcluded(guard);
        assertSame(guard, sight.attachedTo());
        // Seen when the sight reaches 21: the guard at 10 after one step, its sight from 18 to 28
        actor("a", 20, 0);
        assertEquals(List.of("z+a"), step());
        assertEquals(18, sight.x());

        // Placed: where the guard is now
        guard.setVelocity(0, 0).setPosition(100, 40);
        assertEquals(108, sight.x());
        assertEquals(40, sight.y());
        assertEquals(List.of("z-a"), step());

        // Detached: it stays there
        sight.detach();
        guard.setPosition(0, 0);
        assertNull(sight.attachedTo());
        assertEquals(108, sight.x());

        // Placed by the game: no longer attached
        sight.attachTo(guard, 8, 0).setPosition(12, 0);
        assertNull(sight.attachedTo());
        assertEquals(12, sight.x());
        assertEquals(List.of("z+a"), step());
    }

    @Test
    void placeAndSizeCountFromTheNextStep() {
        ArcadeZone zone = zone("z", 0, 0, 10, 10);
        ArcadeBody a = actor("a", 20, 0);
        step();
        zone.setSize(21, 10);
        assertTrue(zone.isEmpty());
        assertEquals(List.of("z+a"), step());
        zone.setPosition(28, 0);
        assertTrue(zone.contains(a));
        assertEquals(List.of("z-a"), step());
    }

    @Test
    void theExitsOfEveryZoneBeforeTheEntriesInTheOrderOfTheWorld() {
        // The body goes from the second zone into the first
        zone("first", 0, 0, 20, 20);
        zone("second", 100, 0, 20, 20);
        ArcadeBody b = actor("b", 100, 0);
        ArcadeBody a = actor("a", 105, 0);
        assertEquals(List.of("second+b", "second+a"), step());
        a.setPosition(0, 0);
        b.setPosition(5, 0);
        assertEquals(List.of("second-b", "second-a", "first+b", "first+a"), step());
    }

    @Test
    void theZonesAreReadBeforeAnyListenerAndToldAfterTheBodies() {
        ArcadeZone zone = zone("z", 0, 0, 20, 20);
        ArcadeBody a = actor("a", 0, 0).setVelocity(0, 60);
        world.createKinematic(0, 9, 20, 5);
        world.setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                assertTrue(zone.contains(a));
                events.add("land");
            }
        });
        assertEquals(List.of("land", "z+a"), step());
    }

    @Test
    void theListenerChangesTheWorld() {
        ArcadeZone zone = zone("z", 0, 0, 100, 100);
        ArcadeBody a = actor("a", 0, 0);
        ArcadeBody b = actor("b", 20, 0);
        ArcadeBody c = actor("c", 40, 0);
        zone.setListener(new IArcadeZoneListener() {
            @Override
            public void onZoneEnter(ArcadeZone entered, ArcadeBody body) {
                recorder.onZoneEnter(entered, body);
                if (body == a)
                    world.remove(b);
            }
        });
        // b is taken out before its entry: neither told in nor out
        assertEquals(List.of("z+a", "z+c"), step());
        zone.setListener(recorder);
        assertEquals(List.of(), step());

        // Disabled at the first exit: the other one is still told
        world.add(b);
        assertEquals(List.of("z+b"), step());
        a.setPosition(500, 0);
        c.setPosition(500, 0);
        zone.setListener(new IArcadeZoneListener() {
            @Override
            public void onZoneExit(ArcadeZone left, ArcadeBody body) {
                recorder.onZoneExit(left, body);
                left.setEnabled(false);
            }
        });
        assertEquals(List.of("z-a", "z-c"), step());
        assertEquals(List.of("z-b"), step());

        // Taken out at an entry: the others are told once it is back
        zone.setEnabled(true).setListener(new IArcadeZoneListener() {
            @Override
            public void onZoneEnter(ArcadeZone entered, ArcadeBody body) {
                recorder.onZoneEnter(entered, body);
                world.remove(entered);
            }
        });
        a.setPosition(0, 0);
        c.setPosition(40, 0);
        assertEquals(List.of("z+a"), step());
        zone.setListener(recorder);
        world.add(zone);
        assertEquals(List.of("z+c", "z+b"), step());
    }

    @Test
    void aListenerThatThrowsLosesNoEvent() {
        ArcadeZone zone = zone("z", 0, 0, 100, 100);
        ArcadeBody a = actor("a", 0, 0);
        ArcadeBody b = actor("b", 20, 0);
        IArcadeZoneListener failing = new IArcadeZoneListener() {
            @Override
            public void onZoneEnter(ArcadeZone entered, ArcadeBody body) { throw new IllegalStateException("enter"); }

            @Override
            public void onZoneExit(ArcadeZone left, ArcadeBody body) { throw new IllegalStateException("exit"); }
        };
        zone.setListener(failing);
        assertThrows(IllegalStateException.class, () -> world.step(TICK));
        zone.setListener(recorder);
        assertEquals(List.of("z+b"), step());

        a.setPosition(500, 0);
        b.setPosition(500, 0);
        zone.setListener(failing);
        assertThrows(IllegalStateException.class, () -> world.step(TICK));
        zone.setListener(recorder);
        assertEquals(List.of("z-b"), step());
    }

    @Test
    void aFirstListenerIsToldThoseAlreadyThere() {
        ArcadeZone zone = zone("z", 0, 0, 100, 100).setListener(null);
        actor("a", 0, 0);
        assertEquals(List.of(), step());
        assertFalse(zone.isEmpty());
        zone.setListener(recorder);
        assertSame(recorder, zone.listener());
        assertEquals(List.of("z+a"), step());
        assertEquals(List.of(), step());
    }

    @Test
    void unitsAndRefusals() {
        ArcadeWorld2D units = new ArcadeWorld2D().setPixelsPerUnit(16);
        ArcadeZone zone = units.createZone(1.5f, -1, 2, 0.5f);
        assertEquals(1.5f, zone.x());
        assertEquals(-1, zone.y());
        assertEquals(2, zone.width());
        assertEquals(0.5f, zone.height());
        // Rounded to the pixel, as a box of bodiesIn
        zone.setPosition(1 / 40f, 0);
        assertEquals(0, zone.x());
        assertEquals("zone (0, 0, 32 x 8 px)", zone.toString());
        assertEquals(7, zone.setUserData(7).userData());

        assertThrows(IllegalStateException.class, () -> units.setPixelsPerUnit(8));
        assertThrows(IllegalStateException.class, () -> units.setCollisionCategories(units.collisionCategories()));
        assertThrows(IllegalArgumentException.class, () -> units.createZone(0, 0, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> units.createZone(Float.NaN, 0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> zone.setSize(1, 0.01f));
        assertThrows(IllegalArgumentException.class, () -> zone.setPosition(1e30f, 0));
        ArcadeBody other = world.createActor(0, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> zone.attachTo(other, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> zone.setExcluded(other));
        assertThrows(IllegalArgumentException.class, () -> world.add(zone));
        assertFalse(world.remove(zone));
        assertThrows(UnsupportedOperationException.class, () -> zone.bodies().clear());
        // A refused change left the zone as it was
        assertEquals("zone (0, 0, 32 x 8 px)", zone.toString());
    }

    @Test
    void anAttachedZoneAtTheEndOfThePixels() {
        ArcadeBody far = world.createActor(Integer.MAX_VALUE - 128, 0, 8, 8);
        ArcadeZone zone = world.createZone(0, 0, 100, 100).attachTo(far, 1000, 0);
        assertDoesNotThrow(() -> world.step(TICK));
        assertTrue(zone.isEmpty());
    }

    // Worlds at random: the content is the one of bodiesIn, the entries less the exits too
    @Test
    void sameAsBodiesInWhateverHappens() {
        for (int seed = 0; seed < 40; ++seed) {
            Random random = new Random(seed);
            ArcadeWorld2D any = new ArcadeWorld2D();
            List<ArcadeBody> bodies = new ArrayList<>();
            for (int i = 0; i < 30; ++i) {
                float x = random.nextInt(300);
                float y = random.nextInt(300);
                bodies.add((random.nextInt(4) == 0 ? any.createKinematic(x, y, 12, 12) : any.createActor(x, y, 9, 9))
                        .setVelocity(random.nextInt(600) - 300, random.nextInt(600) - 300));
            }
            List<ArcadeZone> zones = new ArrayList<>();
            List<Set<ArcadeBody>> told = new ArrayList<>();
            for (int i = 0; i < 6; ++i) {
                Set<ArcadeBody> known = new HashSet<>();
                told.add(known);
                zones.add(any.createZone(random.nextInt(250), random.nextInt(250), 20 + random.nextInt(150),
                                20 + random.nextInt(150)).setMask(i % 2 == 0 ? ACTOR_BIT : ALL_BITS)
                        .setListener(new IArcadeZoneListener() {
                            @Override
                            public void onZoneEnter(ArcadeZone zone, ArcadeBody body) { assertTrue(known.add(body)); }

                            @Override
                            public void onZoneExit(ArcadeZone zone, ArcadeBody body) { assertTrue(known.remove(body)); }
                        }));
            }
            zones.get(0).attachTo(bodies.get(0), -30, -30);

            List<ArcadeBody> found = new ArrayList<>();
            for (int tick = 0; tick < 60; ++tick) {
                ArcadeBody body = bodies.get(random.nextInt(bodies.size()));
                if (random.nextInt(5) == 0) {
                    if (!any.remove(body))
                        any.add(body);
                }
                ArcadeZone changed = zones.get(1 + random.nextInt(5));
                if (random.nextInt(4) == 0)
                    changed.setPosition(random.nextInt(250), random.nextInt(250));
                if (random.nextInt(8) == 0)
                    changed.setEnabled(!changed.isEnabled());
                any.step(TICK);

                for (int i = 0; i < zones.size(); ++i) {
                    ArcadeZone zone = zones.get(i);
                    found.clear();
                    if (zone.isEnabled())
                        any.bodiesIn(zone.x(), zone.y(), zone.width(), zone.height(), zone.mask(), null, found);
                    assertEquals(found, zone.bodies(), "seed " + seed + ", tick " + tick);
                    assertEquals(new HashSet<>(found), told.get(i), "seed " + seed + ", tick " + tick);
                }
            }
        }
    }

    @Test
    void noAllocationOnceTheListsGrew() {
        int[] count = new int[1];
        IArcadeZoneListener counter = new IArcadeZoneListener() {
            @Override
            public void onZoneEnter(ArcadeZone zone, ArcadeBody body) { ++count[0]; }

            @Override
            public void onZoneExit(ArcadeZone zone, ArcadeBody body) { ++count[0]; }
        };
        ArcadeBody guard = world.createActor(0, 0, 8, 8);
        world.createZone(0, 0, 40, 40).attachTo(guard, 0, 0).setExcluded(guard).setListener(counter);
        ArcadeZone still = world.createZone(0, 0, 40, 40).setListener(counter);
        for (int i = 0; i < 20; ++i)
            world.createActor(i * 3, 0, 8, 8);
        Allocations.assertNoAllocationPerOperation(steps -> {
            for (int i = 0; i < steps; ++i) {
                guard.setPosition(i % 2 == 0 ? 0 : 500, 0);
                still.setEnabled(i % 4 < 2);
                world.step(TICK);
            }
        }, 200);
        assertTrue(count[0] > 0);
    }
}
