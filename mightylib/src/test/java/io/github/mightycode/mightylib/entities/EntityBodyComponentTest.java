package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.entities.EntityWorldTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The body of an entity: made at its box, copied into it after the step, taken out with it
class EntityBodyComponentTest {
    // Reads its position at its update (after the component)
    static final class Faller extends Entity {
        float seenY = Float.NaN;

        @Override
        protected void update(float seconds) {
            seenY = y();
        }
    }

    @Test
    void theBoxOfTheBodyIsCopiedAfterTheStep() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        physics.setGravity(0, 600);
        EntityWorld world = new EntityWorld();
        Faller faller = new Faller();
        faller.setBox(10, 20, 8, 16);
        ArcadeBodyComponent component = faller.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        assertNull(component.body());

        world.add(faller);
        ArcadeBody body = component.body();
        assertNotNull(body);
        assertTrue(body.isInWorld());
        assertSame(faller, body.userData());
        assertEquals(EArcadeRole.ACTOR, body.role());
        assertEquals(10, body.x());
        assertEquals(16, body.height());

        for (int tick = 0; tick < 30; ++tick) {
            physics.step(TICK);
            world.update(TICK);
            assertEquals(body.y(), faller.y(), "tick " + tick);
            assertEquals(body.y(), faller.seenY, "the entity sees the step at its update, tick " + tick);
        }
        assertTrue(faller.y() > 20);
    }

    @Test
    void theBodyLeavesWithTheEntity() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        Entity door = new Entity("door").setBox(0, 0, 1, 3);
        ArcadeBodyComponent component = door.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        world.add(door);
        assertEquals(1, physics.bodies().size());
        assertEquals(EArcadeRole.KINEMATIC, component.body().role());

        world.remove(door);
        assertTrue(physics.bodies().isEmpty());
        assertFalse(component.body().isInWorld());

        // Back: the same body added again
        world.add(door);
        assertEquals(1, physics.bodies().size());
    }

    @Test
    void thePartsOfABodyAreInThePhysicsWithIt() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        ArcadeBody top = physics.createKinematic(0, 0, 8, 8);
        ArcadeBody low = physics.createKinematic(0, 16, 8, 8);
        ArcadeBodyComponent component = new ArcadeBodyComponent(top).addPart(low).addPart(low);
        assertEquals(1, component.parts().size(), "added once");
        assertSame(top, low.attachedTo());

        Entity door = new Entity("door").setBox(0, 0, 8, 24);
        door.add(component);
        world.add(door);
        assertSame(door, low.userData());
        component.setSolid(false);
        assertTrue(physics.bodies().isEmpty());
        component.setSolid(true);
        assertEquals(2, physics.bodies().size());

        ArcadeBody other = physics.createKinematic(50, 0, 8, 8);
        ArcadeBody taken = physics.createKinematic(50, 8, 8, 8).attachTo(other);
        assertThrows(IllegalArgumentException.class, () -> component.addPart(taken));
        assertThrows(IllegalArgumentException.class, () -> component.addPart(physics.createActor(80, 0, 8, 8)));
        assertThrows(IllegalStateException.class,
                () -> new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC).addPart(other));

        assertTrue(world.remove(door));
        assertFalse(low.isInWorld());
        assertFalse(top.isInWorld());
    }

    @Test
    void aBodyOutOfThePhysicsLetsTheEntityBeCarried() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        EntityWorld world = new EntityWorld();
        Entity player = new Entity("player").setBox(0, 0, 1, 2);
        ArcadeBody crateBody = physics.createActor(5, 0, 1, 1);
        Entity crate = new Entity("crate").setBox(5, 0, 1, 1);
        crate.add(new ArcadeBodyComponent(crateBody));
        world.add(crate);
        world.add(player);

        // Picked up
        physics.remove(crateBody);
        crate.attachTo(player, 0, -1);
        player.setPosition(3, 4);
        world.update(TICK);
        assertEquals(3, crate.x());
        assertEquals(3, crate.y());
    }
}
