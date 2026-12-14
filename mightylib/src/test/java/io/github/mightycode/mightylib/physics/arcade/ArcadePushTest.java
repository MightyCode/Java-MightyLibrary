package io.github.mightycode.mightylib.physics.arcade;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

class ArcadePushTest {
    // A room with a floor on the row 10 (top at y = 160), a wall on the column 15 (x from 240 to 256)
    private static ArcadeWorld2D world() {
        ArrayArcadeGrid grid = ArcadeWorld2DTest.room().fill(15, 0, 1, 10, EArcadeCell.SOLID);
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
    }

    // A crate of 16 x 16 on the floor
    private static ArcadeBody crate(ArcadeWorld2D world, int x) {
        return world.createActor(x, 144, 16, 16).setPushable(true);
    }

    // A player of 8 x 12 on the floor running at 4 pixels per tick
    private static ArcadeBody player(ArcadeWorld2D world, int x, float velocityX) {
        return world.createActor(x, 148, 8, 12).setVelocityX(velocityX);
    }

    @Test
    void pushableIsSolid() {
        ArcadeBody body = new ArcadeWorld2D().createActor(0, 0, 1, 1);
        assertFalse(body.isPushable());
        body.setPushable(true);
        assertTrue(body.isPushable());
        assertTrue(body.inCategories(SOLID_BIT), "a pushable body is solid");
        body.setPushable(false);
        assertTrue(body.inCategories(SOLID_BIT | ACTOR_BIT), "still solid and an actor");
    }

    @Test
    void pushedCrateStaysAgainstThePusher() {
        // Both orders of the world: the crate stepped before or after the pusher
        for (boolean crateFirst : new boolean[]{true, false}) {
            ArcadeWorld2D world = world();
            ArcadeBody crate = crateFirst ? crate(world, 80) : null;
            ArcadeBody player = player(world, 40, 240);
            if (crate == null)
                crate = crate(world, 80);

            int previous = crate.pixelX();
            boolean touched = false;
            for (int i = 0; i < 60; ++i) {
                world.step(TICK);
                if (crate.pixelX() + 16 < 240)
                    assertEquals(240, player.velocityX(), "the pusher is not stopped while the crate moves");
                int gap = crate.pixelX() - (player.pixelX() + 8);
                if (gap == 0)
                    touched = true;
                if (touched) {
                    assertEquals(0, gap, "no gap at the tick " + i + " (crate first: " + crateFirst + ")");
                    assertTrue(crate.pixelX() >= previous, "never back by a pixel, tick " + i);
                }
                previous = crate.pixelX();
                if (crate.pixelX() + 16 >= 240)
                    break;
            }

            assertTrue(touched);
            assertEquals(240, crate.pixelX() + 16, "pushed to the wall");
            assertEquals(144, crate.pixelY(), "stays on the floor");
            assertEquals(0, crate.velocityX(), "pushed, not thrown");
            assertEquals(0, player.velocityX(), "stopped once the crate is against the wall");
            world.step(TICK);
            assertTrue(player.isOnWall(EArcadeSide.RIGHT));
            assertTrue(crate.isOnWall(EArcadeSide.RIGHT));
        }
    }

    @Test
    void chainPushedAllOrNothing() {
        ArcadeWorld2D world = world();
        ArcadeBody player = player(world, 60, 240);
        ArcadeBody first = crate(world, 68);
        ArcadeBody second = crate(world, 84);
        for (int i = 0; i < 40; ++i) {
            world.step(TICK);
            assertEquals(player.pixelX() + 8, first.pixelX(), "first crate against the pusher, tick " + i);
            assertEquals(first.pixelX() + 16, second.pixelX(), "second crate against the first, tick " + i);
        }
        assertEquals(240, second.pixelX() + 16, "the chain stopped by the wall");
    }

    @Test
    void chainBlockedByAWallDoesNotMove() {
        List<String> hits = new ArrayList<>();
        ArcadeWorld2D world = world().setListener(new IArcadeListener() {
            @Override
            public void onHit(ArcadeBody body, EArcadeSide side, float speed, ArcadeBody other, int column, int row) {
                if (side == EArcadeSide.RIGHT)
                    hits.add(body.name() + " " + (other == null ? "cell" : other.name()));
            }
        });
        ArcadeBody first = crate(world, 208).setName("first");
        ArcadeBody second = crate(world, 224).setName("second");
        ArcadeBody player = player(world, 200, 240).setName("player");
        steps(world, 10, TICK);

        assertEquals(208, first.pixelX());
        assertEquals(224, second.pixelX());
        assertEquals(200, player.pixelX());
        assertEquals(0, player.velocityX());
        assertEquals(List.of("player first"), hits, "the pusher hit the first crate");
    }

    @Test
    void crateNotPushedByANonPushableBlocker() {
        ArcadeWorld2D world = world();
        ArcadeBody crate = crate(world, 100);
        ArcadeBody statue = world.createActor(116, 144, 16, 16).setCategories(ACTOR_BIT | SOLID_BIT);
        ArcadeBody player = player(world, 92, 240);
        steps(world, 10, TICK);
        assertEquals(100, crate.pixelX(), "the statue blocks the crate");
        assertEquals(116, statue.pixelX());
        assertEquals(92, player.pixelX());
    }

    @Test
    void notPushedVertically() {
        ArcadeWorld2D world = world();
        ArcadeBody crate = crate(world, 100).setGravityScale(0).setPosition(100, 100);
        // Lands on it
        ArcadeBody falling = world.createActor(104, 40, 8, 12);
        steps(world, 60, TICK);
        assertEquals(88, falling.pixelY(), "stands on the crate");
        assertSame(crate, falling.ground());
        assertEquals(100, crate.pixelY(), "not pushed down");

        // Jumps into it from below
        ArcadeBody jumping = world.createActor(104, 148, 8, 12).setVelocityY(-600);
        steps(world, 5, TICK);
        assertEquals(100, crate.pixelY(), "not pushed up");
        assertTrue(jumping.pixelY() >= 116);
    }

    @Test
    void stackPushedFromTheBottomFollows() {
        ArcadeWorld2D world = world();
        ArcadeBody bottom = crate(world, 100);
        ArcadeBody top = crate(world, 100).setPosition(100, 128);
        ArcadeBody player = player(world, 80, 240);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(bottom.pixelX(), top.pixelX(), "the top crate rides the bottom one, tick " + i);
            assertEquals(128, top.pixelY());
        }
        assertEquals(player.pixelX() + 8, bottom.pixelX());
        assertTrue(bottom.pixelX() > 120);
    }

    @Test
    void topCratePushedAloneFallsFromTheEdge() {
        ArcadeWorld2D world = world();
        ArcadeBody bottom = crate(world, 100);
        ArcadeBody top = crate(world, 100).setPosition(100, 128);
        // A flying pusher at the height of the top crate
        ArcadeBody player = world.createActor(84, 130, 8, 12).setGravityScale(0).setVelocityX(240);
        steps(world, 30, TICK);

        assertEquals(100, bottom.pixelX(), "the bottom crate stays");
        assertEquals(144, top.pixelY(), "the top crate fell to the floor");
        assertTrue(top.pixelX() >= 116, "next to the bottom one");
        assertNull(top.ground());
        assertTrue(player.pixelX() > 100);
    }

    @Test
    void riderOfAPushedCrateCarried() {
        ArcadeWorld2D world = world();
        ArcadeBody crate = crate(world, 100);
        ArcadeBody rider = world.createActor(104, 132, 8, 12);
        player(world, 92, 120);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(crate.pixelX() + 4, rider.pixelX(), "carried, tick " + i);
            assertEquals(144, rider.pixelY() + 12);
        }
    }

    @Test
    void crateOnAPlatformPushedByAnActor() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(20, 120, 160, 8).setVelocity(60, 0);
        ArcadeBody crate = world.createActor(100, 104, 16, 16).setPushable(true);
        ArcadeBody player = world.createActor(80, 108, 8, 12);
        steps(world, 2, TICK);
        player.setVelocityX(120);

        boolean touched = false;
        for (int i = 0; i < 30; ++i) {
            world.step(TICK);
            int gap = crate.pixelX() - (player.pixelX() + 8);
            touched |= gap == 0;
            if (touched)
                assertEquals(0, gap, "no gap, tick " + i);
            assertEquals(platform.pixelY(), crate.pixelY() + 16, "the crate stays on the platform");
            assertEquals(platform.pixelY(), player.pixelY() + 12, "the player stays on the platform");
        }
        assertTrue(touched);
    }

    @Test
    void kinematicPushesAChainOfCrates() {
        ArcadeWorld2D world = world();
        ArcadeBody press = world.createKinematic(20, 112, 16, 48).setVelocity(240, 0);
        ArcadeBody first = crate(world, 60);
        ArcadeBody second = crate(world, 76);
        steps(world, 20, TICK);
        assertEquals(press.pixelX() + 16, first.pixelX());
        assertEquals(first.pixelX() + 16, second.pixelX());
    }
}
