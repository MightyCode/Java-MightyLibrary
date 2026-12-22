package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The ground past the side of an actor: a walker turns back at an edge
class ArcadeGroundAheadTest {
    // 20 x 12 cells of 16 pixels at 1 pixel per unit, the ground on the cells (5 .. 9, 10): x 80 .. 160, top at 160
    private static ArrayArcadeGrid ledge(EArcadeCell kind) {
        return new ArrayArcadeGrid(20, 12, 16).fill(5, 10, 5, 1, kind);
    }

    private static ArcadeBody standing(ArcadeWorld2D world, float x) {
        ArcadeBody body = world.createActor(x, 148, 8, 12);
        world.step(TICK);
        assertTrue(body.isOnGround());
        return body;
    }

    private static void assertAhead(boolean left, boolean right, ArcadeBody body) {
        assertEquals(left, body.hasGroundAhead(EArcadeSide.LEFT), "left of " + body);
        assertEquals(right, body.hasGroundAhead(EArcadeSide.RIGHT), "right of " + body);
    }

    @Test
    void theEdgesOfTheCells() {
        for (EArcadeCell kind : new EArcadeCell[] {EArcadeCell.SOLID, EArcadeCell.ONE_WAY}) {
            ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(kind));
            assertAhead(true, true, standing(world, 100));
            assertAhead(false, true, standing(world, 80));
            assertAhead(true, true, standing(world, 81));
            assertAhead(true, true, standing(world, 151));
            assertAhead(true, false, standing(world, 152));
            assertAhead(true, false, standing(world, 156));
        }
    }

    @Test
    void theCellsAWalkerGoesThroughAreNoGround() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.ONE_WAY).set(5, 10, EArcadeCell.SOLID));
        ArcadeBody body = world.createActor(86, 148, 8, 12).setPassesOneWayCells(true);
        world.step(TICK);
        assertAhead(true, true, body);
        body.setPosition(88, 148);
        assertAhead(true, false, body);
    }

    @Test
    void theBodiesItsMaskSees() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.SOLID));
        ArcadeBody body = standing(world, 152);
        ArcadeBody platform = world.createKinematic(160, 160, 32, 8);
        assertAhead(true, true, body);
        platform.setOneWay(true);
        assertAhead(true, true, body);
        platform.setCategories(0);
        assertAhead(true, false, body);
        world.remove(platform);
        ArcadeBody crate = world.createActor(160, 160, 16, 16).setPushable(true);
        assertAhead(true, true, body);
        crate.setPosition(160, 161);
        assertAhead(true, false, body);
    }

    @Test
    void aStepDownWithinItsStepHeight() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.SOLID)
                .setBoxes(10, 10, EArcadeCell.SOLID, 0, 3, 16, 13));
        ArcadeBody body = standing(world, 152);
        assertAhead(true, false, body);
        body.setStepHeight(2);
        assertAhead(true, false, body);
        body.setStepHeight(3);
        assertAhead(true, true, body);
    }

    @Test
    void aStepUpWithinItsStepHeight() {
        // Columns 5 to 9 three pixels lower than the columns 10 to 12
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 12, 16).fill(10, 10, 3, 1, EArcadeCell.SOLID);
        for (int column = 5; column < 10; ++column)
            grid.setBoxes(column, 10, EArcadeCell.SOLID, 0, 3, 16, 13);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        ArcadeBody body = world.createActor(152, 151, 8, 12).setStepHeight(3);
        world.step(TICK);
        assertAhead(true, true, body);
        assertFalse(body.isOnWall(), "a step it walks up");

        body.setStepHeight(2);
        world.step(TICK);
        assertTrue(body.isOnWall(EArcadeSide.RIGHT), "too high: a wall");
    }

    @Test
    void aWalkerCrossesStepsAndTurnsBackAtTheEdges() {
        // The ground x 32 .. 288; a step of 3 pixels on the columns 8 to 11, a wall of 4 pixels at the column 15
        ArrayArcadeGrid grid = new ArrayArcadeGrid(20, 12, 16).fill(2, 10, 16, 1, EArcadeCell.SOLID)
                .setBoxes(15, 9, EArcadeCell.SOLID, 0, 12, 16, 4);
        for (int column = 8; column < 12; ++column)
            grid.setBoxes(column, 9, EArcadeCell.SOLID, 0, 13, 16, 3);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 600).setGrid(grid);
        ArcadeBody body = world.createActor(60, 148, 8, 12).setStepHeight(3);
        world.step(TICK);
        EArcadeSide side = EArcadeSide.RIGHT;
        int least = body.pixelX();
        int greatest = least;
        for (int tick = 0; tick < 600; ++tick) {
            assertTrue(body.isOnGround(), "tick " + tick);
            if (body.isOnWall(side) || !body.hasGroundAhead(side))
                side = side == EArcadeSide.RIGHT ? EArcadeSide.LEFT : EArcadeSide.RIGHT;
            body.setVelocityX(side == EArcadeSide.RIGHT ? 60 : -60);
            world.step(TICK);
            least = Math.min(least, body.pixelX());
            greatest = Math.max(greatest, body.pixelX());
        }
        assertEquals(32, least, "to the edge");
        assertEquals(232, greatest, "against the wall, past the step");
    }

    @Test
    void aWallOnTheGroundIsNoEdge() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.SOLID).set(9, 9, EArcadeCell.SOLID));
        ArcadeBody body = standing(world, 136);
        assertTrue(body.isOnWall(EArcadeSide.RIGHT));
        assertAhead(true, true, body);
    }

    @Test
    void nothingChangedByTheQuestion() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.SOLID));
        ArcadeBody body = standing(world, 120).setStepHeight(4);
        ArcadeBody platform = world.createKinematic(100, 172, 8, 8);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                body.hasGroundAhead(EArcadeSide.RIGHT);
        }, 2_000);
        assertEquals(120, body.pixelX());
        assertEquals(148, body.pixelY());
        assertEquals(8, body.pixelWidth());
        assertNull(body.ground());
        assertEquals(172, platform.pixelY());
        world.step(TICK);
        assertTrue(body.isOnGround());
    }

    @Test
    void refusedOrAlwaysFalse() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ledge(EArcadeCell.SOLID));
        ArcadeBody body = standing(world, 100);
        assertThrows(IllegalArgumentException.class, () -> body.hasGroundAhead(EArcadeSide.BOTTOM));
        body.setPosition(100, 140);
        assertAhead(false, false, body);
        body.setPosition(100, 148);
        world.remove(body);
        assertAhead(false, false, body);
        assertAhead(false, false, world.createKinematic(100, 148, 8, 12));
    }
}
