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
