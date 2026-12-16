package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The move of an actor given by the code (ArcadeBody.move) and the actors that pass through the one-way cells
class ArcadeMoveTest {
    // A room with a floor on the row 10 (top at y = 160), a wall on the column 15 (x from 240 to 256)
    private static ArcadeWorld2D world() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(15, 0, 1, 10, EArcadeCell.SOLID);
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    @Test
    void movedNowUntilSomethingStopsIt() {
        ArcadeWorld2D world = world();
        ArcadeBody walker = world.createActor(200, 148, 8, 12).setVelocityX(5);
        assertFalse(walker.move(10, 0));
        assertEquals(210, walker.pixelX(), "moved at once");
        assertEquals(5, walker.velocityX(), "the velocity stays");
        assertTrue(walker.move(40, 0), "the wall stops it");
        assertEquals(232, walker.pixelX());
        assertTrue(walker.move(1, 0), "still against the wall");
        assertFalse(walker.move(-1, 0));
        assertEquals(231, walker.pixelX());
        assertTrue(walker.move(0, 5), "the floor stops it");
        assertEquals(148, walker.pixelY());
    }

    @Test
    void aFractionOfAPixelIsKept() {
        ArcadeWorld2D world = world();
        ArcadeBody walker = world.createActor(40, 148, 8, 12);
        for (int i = 0; i < 4; ++i)
            assertFalse(walker.move(0.25f, 0));
        assertEquals(41, walker.pixelX(), "four quarters make a pixel");
    }

    @Test
    void pushesAndCarriesAsAStep() {
        ArcadeWorld2D world = world();
        ArcadeBody crate = world.createActor(80, 144, 16, 16).setPushable(true);
        ArcadeBody pusher = world.createActor(64, 148, 8, 12);
        ArcadeBody rider = world.createActor(84, 132, 8, 12);
        steps(world, 2, TICK);
        assertSame(crate, rider.ground());
        assertFalse(pusher.move(16, 0), "8 pixels to the crate, then 8 pushing it");
        assertEquals(88, crate.pixelX(), "the crate pushed");
        assertEquals(80, pusher.pixelX());
        assertEquals(92, rider.pixelX(), "the rider of the crate carried");

        // What its mask does not see does not stop it
        ArcadeBody ghost = world.createActor(60, 148, 8, 12).setMask(0);
        assertFalse(ghost.move(30, 0));
        assertEquals(90, ghost.pixelX());
    }

    @Test
    void anActorInItsWorldOnly() {
        ArcadeWorld2D world = world();
        assertThrows(IllegalStateException.class, () -> world.createKinematic(0, 0, 1, 1).move(1, 0));
        ArcadeBody gone = world.createActor(40, 148, 8, 12);
        world.remove(gone);
        assertThrows(IllegalStateException.class, () -> gone.move(1, 0));
        assertThrows(IllegalArgumentException.class, () -> world.createActor(0, 0, 1, 1).move(Float.NaN, 0));
    }

    @Test
    void passesThroughTheOneWayCells() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(2, 6, 6, 1, EArcadeCell.ONE_WAY);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
        ArcadeBody stands = world.createActor(40, 84, 8, 12);
        ArcadeBody passes = world.createActor(60, 84, 8, 12).setPassesOneWayCells(true);
        assertTrue(passes.passesOneWayCells());
        steps(world, 40, TICK);
        assertEquals(84, stands.pixelY(), "on the one-way cells");
        assertEquals(148, passes.pixelY(), "through them, on the floor");
        assertTrue(passes.isOnGround());
    }
}
