package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.arcade.internal.PhysicsAccess;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The velocity of what carries an actor: read while it is carried, kept by an actor that leaves it for the air
class ArcadeCarrierVelocityTest {
    private static final float GRAVITY = 600;
    // One step of gravity
    private static final float FALL = 10;

    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGravity(0, GRAVITY);
    }

    // An actor of 8 x 12 standing on the body, 10 pixels from its left side
    private static ArcadeBody riderOn(ArcadeWorld2D world, ArcadeBody carrier) {
        return world.createActor(carrier.pixelX() + 10, carrier.pixelY() - 12, 8, 12).setKeepsCarrierVelocity(true);
    }

    private static void assertCarried(float velocityX, float velocityY, ArcadeBody body) {
        assertEquals(velocityX, body.carrierVelocityX(), 1e-2f);
        assertEquals(velocityY, body.carrierVelocityY(), 1e-2f);
    }

    // ---- Read ----

    @Test
    void theVelocityOfTheCarrierIsRead() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(90, 30);
        ArcadeBody rider = riderOn(world, platform);
        assertCarried(0, 0, rider);
        world.step(TICK);
        assertCarried(90, 30, rider);
        assertEquals(0, rider.velocityX(), "its own velocity stays its own");

        platform.setVelocity(0, 0);
        world.step(TICK);
        assertCarried(0, 0, rider);
    }

    @Test
    void theDisplacementsAskedCountButNotATeleport() {
        ArcadeWorld2D world = world().setPixelsPerUnit(16);
        ArcadeBody platform = world.createKinematic(0, 5, 4, 0.5f);
        ArcadeBody rider = world.createActor(1, 4.25f, 0.5f, 0.75f);
        platform.moveTo(0.05f, 5);
        world.step(TICK);
        assertCarried(3, 0, rider);
        platform.moveBy(-0.05f, 0);
        world.step(TICK);
        assertCarried(-3, 0, rider);

        platform.setPosition(0.5f, 5);
        world.step(TICK);
        assertCarried(0, 0, rider);
        platform.moveBy(1, 0);
        world.step(0);
        assertCarried(0, 0, rider);
    }

    @Test
    void whatCarriesTheCarrierIsAdded() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 200, 8).setVelocity(60, 0);
        ArcadeBody crate = world.createActor(20, 84, 16, 16).setPushable(true).setVelocityX(30);
        ArcadeBody rider = world.createActor(24, 72, 8, 12);
        world.step(TICK);
        assertSame(crate, rider.ground());
        assertCarried(60, 0, crate);
        assertCarried(90, 0, rider);

        // The slowed time of the bodies is in it: the speed they really go at
        platform.setTimeScale(0.5f);
        crate.setTimeScale(0.5f);
        world.step(TICK);
        assertCarried(45, 0, rider);
    }

    @Test
    void aPartOfASolidCarriesAtTheVelocityOfTheSolid() {
        ArcadeWorld2D world = world();
        ArcadeBody solid = world.createKinematic(0, 200, 16, 8).setVelocity(60, 0);
        ArcadeBody part = world.createKinematic(0, 100, 64, 8);
        part.attachTo(solid);
        ArcadeBody rider = riderOn(world, part);
        world.step(TICK);
        assertCarried(60, 0, rider);
    }

    @Test
    void aSolidStoppedByAnIncompressibleActorHasNoVelocity() {
        // A wall at x = 160, the actor between it and the platform
        ArcadeWorld2D world = world().setGrid(new ArrayArcadeGrid(20, 12, 16).fill(10, 0, 1, 12, EArcadeCell.SOLID));
        world.createActor(152, 100, 8, 12).setIncompressible(true).setGravityScale(0);
        ArcadeBody platform = world.createKinematic(88, 104, 64, 8).setVelocity(60, 0);
        ArcadeBody rider = riderOn(world, platform);
        world.step(TICK);
        assertEquals(88, platform.pixelX(), "stopped");
        assertCarried(0, 0, rider);
    }

    // ---- Kept ----

    @Test
    void aJumpGoesOnWithThePlatform() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(60, 0);
        ArcadeBody rider = riderOn(world, platform);
        ArcadeBody without = world.createActor(40, 88, 8, 12);
        steps(world, 5, TICK);
        assertEquals(0, rider.velocityX());

        rider.setVelocityY(-200);
        without.setVelocityY(-200);
        world.step(TICK);
        assertFalse(rider.isOnGround());
        assertCarried(60, 0, rider);
        for (int i = 0; i < 20; ++i) {
            world.step(TICK);
            assertEquals(60, rider.velocityX(), 1e-3f, "given once");
            assertCarried(0, 0, rider);
            assertEquals(10, rider.pixelX() - platform.pixelX(), "over the same place of the platform");
        }
        assertEquals(0, without.velocityX());
        assertEquals(46, without.pixelX(), "carried 6 steps, then left behind");
    }

    @Test
    void onlyARisingPlatformChangesTheJump() {
        for (float speed : new float[] {-60, 60}) {
            ArcadeWorld2D world = world();
            ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(0, speed);
            ArcadeBody rider = riderOn(world, platform);
            world.step(TICK);
            rider.setVelocityY(-200);
            steps(world, 2, TICK);
            assertEquals(-200 + 2 * FALL + Math.min(0, speed), rider.velocityY(), 1e-2f, "platform at " + speed);
        }
    }

    @Test
    void theEdgeOfThePlatform() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(60, 0);
        ArcadeBody rider = riderOn(world, platform).setVelocityX(120);
        for (int i = 0; i < 60 && (i == 0 || rider.isOnGround()); ++i)
            world.step(TICK);
        assertFalse(rider.isOnGround(), "walked off");
        world.step(TICK);
        assertEquals(180, rider.velocityX(), 1e-2f);
    }

    @Test
    void steppingOntoTheGroundOrAnotherPlatformGivesNothing() {
        ArcadeWorld2D world = world().setGrid(new ArrayArcadeGrid(40, 12, 16).fill(4, 6, 36, 1, EArcadeCell.SOLID));
        // Its top at the level of the ground, which starts at its right end
        ArcadeBody platform = world.createKinematic(0, 96, 64, 8).setVelocity(30, 0);
        ArcadeBody rider = riderOn(world, platform).setVelocityX(150);
        steps(world, 40, TICK);
        assertTrue(rider.isOnGround());
        assertNull(rider.ground(), "on the cells");
        assertEquals(150, rider.velocityX());

        world = world();
        platform = world.createKinematic(0, 100, 32, 8).setVelocity(-30, 0);
        ArcadeBody next = world.createKinematic(32, 100, 300, 8);
        rider = riderOn(world, platform).setVelocityX(150);
        steps(world, 40, TICK);
        assertSame(next, rider.ground());
        assertEquals(150, rider.velocityX());
    }

    @Test
    void aPlatformThatDisappearsOrIsDroppedThrough() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(60, 0);
        ArcadeBody rider = riderOn(world, platform);
        steps(world, 3, TICK);
        world.remove(platform);
        world.step(TICK);
        assertEquals(60, rider.velocityX(), 1e-2f);

        platform = world.createKinematic(0, 300, 64, 8).setOneWay(true).setVelocity(60, 0);
        ArcadeBody dropped = riderOn(world, platform);
        steps(world, 3, TICK);
        assertTrue(dropped.dropThrough());
        world.step(TICK);
        assertEquals(60, dropped.velocityX(), 1e-2f);
        assertEquals(FALL, dropped.velocityY(), 1e-2f);
    }

    @Test
    void anActorDetachedInTheAir() {
        ArcadeWorld2D world = world();
        ArcadeBody grating = world.createKinematic(0, 100, 64, 64).setCategories(0).setVelocity(60, 0);
        ArcadeBody climber = world.createActor(20, 120, 8, 12).setKeepsCarrierVelocity(true).setGravityScale(0)
                .attachTo(grating);
        steps(world, 3, TICK);
        assertCarried(60, 0, climber);
        assertEquals(0, climber.velocityX());

        // Whatever the order of the end of the attachment and of the velocity of the jump
        climber.detach().setGravityScale(1).setVelocity(20, -200);
        world.step(TICK);
        assertEquals(80, climber.velocityX(), 1e-2f);
        assertEquals(-200 + FALL, climber.velocityY(), 1e-2f);
    }

    @Test
    void aTeleportForgetsTheCarrier() {
        ArcadeWorld2D world = world();
        ArcadeBody platform = world.createKinematic(0, 100, 64, 8).setVelocity(60, 0);
        ArcadeBody rider = riderOn(world, platform);
        steps(world, 3, TICK);
        rider.setPosition(500, 0);
        assertCarried(0, 0, rider);
        world.step(TICK);
        assertEquals(0, rider.velocityX());

        rider.setPosition(platform.x() + 10, platform.y() - 12);
        steps(world, 2, TICK);
        assertCarried(60, 0, rider);
        world.remove(rider);
        assertCarried(0, 0, rider);
    }

    @Test
    void settings() {
        ArcadeWorld2D world = world();
        ArcadeBody body = world.createActor(0, 0, 8, 8);
        assertFalse(body.keepsCarrierVelocity());
        assertTrue(body.setKeepsCarrierVelocity(true).keepsCarrierVelocity());
        assertThrows(IllegalStateException.class, () -> world.createKinematic(0, 0, 1, 1).setKeepsCarrierVelocity(true));

        JSONObject described = PhysicsAccess.arcadeWorld().describeBodies(world).getJSONObject(0);
        assertTrue(described.getBoolean("keepsCarrierVelocity"));
        assertEquals(2, described.getJSONArray("carrierVelocity").length());
    }
}
