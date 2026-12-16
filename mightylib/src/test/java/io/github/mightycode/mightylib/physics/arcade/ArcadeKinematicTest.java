package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

class ArcadeKinematicTest {
    // A room with a floor on the row 10 (top at y = 160) and a gravity of 1500 pixels per second squared
    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(ArcadeWorld2DTest.room());
    }

    // An actor of 8 x 12 standing on the body, 10 pixels from its left side
    private static ArcadeBody riderOn(ArcadeWorld2D world, ArcadeBody carrier) {
        return riderOn(world, carrier, 10);
    }

    private static ArcadeBody riderOn(ArcadeWorld2D world, ArcadeBody carrier, int offsetX) {
        return world.createActor(carrier.pixelX() + offsetX, carrier.pixelY() - 12, 8, 12);
    }

    private static void assertRides(ArcadeBody rider, ArcadeBody carrier, int offsetX, String when) {
        assertEquals(carrier.pixelY(), rider.pixelY() + rider.pixelHeight(), "no gap under the rider " + when);
        assertEquals(offsetX, rider.pixelX() - carrier.pixelX(), "carried horizontally " + when);
    }

    private static final class Recorder implements IArcadeListener {
        final List<String> events = new ArrayList<>();

        @Override
        public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
            events.add("hit " + body.name() + " " + side + " " + (other == null ? column + "," + row : other.name()));
        }

        @Override
        public void onCrush(ArcadeBody body, ArcadeBody solid) {
            events.add("crush " + body.name() + " " + solid.name());
        }
    }

    // ---- Kinematic solids ----

    @Test
    void createdWithoutGravityAndBlocking() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 100, 48, 8);
        assertEquals(EArcadeRole.KINEMATIC, platform.role());
        assertEquals(0, platform.gravityScale());
        assertEquals(SOLID_BIT, platform.categories());
        assertEquals(SOLID_BIT, platform.mask());
        assertEquals(ACTOR_BIT, world.createActor(0, 0, 1, 1).categories());
        assertEquals(SOLID_BIT, world.createActor(0, 0, 1, 1).mask());

        steps(world, 30, TICK);
        assertEquals(100, platform.pixelY(), "no gravity");
        assertFalse(platform.isOnGround(), "no contacts for a solid");
    }

    @Test
    void movedByItsVelocityThroughTheGrid() {
        ArcadeWorld2D world = world();
        ArcadeBody door = world.createKinematic(40, 120, 16, 32).setVelocity(0, 120);
        steps(world, 30, TICK);
        assertEquals(180, door.pixelY(), "2 pixels per tick, through the floor");
    }

    @Test
    void moveByAndMoveTo() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        ArcadeBody platform = world.createKinematic(2, 3, 3, 0.5f);
        platform.moveBy(1, 0).moveBy(0.5f, -1);
        assertEquals(32, platform.pixelX(), "moved only by the step");
        world.step(TICK);
        assertEquals(56, platform.pixelX());
        assertEquals(32, platform.pixelY());

        platform.moveBy(5, 5).moveTo(10.25f, 4);
        world.step(TICK);
        assertEquals(164, platform.pixelX(), "moveTo replaces the displacements asked before");
        assertEquals(64, platform.pixelY());
        assertEquals(10.25f, platform.x(), 1e-5f);

        world.step(TICK);
        assertEquals(164, platform.pixelX(), "a displacement lasts one step");

        ArcadeBody actor = world.createActor(0, 0, 1, 1);
        assertThrows(IllegalStateException.class, () -> actor.moveBy(1, 0));
        assertThrows(IllegalStateException.class, () -> actor.moveTo(1, 0));
    }

    @Test
    void actorLandsOnASolidAndKnowsItsGround() {
        Recorder recorder = new Recorder();
        ArcadeWorld2D world = world().setListener(recorder);
        ArcadeBody platform = world.createKinematic(40, 100, 48, 8).setName("platform");
        ArcadeBody body = world.createActor(50, 40, 8, 12).setName("body");
        steps(world, 60, TICK);

        assertEquals(88, body.pixelY());
        assertTrue(body.isOnGround());
        assertSame(platform, body.ground());
        assertEquals(0, body.velocityY(), "stopped on it");
        assertEquals(List.of("hit body BOTTOM platform"), recorder.events);

        // Walks off: falls to the floor, a cell
        body.setVelocityX(240);
        steps(world, 60, TICK);
        assertEquals(148, body.pixelY());
        assertNull(body.ground(), "on a cell of the grid");
    }

    // ---- Riders ----

    @Test
    void riderCarriedHorizontally() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(240, 0);
        ArcadeBody rider = riderOn(world, platform);
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            assertRides(rider, platform, 10, "at the tick " + i);
        }
        assertEquals(160, platform.pixelX(), "4 pixels per tick");

        platform.setVelocity(-90, 0);
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            assertRides(rider, platform, 10, "going back, tick " + i);
        }
    }

    @Test
    void riderCarriedUpAndDown() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(0, -120);
        ArcadeBody rider = riderOn(world, platform);
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            assertRides(rider, platform, 10, "going up, tick " + i);
            assertTrue(rider.isOnGround());
        }
        assertEquals(60, platform.pixelY());

        platform.setVelocity(0, 90);
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            assertRides(rider, platform, 10, "going down, tick " + i);
            assertTrue(rider.isOnGround());
        }
    }

    @Test
    void riderStaysOnAPlatformThatGoesDownFasterThanGravity() {
        ArcadeWorld2D world = world();
        // 10 pixels per tick at once: a free fall needs 24 ticks to reach that speed
        ArcadeBody platform = world.createKinematic(40, 20, 48, 8).setVelocity(0, 600);
        ArcadeBody rider = riderOn(world, platform);
        for (int i = 0; i < 12; ++i) {
            world.step(TICK);
            assertRides(rider, platform, 10, "tick " + i);
        }
    }

    @Test
    void riderJumpsOff() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(120, 0);
        ArcadeBody rider = riderOn(world, platform);
        steps(world, 5, TICK);
        rider.setVelocityY(-300);
        world.step(TICK);
        assertTrue(rider.pixelY() + rider.pixelHeight() < platform.pixelY(), "left the platform");
        int x = rider.pixelX();
        world.step(TICK);
        assertEquals(x, rider.pixelX(), "no longer carried");
    }

    @Test
    void stackOfThreeOnAPlatform() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(180, 0);
        ArcadeBody bottom = riderOn(world, platform).setCategories(ACTOR_BIT | SOLID_BIT);
        ArcadeBody middle = riderOn(world, bottom, 0).setCategories(ACTOR_BIT | SOLID_BIT);
        ArcadeBody top = riderOn(world, middle, 0);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertRides(bottom, platform, 10, "bottom, tick " + i);
            assertRides(middle, bottom, 0, "middle, tick " + i);
            assertRides(top, middle, 0, "top, tick " + i);
        }
        assertSame(bottom, middle.ground());

        for (float velocityY : new float[]{-120, 120}) {
            platform.setVelocity(0, velocityY);
            for (int i = 0; i < 20; ++i) {
                world.step(TICK);
                assertRides(bottom, platform, 10, velocityY + ", bottom, tick " + i);
                assertRides(middle, bottom, 0, velocityY + ", middle, tick " + i);
                assertRides(top, middle, 0, velocityY + ", top, tick " + i);
            }
        }
    }

    @Test
    void stackCarriedUpUnderACeilingIsCrushed() {
        Recorder recorder = new Recorder();
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(0, 3, 20, 1, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid).setListener(recorder);
        // Ceiling bottom at y = 64: the top of the stack reaches it 32 pixels higher
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(0, -120).setName("platform");
        ArcadeBody bottom = riderOn(world, platform).setCategories(ACTOR_BIT | SOLID_BIT).setName("bottom");
        ArcadeBody top = riderOn(world, bottom, 0).setName("top");
        int ticks = 0;
        while (!recorder.events.contains("crush bottom platform") && ticks < 30) {
            world.step(TICK);
            ++ticks;
        }

        assertEquals(17, ticks, "crushed once the top reached the ceiling");
        assertEquals(64, top.pixelY(), "held by the ceiling");
        assertEquals(120 - 34, platform.pixelY(), "went on through the bottom actor");
        assertEquals(1, recorder.events.stream().filter(e -> e.startsWith("crush")).count(), "crushed once");
        steps(world, 3, TICK);
        assertEquals(120 - 40, platform.pixelY());
        assertEquals(1, recorder.events.stream().filter(e -> e.startsWith("crush")).count(), "crushed once");
    }

    @Test
    void ridersOfTwoPlatformsThatCross() {
        ArcadeWorld2D world = world();
        ArcadeBody right = world.createKinematic(20, 120, 48, 8).setVelocity(120, 0);
        ArcadeBody left = world.createKinematic(200, 120, 48, 8).setVelocity(-120, 0);
        ArcadeBody riderOfRight = riderOn(world, right);
        ArcadeBody riderOfLeft = riderOn(world, left);
        for (int i = 0; i < 120; ++i) {
            world.step(TICK);
            assertRides(riderOfRight, right, 10, "rider of the platform going right, tick " + i);
            assertRides(riderOfLeft, left, 10, "rider of the platform going left, tick " + i);
        }
        assertTrue(right.pixelX() > left.pixelX() + 48, "crossed each other");
    }

    // ---- Pushes and crushes ----

    @Test
    void actorPushedFromTheSide() {
        ArcadeWorld2D world = world();
        ArcadeBody wall = world.createKinematic(20, 112, 16, 48).setVelocity(240, 0);
        ArcadeBody body = world.createActor(60, 148, 8, 12);
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            if (wall.pixelX() + 16 > 60)
                assertEquals(wall.pixelX() + 16, body.pixelX(), "pushed, no gap, tick " + i);
        }
        assertTrue(body.isOnWall(EArcadeSide.LEFT));
        assertEquals(0, body.velocityX(), "pushed, not thrown");
    }

    @Test
    void solidPushesABlockingActorThatPushesAnother() {
        ArcadeWorld2D world = world();
        ArcadeBody wall = world.createKinematic(20, 112, 16, 48).setVelocity(240, 0);
        ArcadeBody first = world.createActor(40, 148, 8, 12);
        ArcadeBody second = world.createActor(48, 148, 8, 12).setCategories(ACTOR_BIT | SOLID_BIT);
        ArcadeBody ghost = world.createActor(80, 148, 8, 12);
        steps(world, 10, TICK);
        assertEquals(wall.pixelX() + 16, first.pixelX());
        assertEquals(first.pixelX() + 8, second.pixelX(), "the blocking actor pushed by the pushed one");
        assertEquals(80, ghost.pixelX(), "crossed: it blocks no actor");
    }

    @Test
    void crushedAgainstAWall() {
        Recorder recorder = new Recorder();
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(10, 0, 1, 10, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid).setListener(recorder);
        ArcadeBody press = world.createKinematic(20, 112, 16, 48).setVelocity(240, 0).setName("press");
        ArcadeBody body = world.createActor(140, 148, 8, 12).setName("body");
        steps(world, 40, TICK);

        assertEquals(152, body.pixelX(), "against the wall");
        assertEquals(List.of("hit body BOTTOM 8,10", "crush body press"), recorder.events);
        assertTrue(press.pixelX() > 160, "went on through the body and the wall");

        // The body that overlapped it is free once apart, and moves again
        press.setVelocity(0, 0);
        body.setVelocityX(-240);
        steps(world, 10, TICK);
        assertTrue(body.pixelX() < 152, "moves out of the solid");
    }

    @Test
    void incompressibleActorStopsTheSolid() {
        Recorder recorder = new Recorder();
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(10, 0, 1, 10, EArcadeCell.SOLID);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid).setListener(recorder);
        ArcadeBody press = world.createKinematic(20, 112, 16, 48).setVelocity(240, 0).setName("press");
        ArcadeBody body = world.createActor(140, 148, 8, 12).setName("body").setIncompressible(true);
        assertTrue(body.isIncompressible());
        steps(world, 40, TICK);

        assertEquals(152, body.pixelX(), "against the wall");
        assertEquals(136, press.pixelX(), "stopped against the body");
        assertEquals(0, press.remainderX(), "the rest of its moves dropped");
        assertFalse(recorder.events.stream().anyMatch(e -> e.startsWith("crush")), recorder.events.toString());

        // Once the body is gone, the solid goes on
        world.remove(body);
        world.step(TICK);
        assertEquals(140, press.pixelX());
    }

    @Test
    void removedCarrierForgotten() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(40, 120, 48, 8).setVelocity(120, 0);
        ArcadeBody rider = riderOn(world, platform);
        steps(world, 5, TICK);
        world.remove(platform);
        steps(world, 60, TICK);
        assertEquals(148, rider.pixelY(), "fell to the floor");
        assertNull(rider.ground());
    }
}
