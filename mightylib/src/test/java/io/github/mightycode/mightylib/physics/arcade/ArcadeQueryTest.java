package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.ALL_BITS;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static org.junit.jupiter.api.Assertions.*;

// ArcadeWorld2D.bodiesIn and bodiesOverlapping: the bodies of a box, filtered by categories, one excluded
class ArcadeQueryTest {
    private static final float TICK = 1 / 60f;
    private static final int BIT_3 = 1 << 2;

    private final List<ArcadeBody> out = new ArrayList<>();

    @Test
    void edgesExcluded() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody body = world.createActor(10, 10, 10, 10);
        // Touching each side: not found
        assertEquals(0, world.bodiesIn(0, 10, 10, 10, ALL_BITS, null, out));
        assertEquals(0, world.bodiesIn(20, 10, 10, 10, ALL_BITS, null, out));
        assertEquals(0, world.bodiesIn(10, 0, 10, 10, ALL_BITS, null, out));
        assertEquals(0, world.bodiesIn(10, 20, 10, 10, ALL_BITS, null, out));
        // One pixel in, around it and inside it
        assertEquals(1, world.bodiesIn(1, 10, 10, 10, ALL_BITS, null, out));
        assertEquals(1, world.bodiesIn(19, 19, 10, 10, ALL_BITS, null, out));
        assertEquals(1, world.bodiesIn(0, 0, 100, 100, ALL_BITS, null, out));
        assertEquals(1, world.bodiesIn(14, 14, 1, 1, ALL_BITS, null, out));
        assertSame(body, out.get(0));
    }

    @Test
    void maskOfTheCategories() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody actor = world.createActor(0, 0, 8, 8);
        ArcadeBody solid = world.createKinematic(0, 0, 8, 8);
        ArcadeBody both = world.createActor(0, 0, 8, 8).setCategories(ACTOR_BIT | BIT_3);
        ArcadeBody none = world.createKinematic(0, 0, 8, 8).setCategories(0);

        assertEquals(List.of(actor, both), query(world, ACTOR_BIT));
        assertEquals(List.of(solid), query(world, SOLID_BIT));
        assertEquals(List.of(both), query(world, BIT_3));
        assertEquals(List.of(actor, solid, both), query(world, ACTOR_BIT | SOLID_BIT));
        assertEquals(List.of(), query(world, 0));
        // All the categories: still not a body without category
        assertEquals(List.of(actor, solid, both), query(world, ALL_BITS));
        assertFalse(out.contains(none));
    }

    @Test
    void excludedBody() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody a = world.createActor(0, 0, 8, 8);
        ArcadeBody b = world.createActor(4, 4, 8, 8);
        assertEquals(1, world.bodiesIn(0, 0, 16, 16, ALL_BITS, a, out));
        assertSame(b, out.get(0));

        // bodiesOverlapping: the body itself never
        assertEquals(1, world.bodiesOverlapping(a, ALL_BITS, out));
        assertSame(b, out.get(0));
        assertEquals(1, world.bodiesOverlapping(b, ALL_BITS, out));
        assertSame(a, out.get(0));
        b.setPosition(8, 0);
        assertEquals(0, world.bodiesOverlapping(a, ALL_BITS, out));
    }

    @Test
    void removedBodyAbsentAndBodyOutOfTheWorldAsksToo() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody carried = world.createActor(0, 0, 8, 8);
        ArcadeBody crate = world.createActor(4, 0, 8, 8);
        world.remove(carried);
        assertEquals(List.of(crate), query(world, ALL_BITS));
        // The carried body, out of the world, sees where it would be put down
        assertEquals(1, world.bodiesOverlapping(carried, ALL_BITS, out));
        assertSame(crate, out.get(0));
        // Put back: found again, after the others (order of the world)
        world.add(carried);
        assertEquals(List.of(crate, carried), query(world, ALL_BITS));
    }

    @Test
    void bodyMovedBetweenTwoStepsFoundWhereItIs() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody body = world.createActor(0, 0, 8, 8);
        world.step(TICK);
        // Far, in other cells of the hash, without a step
        body.setPosition(1000, -500);
        assertEquals(0, world.bodiesIn(0, 0, 8, 8, ALL_BITS, null, out));
        assertEquals(1, world.bodiesIn(1000, -500, 8, 8, ALL_BITS, null, out));
        // Grown by setSize
        body.setSize(200, 8);
        assertEquals(1, world.bodiesIn(1190, -500, 8, 8, ALL_BITS, null, out));
        // Moved by the steps
        body.setVelocity(6000, 0);
        world.step(TICK);
        assertEquals(1100, body.pixelX());
        assertEquals(1, world.bodiesIn(1290, -500, 8, 8, ALL_BITS, null, out));
        assertEquals(0, world.bodiesIn(1000, -500, 8, 8, ALL_BITS, null, out));
    }

    @Test
    void orderOfTheWorldAndOutCleared() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        List<ArcadeBody> bodies = new ArrayList<>();
        // Spread over several cells of the hash, created right to left
        for (int i = 9; i >= 0; --i)
            bodies.add(world.createActor(i * ArcadeSpatialHash.DEFAULT_CELL_SIZE, 0, 8, 8));
        out.add(world.createActor(0, 1000, 8, 8));
        assertEquals(10, world.bodiesIn(0, 0, 10 * ArcadeSpatialHash.DEFAULT_CELL_SIZE, 8, ALL_BITS, null, out));
        assertEquals(bodies, out);
    }

    @Test
    void embeddedBodiesSeenAtOnce() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 12, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody first = world.createActor(36, 36, 8, 8);
        ArcadeBody free = world.createActor(100, 36, 8, 8);
        ArcadeBody tagged = world.createActor(40, 40, 4, 4).setCategories(BIT_3);
        world.createKinematic(34, 34, 8, 8);
        world.step(TICK);
        out.add(free);
        assertEquals(0, world.embeddedBodies(ALL_BITS, out));
        assertTrue(out.isEmpty(), "out cleared");

        grid.set(2, 2, EArcadeCell.SOLID);
        assertEquals(2, world.embeddedBodies(ALL_BITS, out), "seen without a step, never the kinematic solid");
        assertEquals(List.of(first, tagged), out, "in the order of the world");
        assertFalse(first.isEmbedded(), "the state waits for the step");
        assertEquals(List.of(first), embedded(world, ACTOR_BIT));
        assertEquals(List.of(tagged), embedded(world, BIT_3));
        assertEquals(List.of(), embedded(world, 0));
    }

    private List<ArcadeBody> embedded(ArcadeWorld2D world, int mask) {
        world.embeddedBodies(mask, out);
        return new ArrayList<>(out);
    }

    @Test
    void hashGivesTheResultsOfTheExhaustiveSearch() {
        for (long seed = 1; seed <= 4; ++seed) {
            ArcadeWorld2D hashed = randomWorld(seed, false);
            ArcadeWorld2D exhaustive = randomWorld(seed, true);
            Random random = new Random(seed * 31);
            List<ArcadeBody> other = new ArrayList<>();
            for (int step = 0; step < 120; ++step) {
                // The same moves of the game in both worlds, then the same queries
                if (step % 10 == 0) {
                    int index = random.nextInt(hashed.bodies().size());
                    float x = random.nextInt(800);
                    float y = random.nextInt(400);
                    hashed.bodies().get(index).setPosition(x, y);
                    exhaustive.bodies().get(index).setPosition(x, y);
                }
                hashed.step(TICK);
                exhaustive.step(TICK);
                for (int q = 0; q < 20; ++q) {
                    float x = random.nextInt(900) - 50;
                    float y = random.nextInt(500) - 50;
                    float width = 1 + random.nextInt(q < 15 ? 80 : 900);
                    float height = 1 + random.nextInt(q < 15 ? 80 : 500);
                    int mask = random.nextInt(4) == 0 ? ALL_BITS : random.nextInt(8);
                    int excluded = random.nextInt(hashed.bodies().size());
                    hashed.bodiesIn(x, y, width, height, mask, hashed.bodies().get(excluded), out);
                    exhaustive.bodiesIn(x, y, width, height, mask, exhaustive.bodies().get(excluded), other);
                    assertEquals(indices(other), indices(out), "seed " + seed + ", step " + step);

                    ArcadeBody body = hashed.bodies().get(excluded);
                    hashed.bodiesOverlapping(body, mask, out);
                    exhaustive.bodiesOverlapping(exhaustive.bodies().get(excluded), mask, other);
                    assertEquals(indices(other), indices(out), "seed " + seed + ", step " + step);
                }
            }
        }
    }

    @Test
    void sideOfTheCellsChangesTheCostNotTheResults() {
        ArcadeWorld2D world = randomWorld(5, false);
        ArcadeWorld2D exhaustive = randomWorld(5, true);
        assertEquals(64, world.cellPixels());
        List<ArcadeBody> other = new ArrayList<>();
        int[] sides = {ArcadeWorld2D.MIN_CELL_PIXELS, 256, 32, ArcadeWorld2D.MAX_CELL_PIXELS, 64};
        for (int side : sides) {
            // Out of the world: not listed again
            ArcadeBody away = world.createActor(0, 0, 8, 8);
            world.remove(away);
            assertSame(world, world.setCellPixels(side));
            assertEquals(side, world.cellPixels());
            for (int step = 0; step < 20; ++step) {
                for (int x = -40; x < 840; x += 110) {
                    world.bodiesIn(x, 100, 60, 250, ALL_BITS, null, out);
                    exhaustive.bodiesIn(x, 100, 60, 250, ALL_BITS, null, other);
                    assertEquals(indices(other), indices(out), "cells of " + side + ", step " + step);
                }
                world.step(TICK);
                exhaustive.step(TICK);
            }
        }
    }

    @Test
    void largerCellsListALargeBodyLess() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.createKinematic(0, 0, 1024, 1024);
        assertEquals(256, world.solver().hash().cells());
        ArcadeWorld2D large = new ArcadeWorld2D().setCellPixels(512);
        large.createKinematic(0, 0, 1024, 1024);
        assertEquals(4, large.solver().hash().cells());
    }

    @Test
    void sideOfTheCellsRefused() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        for (int side : new int[]{0, -64, Integer.MIN_VALUE, 48, ArcadeWorld2D.MIN_CELL_PIXELS / 2,
                ArcadeWorld2D.MAX_CELL_PIXELS * 2})
            assertThrows(IllegalArgumentException.class, () -> world.setCellPixels(side), "side " + side);
        assertEquals(64, world.cellPixels());
    }

    // Bodies of every kind and category, moving, in a room of 800 x 400 pixels
    private static ArcadeWorld2D randomWorld(long seed, boolean exhaustive) {
        Random random = new Random(seed);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 900)
                .setGrid(new ArrayArcadeGrid(50, 25, 16).setOutside(EArcadeCell.SOLID).fill(0, 24, 50, 1,
                        EArcadeCell.SOLID));
        world.solver().setExhaustive(exhaustive);
        for (int i = 0; i < 150; ++i) {
            float x = 16 + random.nextInt(740);
            float y = 16 + random.nextInt(340);
            ArcadeBody body = random.nextInt(5) == 0
                    ? world.createKinematic(x, y, 8 + random.nextInt(40), 4 + random.nextInt(12))
                    .setVelocity(random.nextInt(121) - 60, random.nextInt(61) - 30)
                    : world.createActor(x, y, 4 + random.nextInt(12), 4 + random.nextInt(16))
                    .setVelocity(random.nextInt(241) - 120, 0);
            body.setCategories(random.nextInt(8));
        }
        return world;
    }

    private static List<Integer> indices(List<ArcadeBody> bodies) {
        List<Integer> indices = new ArrayList<>();
        for (ArcadeBody body : bodies)
            indices.add(body.index);
        return indices;
    }

    @Test
    void calledFromTheListener() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 600)
                .setGrid(new ArrayArcadeGrid(10, 10, 16).fill(0, 5, 10, 1, EArcadeCell.SOLID));
        ArcadeBody falling = world.createActor(20, 60, 8, 8);
        ArcadeBody crate = world.createKinematic(24, 72, 16, 8).setCategories(BIT_3);
        List<ArcadeBody> found = new ArrayList<>();
        int[] landed = new int[1];
        world.setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                ++landed[0];
                world.bodiesIn(body.pixelX(), body.pixelY(), 16, 16, BIT_3, body, found);
            }
        });
        falling.setCategories(ACTOR_BIT);
        for (int i = 0; i < 60 && landed[0] == 0; ++i)
            world.step(TICK);
        assertEquals(1, landed[0]);
        assertEquals(List.of(crate), found);
        // The steps go on after it
        world.step(TICK);
        assertTrue(world.fits(falling));
    }

    @Test
    void queriesAllocateNothing() {
        ArcadeWorld2D world = randomWorld(3, false);
        ArcadeWorld2D exhaustive = randomWorld(3, true);
        List<ArcadeBody> large = new ArrayList<>(200);
        for (ArcadeWorld2D queried : new ArcadeWorld2D[]{world, exhaustive}) {
            Allocations.assertNoAllocationPerOperation(count -> {
                for (int i = 0; i < count; ++i) {
                    queried.bodiesIn(i % 700, 100, 64, 64, ALL_BITS, null, large);
                    queried.bodiesIn(0, 0, 800, 400, ALL_BITS, null, large);
                    queried.bodiesOverlapping(queried.bodies().get(i % 100), SOLID_BIT, large);
                }
            }, 200);
        }
    }

    @Test
    void boxRefusedLikeFits() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        assertThrows(IllegalArgumentException.class, () -> world.bodiesIn(Float.NaN, 0, 8, 8, ALL_BITS, null, out));
        assertThrows(IllegalArgumentException.class, () -> world.bodiesIn(0, 0, 0.4f, 8, ALL_BITS, null, out));
        assertThrows(IllegalArgumentException.class, () -> world.bodiesIn(1e10f, 0, 8, 8, ALL_BITS, null, out));
        assertThrows(IllegalArgumentException.class, () -> world.bodiesIn(0, 0, 1e30f, 8, ALL_BITS, null, out));
        assertThrows(NullPointerException.class, () -> world.bodiesIn(0, 0, 8, 8, ALL_BITS, null, null));
        ArcadeBody other = new ArcadeWorld2D().createActor(0, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> world.bodiesOverlapping(other, ALL_BITS, out));
        // The largest box of a body: every body, through all of them
        world.createActor(-1000, 2000, 8, 8);
        assertEquals(1, world.bodiesIn(-2147483648f, -2147483648f, 4294967040f, 4294967040f, ALL_BITS, null,
                out));
    }

    @Test
    void unitsRoundedLikeABody() {
        // 16 pixels per unit: a body at 2 units across
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        world.createActor(2, 0, 1, 1);
        // 1.47 units: 23.52 pixels, rounded to 24: right side at 32 pixels, touching only
        assertEquals(0, world.bodiesIn(1.47f, 0, 0.5f, 1, ALL_BITS, null, out));
        // 1.53 units: 24.48 pixels, rounded to 24... with a width of 0.53 (8.48 pixels, 8): still touching
        assertEquals(0, world.bodiesIn(1.53f, 0, 0.53f, 1, ALL_BITS, null, out));
        assertEquals(1, world.bodiesIn(1.53f, 0, 0.6f, 1, ALL_BITS, null, out));
        assertEquals(CollisionCategories.ACTOR_BIT, out.get(0).categories());
    }

    private List<ArcadeBody> query(ArcadeWorld2D world, int mask) {
        world.bodiesIn(-100, -100, 200, 200, mask, null, out);
        return new ArrayList<>(out);
    }
}
