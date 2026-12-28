package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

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
        return world.createKinematic(40, 40, 64, 64).setCategories(0).setVelocity(velocityX, velocityY);
    }

    // ---- Attachments ----

    @Test
    void gratingCrossedByTheActorsNotAttached() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = grating(world, 120, 0);
        assertEquals(0, grating.categories());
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

    // ---- Solids of several boxes ----

    @Test
    void aSolidMovesWithTheSolidItIsAttachedTo() {
        ArcadeWorld2D world = world();
        ArcadeBody door = world.createKinematic(40, 40, 8, 8);
        // Before the door in no order: a part made first moves with it in the same step
        ArcadeBody low = world.createKinematic(40, 60, 8, 20).setVelocity(500, 500);
        low.moveBy(100, 0);
        low.attachTo(door);
        assertSame(door, low.attachedTo());
        low.moveBy(100, 0).moveTo(0, 0);
        door.setVelocity(90, -30);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(0, low.pixelX() - door.pixelX(), "tick " + i);
            assertEquals(20, low.pixelY() - door.pixelY(), "tick " + i);
        }
        assertEquals(70, door.pixelX());
        assertEquals(30, door.pixelY());

        door.setVelocity(0, 0).moveTo(100, 40);
        world.step(TICK);
        assertEquals(100, low.pixelX());
        door.setPosition(20, 20);
        assertEquals(20, low.pixelX(), "placed with it");
        assertEquals(40, low.pixelY());

        world.remove(door);
        door.setPosition(60, 20);
        steps(world, 5, TICK);
        assertEquals(60, low.pixelX(), "kept in place around it, its own velocity unused");
        world.add(door);
        low.detach().setVelocity(0, 0);
        door.moveBy(10, 0);
        world.step(TICK);
        assertEquals(60, low.pixelX(), "alone again");
    }

    @Test
    void theBoxesOfASolidPushAndCarryAsOne() {
        ArcadeWorld2D world = world().setGravity(0, 0);
        // Two pillars 12 pixels apart, an actor of 12 between them, another on the left one, against the higher right one
        ArcadeBody left = world.createKinematic(40, 100, 8, 20);
        ArcadeBody right = world.createKinematic(60, 80, 8, 40).attachTo(left);
        ArcadeBody between = world.createActor(48, 104, 12, 12).setIncompressible(true);
        ArcadeBody rider = world.createActor(44, 88, 16, 12);
        assertTrue(world.fits(between));
        left.setVelocity(60, 0);
        steps(world, 30, TICK);
        assertEquals(70, left.pixelX(), "the actor between them stops nothing: the front pillar leaves");
        assertEquals(90, right.pixelX());
        assertEquals(78, between.pixelX(), "pushed by the rear pillar");
        assertEquals(74, rider.pixelX(), "carried against the front pillar, not a pixel behind");

        left.setVelocity(-60, 0);
        steps(world, 30, TICK);
        assertEquals(40, left.pixelX());
        assertEquals(48, between.pixelX(), "pushed back by the right pillar");
        assertEquals(44, rider.pixelX());
    }

    @Test
    void anIncompressibleActorStopsEveryBoxAndACrushIsToldOnce() {
        ArcadeWorld2D world = world().setGravity(0, 0);
        ArcadeBody top = world.createKinematic(200, 40, 8, 8);
        ArcadeBody low = world.createKinematic(200, 48, 8, 8).attachTo(top);
        // Against the wall (x 240), in front of the low box only, then of both
        ArcadeBody small = world.createActor(228, 48, 12, 8).setIncompressible(true);
        top.setVelocity(60, 0);
        steps(world, 60, TICK);
        assertEquals(220, low.pixelX(), "stopped by the actor");
        assertEquals(220, top.pixelX(), "with it");

        world.remove(small);
        ArcadeBody tall = world.createActor(228, 40, 12, 16);
        List<ArcadeBody> crushers = new ArrayList<>();
        world.setListener(new IArcadeListener() {
            @Override
            public void onCrush(ArcadeBody actor, ArcadeBody solid) {
                assertSame(tall, actor);
                crushers.add(solid);
            }
        });
        world.step(TICK);
        assertEquals(List.of(top), crushers, "once, by the first box");
        assertEquals(221, low.pixelX());
    }

    @Test
    void aSetHasOneLevel() {
        ArcadeWorld2D world = world();
        ArcadeBody door = world.createKinematic(0, 0, 8, 8);
        ArcadeBody part = world.createKinematic(8, 0, 8, 8).attachTo(door);
        ArcadeBody other = world.createKinematic(16, 0, 8, 8);
        assertThrows(IllegalArgumentException.class, () -> other.attachTo(part), "a part has no part");
        assertThrows(IllegalStateException.class, () -> door.attachTo(other), "it has parts");
        assertThrows(IllegalArgumentException.class, () -> door.attachTo(door));
        ArcadeBody rider = world.createActor(8, 20, 4, 4).setGravityScale(0).attachTo(part);
        door.moveBy(6, 0);
        world.step(TICK);
        assertEquals(14, rider.pixelX(), "an actor attached to a part is carried");
        other.attachTo(door);
        assertSame(door, other.attachedTo());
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
