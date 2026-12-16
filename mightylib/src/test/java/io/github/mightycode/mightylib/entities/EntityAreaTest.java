package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// The query by area: the spatial index gives what an exhaustive search gives, in the order of addition
class EntityAreaTest {
    static final class Coin extends Entity {}

    // Every entity of the world that overlaps the area, in its order
    private static List<Entity> exhaustive(EntityWorld world, Class<?> type, float x, float y, float w, float h) {
        List<Entity> found = new ArrayList<>();
        for (Entity entity : world.entities()) {
            if (type.isInstance(entity) && entity.overlaps(x, y, w, h))
                found.add(entity);
        }
        return found;
    }

    private static float size(Random random) {
        // Points, small and large boxes
        switch (random.nextInt(4)) {
            case 0: return 0;
            case 1: return random.nextFloat() * 2;
            case 2: return random.nextFloat() * 20;
            default: return random.nextFloat() * 200;
        }
    }

    @Test
    void theIndexGivesWhatAnExhaustiveSearchGives() {
        for (long seed = 1; seed <= 20; ++seed) {
            Random random = new Random(seed);
            EntityWorld world = new EntityWorld();
            world.setCellSize(4 + random.nextInt(60));
            List<Entity> all = new ArrayList<>();
            for (int i = 0; i < 300; ++i) {
                Entity entity = random.nextBoolean() ? new Coin() : new Entity();
                entity.setBox(random.nextFloat() * 1000 - 500, random.nextFloat() * 1000 - 500, size(random),
                        size(random));
                world.add(entity);
                all.add(entity);
            }

            List<Entity> found = new ArrayList<>();
            List<Coin> coins = new ArrayList<>();
            for (int round = 0; round < 60; ++round) {
                // Moves, removals and additions between the queries
                for (int i = 0; i < 20; ++i) {
                    Entity entity = all.get(random.nextInt(all.size()));
                    if (random.nextInt(10) == 0) {
                        if (entity.isInWorld())
                            world.remove(entity);
                        else
                            world.add(entity);
                    } else {
                        entity.moveBy(random.nextFloat() * 60 - 30, random.nextFloat() * 60 - 30);
                        if (random.nextInt(5) == 0)
                            entity.setSize(size(random), size(random));
                    }
                }
                float x = random.nextFloat() * 1200 - 600;
                float y = random.nextFloat() * 1200 - 600;
                float w = random.nextInt(8) == 0 ? 0 : random.nextFloat() * 400;
                float h = random.nextInt(8) == 0 ? 0 : random.nextFloat() * 400;
                assertEquals(exhaustive(world, Entity.class, x, y, w, h), world.findIn(x, y, w, h, found),
                        "seed " + seed + " round " + round);
                assertEquals(exhaustive(world, Coin.class, x, y, w, h), world.findIn(Coin.class, x, y, w, h, coins),
                        "seed " + seed + " round " + round);
            }
            // The whole world at once
            assertEquals(world.entities(), world.findIn(-1e6f, -1e6f, 2e6f, 2e6f, found));
        }
    }

    @Test
    void sidesAndPoints() {
        EntityWorld world = new EntityWorld();
        Entity box = new Entity().setBox(0, 0, 10, 10);
        Entity point = new Entity().setBox(20, 20, 0, 0);
        world.add(box);
        world.add(point);
        List<Entity> found = new ArrayList<>();
        // Touching sides share no more than a line
        assertTrue(world.findIn(10, 0, 5, 5, found).isEmpty());
        assertEquals(List.of(box), world.findIn(9.5f, 0, 5, 5, found));
        // A point is in an area that includes its left and top sides
        assertEquals(List.of(point), world.findIn(20, 20, 1, 1, found));
        assertTrue(world.findIn(19, 19, 1, 1, found).isEmpty());
        // A point query
        assertEquals(List.of(box), world.findIn(5, 5, 0, 0, found));
    }

    @Test
    void anEntityWhoseRemovalIsAskedIsNotFound() {
        EntityWorld world = new EntityWorld();
        Entity a = new Entity().setBox(0, 0, 1, 1);
        List<List<Entity>> seen = new ArrayList<>();
        Entity b = new Entity() {
            @Override
            protected void update(float seconds) {
                world.remove(a);
                seen.add(world.findIn(0, 0, 2, 2, new ArrayList<>()));
            }
        }.setBox(0, 0, 1, 1);
        world.add(a);
        world.add(b);
        world.update(EntityWorldTest.TICK);
        assertEquals(List.of(List.of(b)), seen);
    }

    @Test
    void movesAndQueriesAllocateNothing() {
        EntityWorld world = new EntityWorld();
        world.setCellSize(16);
        Random random = new Random(7);
        List<Entity> all = new ArrayList<>();
        for (int i = 0; i < 400; ++i) {
            Entity entity = new Entity().setBox(random.nextFloat() * 2000, random.nextFloat() * 2000, 8, 8);
            world.add(entity);
            all.add(entity);
        }
        List<Entity> found = new ArrayList<>(400);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                // Keeps entering new cells, far from the start
                Entity entity = all.get(i % all.size());
                entity.moveBy(17, 13);
                world.findIn(entity.x() - 50, entity.y() - 50, 100, 100, found);
            }
        }, 4000);
    }
}
