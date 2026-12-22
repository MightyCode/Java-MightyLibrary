package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.physics.CollisionCategories;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The step height of an actor: it walks up and down pixel stairs without leaving the ground
class ArcadeStepHeightTest {
    // 30 x 12 cells of 16 pixels at 1 pixel per unit, the floor on the row 10 (its top at 160); stairs of 2 pixels
    // from the column 10: the cell (10 + i, 9) is filled from 2 (i + 1) pixels above the floor, up to 10 pixels
    private static ArrayArcadeGrid stairs() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 10, 30, 2, EArcadeCell.SOLID);
        for (int i = 0; i < 5; ++i) {
            int height = 2 * (i + 1);
            grid.setBoxes(10 + i, 9, EArcadeCell.SOLID, 0, 16 - height, 16, height);
        }
        grid.setBoxes(15, 9, EArcadeCell.SOLID, 0, 6, 16, 10);
        grid.setBoxes(16, 9, EArcadeCell.SOLID, 0, 6, 16, 10);
        return grid;
    }

    private static final class Events implements IArcadeListener {
        final List<String> list = new ArrayList<>();

        @Override
        public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
            list.add("hit " + side);
        }

        @Override
        public void onLand(ArcadeBody body) {
            list.add("land");
        }

        @Override
        public void onLeaveGround(ArcadeBody body) {
            list.add("leave");
        }
    }

    private static ArcadeWorld2D world(IArcadeGrid grid, Events events) {
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid).setListener(events);
    }

    @Test
    void stairsWalkedUpAndDownOnTheGround() {
        Events events = new Events();
        ArcadeWorld2D world = world(stairs(), events);
        ArcadeBody body = world.createActor(120, 148, 8, 12).setStepHeight(2);
        steps(world, 5, TICK);
        assertTrue(body.isOnGround());
        events.list.clear();

        body.setVelocityX(90);
        int highest = body.pixelY();
        for (int i = 0; i < 90; ++i) {
            world.step(TICK);
            assertTrue(body.isOnGround(), "on the ground at the step " + i + ", pixel " + body.pixelX());
            highest = Math.min(highest, body.pixelY());
        }
        assertEquals(138, highest, "up to the top of the stairs (10 pixels)");
        assertTrue(body.pixelX() > 250, "walked up and on: " + body.pixelX());

        body.setVelocityX(-90);
        for (int i = 0; i < 90; ++i) {
            world.step(TICK);
            assertTrue(body.isOnGround(), "on the ground going down, step " + i + ", pixel " + body.pixelX());
        }
        assertEquals(148, body.pixelY(), "back on the floor");
        assertEquals(List.of(), events.list, "no hit, no landing, no leaving");
        assertEquals(-90, body.velocityX(), 1e-4, "its speed kept");
    }

    @Test
    void stepHigherThanItsHeightBlocks() {
        Events events = new Events();
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 10, 30, 2, EArcadeCell.SOLID)
                .setBoxes(10, 9, EArcadeCell.SOLID, 0, 13, 16, 3);
        ArcadeWorld2D world = world(grid, events);
        ArcadeBody body = world.createActor(120, 148, 8, 12).setStepHeight(2);
        grid.setBoxes(20, 9, EArcadeCell.SOLID, 0, 14, 16, 2);
        ArcadeBody without = world.createActor(280, 148, 8, 12);
        steps(world, 5, TICK);
        events.list.clear();
        body.setVelocityX(90);
        without.setVelocityX(90);
        steps(world, 30, TICK);
        assertEquals(152, body.pixelX(), "a step of 3 pixels for a height of 2");
        assertEquals(312, without.pixelX(), "no step height: the step of 2 pixels blocks");
        assertEquals(List.of("hit RIGHT", "hit RIGHT"), events.list);
    }

    @Test
    void ceilingAboveTheStepBlocks() {
        // A ceiling ending at y = 143 over the columns 9 to 12, a step of 2 pixels at the column 10
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 10, 30, 2, EArcadeCell.SOLID)
                .setBoxes(10, 9, EArcadeCell.SOLID, 0, 14, 16, 2);
        for (int column = 9; column <= 12; ++column)
            grid.setBoxes(column, 8, EArcadeCell.SOLID, 0, 15, 16, 1);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody body = world.createActor(150, 144, 8, 16).setStepHeight(4).setVelocityX(90);
        steps(world, 30, TICK);
        assertEquals(152, body.pixelX(), "no room above it");
    }

    @Test
    void lowSolidWalkedUpCrateNot() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 10, 30, 2, EArcadeCell.SOLID);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody plank = world.createKinematic(200, 157, 40, 3);
        ArcadeBody walker = world.createActor(180, 148, 8, 12).setStepHeight(3);
        ArcadeBody crate = world.createActor(100, 157, 8, 3).setPushable(true);
        ArcadeBody pusher = world.createActor(80, 148, 8, 12).setStepHeight(3);
        steps(world, 5, TICK);
        walker.setVelocityX(60);
        pusher.setVelocityX(60);
        steps(world, 30, TICK);
        assertEquals(145, walker.pixelY(), "on the plank");
        assertSame(plank, walker.ground());
        assertEquals(148, pusher.pixelY(), "pushes the crate, stays on the floor");
        assertEquals(pusher.pixelX() + 8, crate.pixelX());
    }

    @Test
    void jumpIsNotPutBackOnTheGround() {
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody body = world.createActor(60, 148, 8, 12).setStepHeight(4);
        steps(world, 5, TICK);
        body.setVelocity(90, -200);
        world.step(TICK);
        assertTrue(body.pixelY() < 148, "rising: " + body.pixelY());
        assertFalse(body.isOnGround());
    }

    @Test
    void riderCarriedUpTheStep() {
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody body = world.createActor(130, 148, 12, 12).setStepHeight(2)
                .setCategories(CollisionCategories.SOLID_BIT);
        ArcadeBody rider = world.createActor(132, 140, 6, 6);
        steps(world, 10, TICK);
        assertSame(body, rider.ground());
        body.setVelocityX(60);
        steps(world, 20, TICK);
        assertTrue(body.pixelY() < 148, "up some steps: " + body.pixelY());
        assertEquals(body.pixelY() - 6, rider.pixelY(), "the rider on it");
    }

    @Test
    void solidRiderCarriedUpTheStep() {
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody carrier = world.createActor(140, 150, 16, 10).setStepHeight(2)
                .setCategories(CollisionCategories.SOLID_BIT);
        ArcadeBody rider = world.createActor(144, 142, 8, 8).setCategories(CollisionCategories.SOLID_BIT);
        steps(world, 2, TICK);
        assertSame(carrier, rider.ground());
        for (int i = 0; i < 24; ++i) {
            carrier.setVelocityX(60);
            world.step(TICK);
        }
        assertEquals(164, carrier.pixelX());
        assertEquals(146, carrier.pixelY(), "two steps up");
        assertEquals(168, rider.pixelX());
        assertEquals(138, rider.pixelY());
    }

    @Test
    void moveByTheGameWalksUpToo() {
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody body = world.createActor(150, 148, 8, 12).setStepHeight(2);
        steps(world, 5, TICK);
        assertFalse(body.move(10, 0));
        assertEquals(146, body.pixelY());
        assertEquals(160, body.pixelX());
        body.move(-10, 0);
        assertEquals(148, body.pixelY(), "and down");
    }

    @Test
    void moveUpByTheGameNotPutBackOnTheGround() {
        // On the first step (2 pixels), moved off it to the left and up: no step down before the rise
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody body = world.createActor(160, 146, 8, 12).setStepHeight(4);
        steps(world, 5, TICK);
        assertTrue(body.isOnGround());
        assertEquals(146, body.pixelY());
        body.move(-10, -5);
        assertEquals(150, body.pixelX());
        assertEquals(141, body.pixelY(), "risen by 5 from the step, not from the floor");
    }

    @Test
    void jumpAgainstAStepDoesNotWalkUpIt() {
        // Against the first step (2 pixels) and jumping: blocked along x this step, not lifted onto it
        ArcadeWorld2D world = world(stairs(), new Events());
        ArcadeBody body = world.createActor(152, 148, 8, 12).setStepHeight(4);
        steps(world, 5, TICK);
        body.setVelocity(90, -200);
        world.step(TICK);
        assertEquals(152, body.pixelX(), "blocked by the step");
        assertTrue(body.pixelY() < 148, "rising: " + body.pixelY());
    }

    @Test
    void carriedBySolidDoesNotWalkUp() {
        // A rider of a kinematic platform (top at 130) carried against a ledge of 2 pixels on its level
        // (x 144 .. 160, y 128 .. 130): pushed back, never lifted onto it
        ArrayArcadeGrid grid = new ArrayArcadeGrid(30, 12, 16).fill(0, 10, 30, 2, EArcadeCell.SOLID)
                .setBoxes(9, 8, EArcadeCell.SOLID, 0, 0, 16, 2);
        ArcadeWorld2D world = world(grid, new Events());
        ArcadeBody platform = world.createKinematic(100, 130, 50, 4);
        ArcadeBody rider = world.createActor(130, 118, 8, 12).setStepHeight(4);
        steps(world, 5, TICK);
        assertSame(platform, rider.ground());
        platform.setVelocityX(60);
        steps(world, 30, TICK);
        assertEquals(118, rider.pixelY(), "not walked up");
        assertEquals(136, rider.pixelX(), "stopped by the ledge");
    }

    @Test
    void settings() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.setPixelsPerUnit(16);
        ArcadeBody body = world.createActor(0, 0, 1, 1);
        assertEquals(0, body.stepHeight());
        body.setStepHeight(0.25f);
        assertEquals(0.25f, body.stepHeight());
        body.setStepHeight(0.2f);
        assertEquals(3 / 16f, body.stepHeight(), "rounded to the pixels");
        assertThrows(IllegalArgumentException.class, () -> body.setStepHeight(-1));
        assertThrows(IllegalArgumentException.class, () -> body.setStepHeight(Float.NaN));
        assertThrows(IllegalStateException.class, () -> world.createKinematic(0, 0, 1, 1).setStepHeight(1));
    }

    private static int[] run() {
        ArcadeWorld2D world = world(stairs(), new Events());
        List<ArcadeBody> bodies = new ArrayList<>();
        for (int i = 0; i < 8; ++i)
            bodies.add(world.createActor(40 + i * 30, 100, 8, 10).setStepHeight(2 + i % 3)
                    .setVelocityX(i % 2 == 0 ? 90 : -90).setRestitution(1, 1));
        steps(world, 300, TICK);
        int[] positions = new int[bodies.size() * 2];
        for (int i = 0; i < bodies.size(); ++i) {
            positions[i * 2] = bodies.get(i).pixelX();
            positions[i * 2 + 1] = bodies.get(i).pixelY();
        }
        return positions;
    }

    @Test
    void deterministicAndAllocationFree() {
        assertArrayEquals(run(), run());

        ArcadeWorld2D world = world(stairs(), new Events());
        for (int i = 0; i < 8; ++i)
            world.createActor(40 + i * 30, 100, 8, 10).setStepHeight(2 + i % 3)
                    .setVelocityX(i % 2 == 0 ? 90 : -90).setRestitution(1, 1);
        steps(world, 120, TICK);
        Allocations.assertNoAllocationPerOperation(count -> steps(world, count, TICK), 240);
    }
}
