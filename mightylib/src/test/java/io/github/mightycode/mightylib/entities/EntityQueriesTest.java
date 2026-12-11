package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The queries of a world by name and by type, in the order of addition, kept up to date
class EntityQueriesTest {
    interface IHurtable {}

    static class Enemy extends Entity implements IHurtable {
        Enemy(String name) { super(name); }
    }

    static final class Bat extends Enemy {
        Bat(String name) { super(name); }
    }

    static final class Lever extends Entity {
        Lever(String name) { super(name); }
    }

    @Test
    void byName() {
        EntityWorld world = new EntityWorld();
        Entity first = new Entity("door");
        Entity second = new Entity("door");
        Entity other = new Entity("lever");
        Entity unnamed = new Entity();
        world.add(first);
        world.add(other);
        world.add(second);
        world.add(unnamed);

        assertSame(first, world.find("door"));
        assertSame(other, world.find("lever"));
        assertNull(world.find("absent"));
        assertNull(world.find(""));
        assertEquals(List.of(first, second), world.findAll("door", new ArrayList<>()));

        world.remove(first);
        assertSame(second, world.find("door"));
        world.remove(second);
        assertNull(world.find("door"));
        assertTrue(world.findAll("door", new ArrayList<>(List.of(other))).isEmpty());
    }

    @Test
    void aRenamedEntityIsFoundByItsNewNameInItsOrder() {
        EntityWorld world = new EntityWorld();
        Entity first = new Entity("a");
        Entity second = new Entity("b");
        world.add(first);
        world.add(second);

        second.setName("a");
        first.setName("c");
        first.setName("a");
        assertEquals(List.of(first, second), world.findAll("a", new ArrayList<>()));
        assertNull(world.find("b"));
        assertNull(world.find("c"));
    }

    @Test
    void byTypeWithSubtypesAndInterfaces() {
        EntityWorld world = new EntityWorld();
        Lever lever = new Lever("lever");
        Enemy enemy = new Enemy("enemy");
        Bat bat = new Bat("bat");
        world.add(enemy);
        world.add(lever);
        world.add(bat);

        assertEquals(List.of(enemy, bat), world.all(Enemy.class, new ArrayList<>()));
        assertEquals(List.of(bat), world.all(Bat.class, new ArrayList<>()));
        assertEquals(List.of(enemy, bat), world.all(IHurtable.class, new ArrayList<>()));
        assertEquals(3, world.count(Entity.class));
        assertSame(lever, world.first(Lever.class));
        assertNull(world.first(String.class));
    }

    @Test
    void theTypeIndexFollowsAdditionsAndRemovals() {
        EntityWorld world = new EntityWorld();
        Enemy first = new Enemy("first");
        world.add(first);
        // Index made here
        assertEquals(1, world.count(Enemy.class));

        Bat bat = new Bat("bat");
        world.add(bat);
        world.add(new Lever("lever"));
        assertEquals(List.of(first, bat), world.all(Enemy.class, new ArrayList<>()));

        world.remove(first);
        assertEquals(List.of(bat), world.all(Enemy.class, new ArrayList<>()));
        assertSame(bat, world.first(Enemy.class));

        // Back in the world: after the others
        world.add(first);
        assertEquals(List.of(bat, first), world.all(Enemy.class, new ArrayList<>()));
        world.clear();
        assertEquals(0, world.count(Enemy.class));
        assertNull(world.find("bat"));
    }

    @Test
    void aRemovedEntityIsNoLongerFoundByTheHooksOfItsRemoval() {
        EntityWorld world = new EntityWorld();
        List<Object> seen = new ArrayList<>();
        Entity watcher = new Entity("watcher") {
            @Override
            protected void onRemoved() {
                seen.add(world.find("watcher"));
                seen.add(world.first(Lever.class));
            }
        };
        world.add(watcher);
        world.add(new Lever("lever"));
        world.count(Lever.class);
        world.clear();
        assertEquals(java.util.Arrays.asList(null, null), seen);
    }

    @Test
    void queriesAllocateNothing() {
        EntityWorld world = new EntityWorld();
        for (int i = 0; i < 200; ++i)
            world.add(i % 2 == 0 ? new Enemy("e" + (i % 7)) : new Lever("l" + (i % 7)));
        List<Enemy> enemies = new ArrayList<>(200);
        List<Entity> named = new ArrayList<>(200);
        world.all(Enemy.class, enemies);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                world.all(Enemy.class, enemies);
                world.findAll("e3", named);
                world.find("l1");
                world.first(Lever.class);
            }
        }, 2000);
    }

    @Test
    void aBatchOfRemovalsKeepsTheOrderOfTheOthers() {
        EntityWorld world = new EntityWorld();
        List<Entity> all = new ArrayList<>();
        for (int i = 0; i < 12; ++i) {
            Entity entity = new Entity("e" + i);
            entity.setLayer(i % 3);
            all.add(entity);
            world.add(entity);
        }
        assertEquals(12, world.count(Entity.class));
        // Removed together, by one pass of the world
        world.add(new Entity("remover") {
            @Override
            protected void update(float seconds) {
                for (int i = 0; i < all.size(); i += 2)
                    world.remove(all.get(i));
            }
        });
        world.update(TICK);
        List<Entity> kept = new ArrayList<>();
        for (int i = 1; i < all.size(); i += 2)
            kept.add(all.get(i));
        kept.add(world.find("remover"));
        assertEquals(kept.size(), world.count(Entity.class));
        List<Entity> found = world.all(Entity.class, new ArrayList<>());
        assertEquals(kept, found);
        List<Entity> drawn = new ArrayList<>(world.drawOrder());
        assertEquals(kept.size(), drawn.size());
        assertTrue(drawn.containsAll(kept));
        for (int i = 1; i < drawn.size(); ++i)
            assertTrue(drawn.get(i - 1).layer() <= drawn.get(i).layer());
    }
}
