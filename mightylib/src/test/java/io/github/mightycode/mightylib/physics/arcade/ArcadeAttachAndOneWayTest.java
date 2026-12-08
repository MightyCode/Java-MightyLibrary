package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

class ArcadeAttachAndOneWayTest {
    // A room with a floor on the row 10 (top at y = 160), a wall on the column 15 (x from 240 to 256)
    private static ArcadeWorld2D world() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(15, 0, 1, 10, EArcadeCell.SOLID);
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    // A grating of 64 x 64 that blocks no actor
    private static ArcadeBody grating(ArcadeWorld2D world, float velocityX, float velocityY) {
        return world.createKinematic(40, 40, 64, 64).setBlocksActors(false).setVelocity(velocityX, velocityY);
    }

    // ---- Attachments ----

    @Test
    void gratingCrossedByTheActorsNotAttached() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 120, 0);
        assertFalse(grating.blocksActors());
        ArcadeBody walker = world.createActor(20, 80, 8, 12).setGravityScale(0).setVelocityX(240);
        ArcadeBody inside = world.createActor(60, 60, 8, 12).setGravityScale(0);
        ArcadeBody ahead = world.createActor(110, 60, 8, 12).setGravityScale(0);
        steps(world, 20, TICK);

        assertEquals(60, inside.pixelX(), "not carried");
        assertEquals(110, ahead.pixelX(), "not pushed");
        assertEquals(100, walker.pixelX(), "not blocked");
    }

    @Test
    void attachedActorCarriedOnBothAxes() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 90, 0);
        ArcadeBody climber = world.createActor(60, 60, 8, 12).setGravityScale(0).attachTo(grating);
        assertSame(grating, climber.attachedTo());
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(20, climber.pixelX() - grating.pixelX(), "carried horizontally, tick " + i);
            assertEquals(20, climber.pixelY() - grating.pixelY());
        }

        for (float velocityY : new float[]{-90, 90}) {
            grating.setVelocity(0, velocityY);
            for (int i = 0; i < 10; ++i) {
                world.step(TICK);
                assertEquals(20, climber.pixelX() - grating.pixelX());
                assertEquals(20, climber.pixelY() - grating.pixelY(), velocityY + ", tick " + i);
            }
        }

        // Its own moves add to the carrying
        grating.setVelocity(60, 0);
        climber.setVelocity(0, -60);
        steps(world, 10, TICK);
        assertEquals(20, climber.pixelX() - grating.pixelX());
        assertEquals(10, climber.pixelY() - grating.pixelY(), "climbed by itself");
    }

    @Test
    void detachedActorNoLongerCarried() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 120, 0);
        ArcadeBody climber = world.createActor(60, 60, 8, 12).setGravityScale(0).attachTo(grating);
        steps(world, 5, TICK);
        assertEquals(70, climber.pixelX());

        assertSame(climber, climber.detach());
        assertNull(climber.attachedTo());
        climber.detach();
        steps(world, 5, TICK);
        assertEquals(70, climber.pixelX());
    }

    @Test
    void attachedActorStoppedByAWallWhileTheSolidGoesOn() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 240, 0);
        ArcadeBody climber = world.createActor(90, 60, 8, 12).setGravityScale(0).attachTo(grating);
        steps(world, 60, TICK);
        assertEquals(232, climber.pixelX(), "against the wall");
        assertTrue(grating.pixelX() > 232, "the grating went on");
    }

    @Test
    void attachmentKeptWhileRemoved() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 120, 0);
        ArcadeBody climber = world.createActor(60, 60, 8, 12).setGravityScale(0).attachTo(grating);
        world.remove(grating);
        steps(world, 5, TICK);
        assertEquals(60, climber.pixelX(), "its solid is not in the world");
        assertSame(grating, climber.attachedTo());

        world.add(grating);
        world.remove(climber);
        steps(world, 5, TICK);
        assertEquals(60, climber.pixelX(), "not in the world");

        world.add(climber);
        steps(world, 5, TICK);
        assertEquals(70, climber.pixelX(), "carried again");
    }

    @Test
    void attachmentReplacedAndChecked() {
        ArcadeWorld2D world = world();
        ArcadeBody first = grating(world, 0, 0);
        ArcadeBody second = grating(world, 120, 0);
        ArcadeBody climber = world.createActor(60, 60, 8, 12).setGravityScale(0).attachTo(first).attachTo(second);
        assertSame(second, climber.attachedTo());
        steps(world, 5, TICK);
        assertEquals(70, climber.pixelX(), "carried by the second only");

        ArcadeBody actor = world.createActor(0, 0, 1, 1);
        assertThrows(IllegalArgumentException.class, () -> climber.attachTo(actor));
        assertThrows(IllegalArgumentException.class, () -> climber.attachTo(new ArcadeWorld2D()
                .createKinematic(0, 0, 1, 1)));
        assertThrows(IllegalStateException.class, () -> first.attachTo(second));
        assertThrows(NullPointerException.class, () -> climber.attachTo(null));
        assertSame(second, climber.attachedTo(), "unchanged by the refused ones");
    }

    @Test
    void attachedToTheBlockingSolidItStandsBeside() {
        ArcadeWorld2D world = world();
        ArcadeBody block = world.createKinematic(40, 100, 32, 32).setVelocity(0, -60);
        // Hangs on the left side of the block
        ArcadeBody hanging = world.createActor(32, 104, 8, 12).setGravityScale(0).attachTo(block);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(4, hanging.pixelY() - block.pixelY(), "carried up, tick " + i);
            assertEquals(32, hanging.pixelX());
        }
    }

    // ---- One-way solids ----

    // A one-way platform of 48 x 8 at (40, 100)
    private static ArcadeBody oneWay(ArcadeWorld2D world) {
        return world.createKinematic(40, 100, 48, 8).setOneWay(true);
    }

    @Test
    void jumpThroughFromBelowThenLand() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = oneWay(world);
        assertTrue(platform.isOneWay());
        ArcadeBody body = world.createActor(50, 148, 8, 12);
        world.step(TICK);
        body.setVelocityY(-500);
        int highest = body.pixelY();
        for (int i = 0; i < 120; ++i) {
            world.step(TICK);
            highest = Math.min(highest, body.pixelY());
        }

        assertTrue(highest + 12 < 100, "went up through it: bottom at " + (highest + 12));
        assertEquals(88, body.pixelY(), "stands on it");
        assertSame(platform, body.ground());
    }

    @Test
    void notCrossedFromTheSides() {
        ArcadeWorld2D world = world().setGravity(0, 0);
        oneWay(world);
        ArcadeBody body = world.createActor(20, 100, 8, 8).setVelocityX(240);
        steps(world, 30, TICK);
        assertTrue(body.pixelX() > 100, "crossed: " + body.pixelX());
    }

    @Test
    void riderCarriedAndPushedUpOnlyFromTheTop() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = oneWay(world).setVelocity(60, -60);
        ArcadeBody rider = world.createActor(50, 88, 8, 12);
        // Halfway in it, from below: neither pushed nor carried
        ArcadeBody inside = world.createActor(70, 102, 8, 12).setGravityScale(0);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(platform.pixelY(), rider.pixelY() + 12, "carried, tick " + i);
            assertEquals(10, rider.pixelX() - platform.pixelX());
        }
        assertEquals(70, inside.pixelX());
        assertEquals(102, inside.pixelY());
    }

    @Test
    void dropThroughAOneWaySolid() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = oneWay(world).setVelocity(60, 0);
        ArcadeBody body = world.createActor(50, 88, 8, 12);
        steps(world, 5, TICK);
        assertSame(platform, body.ground());

        assertTrue(body.dropThrough());
        assertTrue(body.isDroppingThrough());
        steps(world, 60, TICK);
        assertEquals(148, body.pixelY(), "fell to the floor");
        assertFalse(body.isDroppingThrough(), "the drop ended once apart");

        // Lands on it again after a jump
        body.setPosition(platform.x() + 10, 60);
        steps(world, 60, TICK);
        assertSame(platform, body.ground());
    }

    @Test
    void dropThroughABlockingSolidRefused() {
        ArcadeWorld2D world = world();
        world.createKinematic(40, 100, 48, 8);
        ArcadeBody body = world.createActor(50, 88, 8, 12);
        world.step(TICK);
        assertFalse(body.dropThrough());
        assertFalse(body.isDroppingThrough());
    }

    @Test
    void oneWayActorHoldsWhatLandsOnIt() {
        ArcadeWorld2D world = world();
        ArcadeBody shelf = world.createActor(40, 144, 32, 16).setOneWay(true);
        ArcadeBody body = world.createActor(50, 60, 8, 12);
        steps(world, 60, TICK);
        assertEquals(132, body.pixelY());
        assertSame(shelf, body.ground());

        // Walked into from the side: not blocked
        ArcadeBody walker = world.createActor(20, 148, 8, 12).setVelocityX(240);
        steps(world, 15, TICK);
        assertEquals(80, walker.pixelX(), "not blocked");
    }
}
