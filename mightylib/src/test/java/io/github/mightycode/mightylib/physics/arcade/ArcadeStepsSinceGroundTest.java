package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The steps since an actor stood on the ground, and how it left it (ArcadeBody.stepsSinceGround, leftGroundRising)
class ArcadeStepsSinceGroundTest {
    // A floor on the row 10 (top at y = 160) from x = 0 to 160, a pit after it; one-way cells on the row 6 (top at
    // y = 96) from x = 192 to 288
    private static ArrayArcadeGrid grid() {
        return new ArrayArcadeGrid(20, 12, 16)
                .fill(0, 10, 10, 2, EArcadeCell.SOLID)
                .fill(12, 6, 6, 1, EArcadeCell.ONE_WAY);
    }

    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid());
    }

    @Test
    void neverOnTheGroundUntilItStandsOnIt() {
        ArcadeWorld2D world = world();
        ArcadeBody faller = world.createActor(40, 100, 8, 12);
        ArcadeBody solid = world.createKinematic(100, 40, 16, 16);
        assertEquals(ArcadeBody.NEVER_ON_GROUND, faller.stepsSinceGround(), "before any step");
        world.step(TICK);
        assertEquals(ArcadeBody.NEVER_ON_GROUND, faller.stepsSinceGround(), "falling since it entered the world");
        assertFalse(faller.leftGroundRising());

        steps(world, 60, TICK);
        assertTrue(faller.isOnGround());
        assertEquals(0, faller.stepsSinceGround(), "landed");
        assertEquals(ArcadeBody.NEVER_ON_GROUND, solid.stepsSinceGround(), "a kinematic solid stands on nothing");
    }

    @Test
    void countsTheStepsAfterAFallFromAnEdge() {
        ArcadeWorld2D world = world();
        ArcadeBody walker = world.createActor(150, 148, 8, 12);
        steps(world, 3, TICK);
        assertEquals(0, walker.stepsSinceGround());

        assertFalse(walker.move(11, 0), "past the edge");
        assertEquals(0, walker.stepsSinceGround(), "counted by the steps only");
        world.step(TICK);
        assertFalse(walker.isOnGround());
        assertEquals(1, walker.stepsSinceGround(), "the first step in the air");
        assertFalse(walker.leftGroundRising(), "left by falling");
        steps(world, 4, TICK);
        assertEquals(5, walker.stepsSinceGround());
        assertFalse(walker.leftGroundRising());
    }

    @Test
    void aJumpLeavesTheGroundRisingUntilItLands() {
        ArcadeWorld2D world = world();
        ArcadeBody jumper = world.createActor(40, 148, 8, 12);
        steps(world, 2, TICK);

        jumper.setVelocityY(-300);
        world.step(TICK);
        assertEquals(1, jumper.stepsSinceGround());
        assertTrue(jumper.leftGroundRising(), "left by its own upward velocity");
        world.step(TICK);
        assertEquals(2, jumper.stepsSinceGround());
        assertTrue(jumper.leftGroundRising(), "kept in the air, falling or not");

        steps(world, 120, TICK);
        assertTrue(jumper.isOnGround());
        assertEquals(0, jumper.stepsSinceGround());
        assertFalse(jumper.leftGroundRising(), "forgotten on the ground");
    }

    @Test
    void aJumpStoppedAtOnceByACeilingStillRises() {
        // A ceiling 4 pixels above its head (bottom of the cell at y = 144)
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500)
                .setGrid(grid().fill(2, 8, 1, 1, EArcadeCell.SOLID));
        ArcadeBody jumper = world.createActor(36, 148, 8, 12);
        steps(world, 2, TICK);

        jumper.setVelocityY(-600);
        world.step(TICK);
        assertTrue(jumper.isOnCeiling());
        assertEquals(0, jumper.velocityY(), "stopped by the ceiling");
        assertEquals(1, jumper.stepsSinceGround());
        assertTrue(jumper.leftGroundRising(), "its velocity at the start of the step went up");
    }

    @Test
    void droppingThroughAOneWayPlatformIsAFall() {
        ArcadeWorld2D world = world();
        ArcadeBody dropper = world.createActor(220, 84, 8, 12);
        steps(world, 2, TICK);
        assertTrue(dropper.isOnGround());

        assertTrue(dropper.dropThrough());
        world.step(TICK);
        assertEquals(1, dropper.stepsSinceGround());
        assertFalse(dropper.leftGroundRising());
    }

    @Test
    void forgottenWhenRemovedFromItsWorld() {
        ArcadeWorld2D world = world();
        ArcadeBody walker = world.createActor(40, 148, 8, 12);
        steps(world, 2, TICK);
        assertEquals(0, walker.stepsSinceGround());

        world.remove(walker);
        assertEquals(ArcadeBody.NEVER_ON_GROUND, walker.stepsSinceGround());
        walker.setPosition(40, 20);
        world.add(walker);
        world.step(TICK);
        assertEquals(ArcadeBody.NEVER_ON_GROUND, walker.stepsSinceGround(), "back in the air of its world");
    }
}
