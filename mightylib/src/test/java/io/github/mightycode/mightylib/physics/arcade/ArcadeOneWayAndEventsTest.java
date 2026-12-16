package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

class ArcadeOneWayAndEventsTest {
    // Floor on the row 10 (top at y = 160), one-way platform on the row 5, columns 4 to 9 (top at y = 80)
    private static ArcadeWorld2D world() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(4, 5, 6, 1, EArcadeCell.ONE_WAY);
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    // A body of 8 x 12 standing on the floor under the platform
    private static ArcadeBody onFloor(ArcadeWorld2D world) {
        ArcadeBody body = world.createActor(100, 148, 8, 12);
        world.step(TICK);
        assertTrue(body.isOnGround());
        return body;
    }

    @Test
    void jumpsThroughFromBelowAndLandsOnTop() {
        ArcadeWorld2D world = world();
        ArcadeBody body = onFloor(world);

        // Peak about 96 pixels higher: the bottom goes above the top of the platform (80)
        body.setVelocityY(-550);
        int highest = body.pixelY();
        for (int i = 0; i < 120; ++i) {
            world.step(TICK);
            highest = Math.min(highest, body.pixelY());
        }

        assertTrue(highest + 12 < 80, "went through, bottom at " + (highest + 12));
        assertEquals(68, body.pixelY(), "stands on the top of the platform");
        assertTrue(body.isOnGround());
        assertFalse(body.isOnCeiling());
    }

    @Test
    void fallsBackThroughWhenTheJumpStopsInside() {
        ArcadeWorld2D world = world();
        ArcadeBody body = onFloor(world);

        // Peak about 66 pixels higher: the bottom stops inside the platform, under its top
        body.setVelocityY(-458);
        int highest = body.pixelY();
        for (int i = 0; i < 120; ++i) {
            world.step(TICK);
            highest = Math.min(highest, body.pixelY());
        }

        assertTrue(highest + 12 > 80 && highest + 12 < 96, "bottom inside the platform at its peak: "
                + (highest + 12));
        assertEquals(148, body.pixelY(), "back on the floor");
    }

    @Test
    void crossedFromTheSides() {
        ArcadeWorld2D world = world().setGravity(0, 0);
        ArcadeBody body = world.createActor(20, 82, 8, 8).setVelocity(300, 0);
        steps(world, 40, TICK);
        assertTrue(body.pixelX() > 160, "crossed the platform: " + body.pixelX());

        body.setVelocity(-300, 0);
        steps(world, 40, TICK);
        assertTrue(body.pixelX() < 64, "crossed back: " + body.pixelX());
    }

    @Test
    void notCrossedGoingDownEvenFast() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(100, 0, 8, 12).setVelocity(0, 20_000);
        world.step(TICK);
        assertEquals(68, body.pixelY());
        assertTrue(body.isOnGround());
    }

    @Test
    void dropThroughThenNoLongerOnThePlatform() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(100, 0, 8, 12);
        steps(world, 60, TICK);
        assertEquals(68, body.pixelY());

        assertTrue(body.dropThrough());
        assertTrue(body.isDroppingThrough());
        // The first step after the drop may not move the body by a whole pixel: it stays dropping
        world.step(TICK);
        assertTrue(body.isDroppingThrough());
        assertFalse(body.isOnGround(), "the platform no longer holds it");

        steps(world, 60, TICK);
        assertEquals(148, body.pixelY(), "fell to the floor");
        assertFalse(body.isDroppingThrough(), "the drop ended once the line was left");

        // A new jump through lands on the platform again
        body.setVelocityY(-550);
        steps(world, 120, TICK);
        assertEquals(68, body.pixelY());
    }

    @Test
    void dropThroughWhileRunning() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(70, 0, 8, 12);
        steps(world, 60, TICK);
        assertEquals(68, body.pixelY());

        assertTrue(body.dropThrough());
        for (int i = 0; i < 60; ++i) {
            body.setVelocityX(240);
            world.step(TICK);
            if (body.pixelX() > 150)
                break;
        }
        assertTrue(body.pixelY() > 80, "dropped while running: " + body.pixelY());
    }

    @Test
    void dropThroughNeedsAOneWayCellUnder() {
        ArcadeWorld2D world = world();
        ArcadeBody onFloor = onFloor(world);
        assertFalse(onFloor.dropThrough(), "on a solid cell");
        assertFalse(onFloor.isDroppingThrough());

        ArcadeBody flying = world.createActor(100, 20, 8, 8).setGravityScale(0);
        assertFalse(flying.dropThrough(), "in the air");

        ArcadeBody removed = world.createActor(100, 0, 8, 12);
        steps(world, 60, TICK);
        world.remove(removed);
        assertFalse(removed.dropThrough(), "not in the world");
    }

    @Test
    void dropEndsWhenTheBodyWalksOntoASolidCell() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(4, 5, 2, 1, EArcadeCell.ONE_WAY)
                .fill(6, 5, 4, 1, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid);
        // On the boundary of the one-way and the solid cells, held by the solid one
        ArcadeBody body = world.createActor(92, 68, 8, 12);
        world.step(TICK);
        assertTrue(body.dropThrough());
        world.step(TICK);
        assertTrue(body.isDroppingThrough(), "still above a one-way cell");
        assertEquals(68, body.pixelY(), "held by the solid cell");

        body.setPosition(100, 68);
        world.step(TICK);
        assertFalse(body.isDroppingThrough(), "dropping ended: no one-way cell under it any more");
        body.setPosition(70, 68);
        world.setGravity(0, 1500);
        steps(world, 30, TICK);
        assertEquals(68, body.pixelY(), "the one-way cell holds it again");
    }

    // ---- Events ----

    private static final class Recorder implements IArcadeListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
            events.add("hit " + body.userData() + " " + side + " " + Math.round(speed) + " " + other + " " + column
                    + "," + row);
        }

        @Override
        public void onLand(ArcadeBody body) {
            events.add("land " + body.userData());
        }

        @Override
        public void onLeaveGround(ArcadeBody body) {
            events.add("leave " + body.userData());
        }
    }

    @Test
    void hitThenLandOnceThenLeave() {
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ArcadeWorld2DTest.room()).setListener(recorder);
        ArcadeBody body = world.createActor(20, 140, 8, 8).setVelocity(0, 120).setUserData("a");

        steps(world, 30, TICK);
        assertEquals(List.of("hit a BOTTOM 120 null 1,10", "land a"), recorder.events);

        // Resting and pushed down: no other hit
        recorder.events.clear();
        body.setVelocityY(600);
        steps(world, 30, TICK);
        assertTrue(recorder.events.isEmpty(), recorder.events.toString());

        body.setVelocityY(-120);
        world.step(TICK);
        assertEquals(List.of("leave a"), recorder.events);
    }

    @Test
    void eventsInTheOrderTheyHappened() {
        Recorder recorder = new Recorder();
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(5, 0, 1, 10, EArcadeCell.SOLID)
                .fill(12, 0, 1, 10, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(grid).setListener(recorder);
        // Both arrive against a cell in the first step: b hits the wall on its right as a lands; a moves first
        world.createActor(20, 150, 8, 8).setVelocity(0, 120).setUserData("a");
        world.createActor(70, 20, 8, 8).setVelocity(120, 0).setUserData("b");

        world.step(TICK);
        assertEquals(List.of("hit a BOTTOM 120 null 1,10", "hit b RIGHT 120 null 5,1", "land a"),
                recorder.events);

        // Bounces: each one is a new hit
        recorder.events.clear();
        ArcadeBody ball = world.createActor(130, 100, 8, 8).setVelocity(300, 0).setRestitution(1, 10)
                .setUserData("c");
        steps(world, 60, TICK);
        long hits = recorder.events.stream().filter(e -> e.startsWith("hit c")).count();
        assertTrue(hits >= 3, recorder.events.toString());
        assertEquals(300, Math.abs(ball.velocityX()), "bounces without loss");
    }

    @Test
    void listenerMayRemoveButNotStep() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ArcadeWorld2DTest.room());
        ArcadeBody stone = world.createActor(20, 150, 8, 8).setVelocity(0, 120);
        world.setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                world.remove(body);
            }
        });
        steps(world, 3, TICK);
        assertFalse(stone.isInWorld());

        world.add(stone.setPosition(20, 150).setVelocity(0, 120));
        world.setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                world.step(TICK);
            }
        });
        assertThrows(IllegalStateException.class, () -> steps(world, 3, TICK));
        // The world can still be stepped after
        world.setListener(null);
        world.step(TICK);
    }

    @Test
    void defaultListenerDoesNothing() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGrid(ArcadeWorld2DTest.room()).setListener(new IArcadeListener() {
        });
        world.createActor(20, 140, 8, 8).setVelocity(0, 600);
        steps(world, 10, TICK);
        assertNotNull(world.listener());
    }

    @Test
    void wallSideRequired() {
        ArcadeBody body = new ArcadeWorld2D().createActor(0, 0, 1, 1);
        assertThrows(IllegalArgumentException.class, () -> body.isOnWall(EArcadeSide.TOP));
    }
}
