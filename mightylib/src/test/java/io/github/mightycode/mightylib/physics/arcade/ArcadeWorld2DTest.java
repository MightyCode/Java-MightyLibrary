package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

// Screen coordinates: y grows downward, a gravity that pulls down is positive
class ArcadeWorld2DTest {
    static final float TICK = 1f / 60f;

    // A room of 20 x 12 cells of 16 pixels: solid floor on the row 10 (top at y = 160)
    static ArrayArcadeGrid room() {
        return new ArrayArcadeGrid(20, 12, 16).fill(0, 10, 20, 2, EArcadeCell.SOLID);
    }

    static void steps(ArcadeWorld2D world, int count, float seconds) {
        for (int i = 0; i < count; ++i)
            world.step(seconds);
    }

    @Test
    void stepsCountedWithoutThePausedOnes() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        assertEquals(0, world.stepCount());
        steps(world, 3, TICK);
        assertEquals(3, world.stepCount());

        assertTrue(world.willStep());
        PhysicsAccess.arcadeWorld().setPaused(world, true);
        assertFalse(world.willStep(), "paused");
        steps(world, 3, TICK);
        assertEquals(3, world.stepCount(), "skipped while paused");
        PhysicsAccess.arcadeWorld().allowSteps(world, 2);
        assertTrue(world.willStep(), "a step allowed");
        steps(world, 1, TICK);
        assertTrue(world.willStep(), "a second step allowed");
        steps(world, 2, TICK);
        assertEquals(5, world.stepCount(), "the steps allowed run");
        assertFalse(world.willStep(), "the steps allowed are done");
        PhysicsAccess.arcadeWorld().setPaused(world, false);
        assertTrue(world.willStep());
        world.step(0);
        assertEquals(6, world.stepCount(), "a step of 0 seconds counts");
    }

    @Test
    void fallsAndLandsAtTheExactPixel() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(room());
        ArcadeBody body = world.createActor(20, 0, 8, 12);

        for (int i = 0; i < 300; ++i) {
            world.step(TICK);
            assertTrue(body.pixelY() + body.pixelHeight() <= 160, "never in the floor, tick " + i);
        }

        assertEquals(148, body.pixelY());
        assertEquals(20, body.pixelX());
        assertTrue(body.isOnGround());
        assertFalse(body.isOnCeiling());
        assertFalse(body.isOnWall());
        // Resting: the speed is at most what one tick of gravity gives
        assertTrue(body.velocityY() <= 1500 * TICK + 1e-3, "speed " + body.velocityY());
    }

    @Test
    void wallOfOnePixelNotCrossedAtFourPixelsPerTick() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(100, 100, 1).fill(50, 0, 1, 100, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(1, 10, 8, 8).setVelocity(240, 0);

        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            assertTrue(body.pixelX() + body.pixelWidth() <= 50, "tick " + i);
        }

        assertEquals(42, body.pixelX());
        assertEquals(0, body.velocityX());
        assertEquals(0, body.remainderX());
        assertTrue(body.isOnWall(EArcadeSide.RIGHT));
        assertFalse(body.isOnWall(EArcadeSide.LEFT));
        assertFalse(body.isOnGround());
    }

    @Test
    void leftWallAndCeiling() {
        ArrayArcadeGrid grid = room().fill(0, 0, 1, 12, EArcadeCell.SOLID).fill(0, 0, 20, 1, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(60, 60, 8, 8).setVelocity(-300, -300);

        steps(world, 30, TICK);

        assertEquals(16, body.pixelX(), "against the right side of the wall column");
        assertEquals(16, body.pixelY(), "against the bottom side of the ceiling row");
        assertEquals(0, body.velocityX());
        assertEquals(0, body.velocityY());
        assertTrue(body.isOnWall(EArcadeSide.LEFT));
        assertTrue(body.isOnCeiling());
        assertTrue(body.isTouching(EArcadeSide.TOP));
        assertFalse(body.isOnGround());
    }

    @Test
    void slidesAlongAWall() {
        ArrayArcadeGrid grid = room().fill(5, 0, 1, 10, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        // Pushed against the wall while going down
        ArcadeBody body = world.createActor(72, 0, 8, 8).setVelocity(240, 120);

        for (int i = 0; i < 100; ++i) {
            world.step(TICK);
            body.setVelocityX(240);
            assertEquals(72, body.pixelX(), "kept against the wall, tick " + i);
            assertTrue(body.isOnWall(EArcadeSide.RIGHT), "tick " + i);
        }

        assertEquals(152, body.pixelY(), "slid down to the floor");
        assertTrue(body.isOnGround());
    }

    @Test
    void diagonalOntoACornerMovesXThenY() {
        // Solid cell (1, 1): pixels 16..31 on both axes
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16).set(1, 1, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(0, 0, 8, 8).setVelocity(240, 240);

        steps(world, 2, TICK);
        assertEquals(8, body.pixelX());
        assertEquals(8, body.pixelY());

        // X first: the right side goes over the corner, then Y lands on the top of the cell
        world.step(TICK);
        assertEquals(12, body.pixelX());
        assertEquals(8, body.pixelY());
        assertEquals(0, body.velocityY());
        assertEquals(240, body.velocityX());
        assertTrue(body.isOnGround(), "on the top of the corner");
        assertFalse(body.isOnWall());
    }

    @Test
    void veryHighSpeedCrossesNothing() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(1000, 4, 16).fill(900, 0, 1, 4, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(0, 8, 8, 8).setVelocity(1_000_000, 0);

        world.step(TICK);

        assertEquals(900 * 16 - 8, body.pixelX());
        assertTrue(body.isOnWall(EArcadeSide.RIGHT));
    }

    @Test
    void remainderMovesOnePixelEveryFourSteps() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody body = world.createActor(0, 0, 1, 1).setVelocity(0.25f, 0);

        int previous = 0;
        int moves = 0;
        for (int i = 1; i <= 40; ++i) {
            world.step(1);
            assertTrue(body.pixelX() - previous <= 1);
            if (body.pixelX() != previous)
                ++moves;
            previous = body.pixelX();
            assertTrue(body.remainderX() >= -0.5f && body.remainderX() < 0.5f, "remainder " + body.remainderX());
            assertEquals(i * 0.25f, body.x(), 1e-6);
        }
        assertEquals(10, moves);
        assertEquals(10, body.pixelX());

        // At a real tick: 15 pixels per second is 0.25 pixel per tick
        ArcadeBody ticked = new ArcadeWorld2D().createActor(0, 0, 1, 1).setVelocity(15, 0);
        steps(ticked.world(), 400, TICK);
        assertEquals(100, ticked.pixelX());
    }

    @Test
    void unitsOfTheGame() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGrid(room().fill(10, 0, 1, 10,
                EArcadeCell.SOLID));
        // 15 units per second at 16 pixels per unit: 4 pixels per tick
        ArcadeBody body = world.createActor(1, 2, 1, 1.5f).setVelocity(15, 0);
        assertEquals(16, body.pixelX());
        assertEquals(32, body.pixelY());
        assertEquals(16, body.pixelWidth());
        assertEquals(24, body.pixelHeight());

        world.step(TICK);
        assertEquals(20, body.pixelX());
        assertEquals(1.25f, body.x(), 1e-5);

        steps(world, 100, TICK);
        assertEquals(144, body.pixelX(), "stopped against the column 10");
        assertEquals(9, body.x(), 1e-5);
    }

    @Test
    void gravityInUnits() {
        // 1 unit = 16 pixels; 1 unit / s² for one second reaches 1 unit / s
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGravity(0, 1);
        ArcadeBody body = world.createActor(0, 0, 1, 1);
        steps(world, 60, TICK);
        assertEquals(1, body.velocityY(), 1e-4);

        ArcadeBody flying = world.createActor(0, 0, 1, 1).setGravityScale(0);
        steps(world, 60, TICK);
        assertEquals(0, flying.velocityY());
        assertEquals(0, flying.pixelY());
    }

    @Test
    void restitutionAboveTheThreshold() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(room());
        // One pixel per tick toward the floor
        ArcadeBody ball = world.createActor(0, 150, 8, 8).setVelocity(0, 60).setRestitution(0.5f, 20);

        steps(world, 3, TICK);
        assertEquals(152, ball.pixelY());
        assertEquals(-30, ball.velocityY(), 1e-4);

        ArcadeBody slow = world.createActor(40, 151, 8, 8).setVelocity(0, 15).setRestitution(0.5f, 20);
        steps(world, 10, TICK);
        assertEquals(152, slow.pixelY());
        assertEquals(0, slow.velocityY());
    }

    @Test
    void impulseAddsToTheVelocity() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        ArcadeBody body = world.createActor(0, 0, 1, 1).setVelocity(1, 2);
        body.impulse(3, -5);
        assertEquals(4, body.velocityX());
        assertEquals(-3, body.velocityY());
    }

    @Test
    void removedThenAddedBack() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1000).setGrid(room());
        ArcadeBody stone = world.createActor(0, 0, 8, 8);
        ArcadeBody other = world.createActor(50, 0, 8, 8);

        world.step(TICK);
        steps(world, 60, TICK);
        assertTrue(stone.isOnGround());
        assertTrue(world.remove(stone));
        assertFalse(stone.isInWorld());
        assertFalse(stone.isOnGround(), "contacts forgotten");
        assertFalse(world.remove(stone));
        assertEquals(1, world.bodies().size());

        stone.setPosition(0, 0);
        steps(world, 10, TICK);
        assertEquals(0, stone.pixelY(), "not stepped while removed");

        stone.setPosition(100, 20).setVelocity(0, 0);
        world.add(stone);
        assertTrue(stone.isInWorld());
        assertSame(stone, world.bodies().get(1), "put back after the bodies already there");
        assertSame(other, world.bodies().get(0));
        steps(world, 120, TICK);
        assertEquals(152, stone.pixelY());

        assertThrows(IllegalStateException.class, () -> world.add(stone));
        ArcadeWorld2D another = new ArcadeWorld2D();
        assertThrows(IllegalArgumentException.class, () -> another.add(stone));
        assertFalse(another.remove(stone));
        assertThrows(UnsupportedOperationException.class, () -> world.bodies().clear());
    }

    @Test
    void removedBodyIsNoLongerAGround() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1000).setGrid(room());
        ArcadeBody crate = world.createActor(0, 0, 8, 8).setPushable(true);
        ArcadeBody stone = world.createActor(0, -20, 8, 8);

        steps(world, 60, TICK);
        assertSame(crate, stone.ground());
        assertTrue(world.remove(crate));
        assertNull(stone.ground(), "no ground out of the world, even before the next step");

        steps(world, 60, TICK);
        assertNull(stone.ground());
        assertTrue(stone.isOnGround(), "fell onto the floor");
    }

    @Test
    void gridOriginAndOutside() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 1, 16).fill(0, 0, 4, 1, EArcadeCell.SOLID).setOrigin(-5, 40);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1000).setGrid(grid);
        ArcadeBody onGrid = world.createActor(0, 0, 4, 4);
        ArcadeBody outside = world.createActor(100, 0, 4, 4);

        steps(world, 60, TICK);
        assertEquals(36, onGrid.pixelY());
        assertTrue(outside.pixelY() > 100, "nothing outside the grid");

        grid.setOutside(EArcadeCell.SOLID);
        ArcadeBody walled = world.createActor(-20, 20, 4, 4).setGravityScale(0).setVelocity(600, 0);
        steps(world, 2, TICK);
        assertEquals(-9, walled.pixelX(), "stopped by the solid outside on the left of the origin");
    }

    @Test
    void bodyInsideASolidCellGetsOut() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16).set(1, 1, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(20, 20, 4, 4).setVelocity(240, 0);

        steps(world, 5, TICK);
        assertEquals(40, body.pixelX());
    }

    @Test
    void cellChangedActsAtTheNextStep() {
        ArrayArcadeGrid grid = new ArrayArcadeGrid(4, 4, 16);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(0, 0, 8, 8).setVelocity(240, 0);
        world.step(TICK);
        grid.set(1, 0, EArcadeCell.SOLID);
        steps(world, 5, TICK);
        assertEquals(8, body.pixelX());
    }

    @Test
    void deterministic() {
        float[] first = run(new Random(7));
        float[] second = run(new Random(7));
        assertArrayEquals(first, second);
    }

    private static float[] run(Random random) {
        ArrayArcadeGrid grid = room();
        for (int i = 0; i < 15; ++i)
            grid.set(random.nextInt(20), random.nextInt(10), EArcadeCell.SOLID);

        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16).setGravity(0, 30).setGrid(grid);
        ArcadeBody[] bodies = new ArcadeBody[20];
        for (int i = 0; i < bodies.length; ++i)
            bodies[i] = world.createActor(random.nextFloat() * 18, random.nextFloat() * 8, 0.5f, 0.75f)
                    .setRestitution(random.nextFloat(), 2);

        for (int tick = 0; tick < 600; ++tick) {
            if (tick % 30 == 0) {
                for (ArcadeBody body : bodies)
                    body.impulse(random.nextFloat() * 20 - 10, random.nextFloat() * -10);
            }
            world.step(TICK);
        }

        float[] state = new float[bodies.length * 4];
        for (int i = 0; i < bodies.length; ++i) {
            state[i * 4] = bodies[i].x();
            state[i * 4 + 1] = bodies[i].y();
            state[i * 4 + 2] = bodies[i].velocityX();
            state[i * 4 + 3] = bodies[i].velocityY();
        }
        return state;
    }

    @Test
    void stepRefusesANegativeDuration() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        assertThrows(IllegalArgumentException.class, () -> world.step(-1));
        assertThrows(IllegalArgumentException.class, () -> world.step(Float.NaN));
        assertThrows(IllegalStateException.class, world::step, "no engine on the thread");
        world.step(0);
    }
}
