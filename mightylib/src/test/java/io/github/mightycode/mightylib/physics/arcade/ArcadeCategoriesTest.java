package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.physics.CollisionCategories;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.physics.CollisionCategories.ACTOR_BIT;
import static io.github.mightycode.mightylib.physics.CollisionCategories.SOLID_BIT;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

// The directed filter of the bodies: B blocks, carries and pushes an actor when the actor's mask has a category of B
class ArcadeCategoriesTest {
    private static final CollisionCategories CATEGORIES = CollisionCategories.builder().add("player").add("enemy")
            .build();
    private static final int PLAYER = CATEGORIES.bit("player");
    private static final int ENEMY = CATEGORIES.bit("enemy");

    // The room of ArcadeWorld2DTest: floor top at y = 160, no wall
    private static ArcadeWorld2D world() {
        return new ArcadeWorld2D().setGravity(0, 1500).setGrid(ArcadeWorld2DTest.room())
                .setCollisionCategories(CATEGORIES);
    }

    // An actor of 8 x 12 on the floor at x running at 4 pixels per tick
    private static ArcadeBody walker(ArcadeWorld2D world, int x, float velocityX) {
        return world.createActor(x, 148, 8, 12).setVelocityX(velocityX);
    }

    @Test
    void defaults() {
        ArcadeWorld2D world = world();
        ArcadeBody actor = world.createActor(0, 0, 1, 1);
        ArcadeBody solid = world.createKinematic(0, 0, 1, 1);
        assertEquals(ACTOR_BIT, actor.categories());
        assertEquals(SOLID_BIT, actor.mask());
        assertEquals(SOLID_BIT, solid.categories());
        assertTrue(solid.inCategories(SOLID_BIT));
        assertFalse(actor.inCategories(SOLID_BIT | ACTOR_BIT));
        assertSame(CATEGORIES, world.collisionCategories());
        assertSame(CollisionCategories.DEFAULT, new ArcadeWorld2D().collisionCategories());
    }

    @Test
    void theCategoriesAreSetBeforeTheFirstBody() {
        ArcadeWorld2D world = new ArcadeWorld2D();
        world.createActor(0, 0, 1, 1);
        assertThrows(IllegalStateException.class, () -> world.setCollisionCategories(CATEGORIES));
    }

    @Test
    void moveIsRefusedDuringTheStepOfTheWorld() {
        Throwable[] refused = new Throwable[1];
        ArcadeBody[] actor = new ArcadeBody[1];
        ArcadeWorld2D world = world().setListener(new IArcadeListener() {
            @Override
            public void onLand(ArcadeBody body) {
                try {
                    actor[0].move(1, 0);
                } catch (IllegalStateException e) {
                    refused[0] = e;
                }
            }
        });
        actor[0] = world.createActor(50, 100, 8, 12);
        steps(world, 60, TICK);
        assertNotNull(refused[0], "the actor landed, its listener asked a move");
        assertDoesNotThrow(() -> actor[0].move(1, 0), "allowed between the steps");
    }

    @Test
    void actorsCrossOneAnotherByDefault() {
        ArcadeWorld2D world = world();
        ArcadeBody runner = walker(world, 40, 240);
        ArcadeBody standing = walker(world, 80, 0);
        steps(world, 30, TICK);
        assertTrue(runner.pixelX() > standing.pixelX() + 8, "crossed: " + runner.pixelX());
        assertEquals(40 + 30 * 4, runner.pixelX());
    }

    @Test
    void anEnemyBlocksThePlayerThroughItsMask() {
        ArcadeWorld2D world = world();
        ArcadeBody player = walker(world, 40, 240).setCategories(PLAYER).setMask(SOLID_BIT | ENEMY);
        ArcadeBody enemy = walker(world, 80, 0).setCategories(ENEMY);
        steps(world, 30, TICK);
        assertEquals(80, player.pixelX() + 8, "stopped against the enemy");
        assertEquals(80, enemy.pixelX(), "not pushed: not pushable");
        assertTrue(player.isTouching(EArcadeSide.RIGHT));

        // Directed: the enemy, whose mask ignores the player, walks through it
        player.setVelocityX(0);
        enemy.setVelocityX(-240);
        steps(world, 30, TICK);
        assertTrue(enemy.pixelX() + 8 < player.pixelX(), "the enemy crossed the player: " + enemy.pixelX());

        // Changed while playing: the player no longer sees the enemies
        ArcadeWorld2D other = world();
        ArcadeBody runner = walker(other, 40, 240).setMask(SOLID_BIT | ENEMY);
        walker(other, 80, 0).setCategories(ENEMY);
        steps(other, 5, TICK);
        runner.setMask(SOLID_BIT);
        steps(other, 25, TICK);
        assertTrue(runner.pixelX() > 88, "crossed once its mask changed: " + runner.pixelX());
    }

    @Test
    void aGhostCrossesTheSolidsItsMaskIgnores() {
        ArcadeWorld2D world = world();
        ArcadeBody wall = world.createKinematic(80, 100, 16, 60);
        ArcadeBody ghost = walker(world, 40, 240).setMask(0);
        ArcadeBody player = walker(world, 40, 240);
        steps(world, 30, TICK);
        assertEquals(80, player.pixelX() + 8, "the player stops at the wall");
        assertTrue(ghost.pixelX() > wall.pixelX() + 16, "the ghost crossed it: " + ghost.pixelX());
        assertEquals(148, ghost.pixelY(), "the floor of the grid still holds it");
    }

    @Test
    void aSolidCrateIsPushedAndCarries() {
        ArcadeWorld2D world = world();
        ArcadeBody crate = world.createActor(80, 144, 16, 16).setPushable(true);
        assertTrue(crate.inCategories(SOLID_BIT | ACTOR_BIT));
        ArcadeBody pusher = walker(world, 40, 240);
        ArcadeBody rider = world.createActor(84, 132, 8, 12);
        steps(world, 20, TICK);
        assertEquals(crate.pixelX(), pusher.pixelX() + 8, "the crate is pushed, against the pusher");
        assertTrue(crate.pixelX() > 80);
        assertEquals(132, rider.pixelY(), "the rider stands on the crate");
        assertSame(crate, rider.ground());

        // A crate of no category is crossed and carries nobody
        ArcadeWorld2D other = world();
        ArcadeBody phantom = other.createActor(80, 144, 16, 16).setPushable(true).setCategories(0);
        ArcadeBody walker = walker(other, 40, 240);
        steps(other, 20, TICK);
        assertEquals(80, phantom.pixelX(), "not pushed");
        assertTrue(walker.pixelX() > 96, "crossed: " + walker.pixelX());
    }

    @Test
    void aPlatformDoesNotCarryAnActorWhoseMaskIgnoresIt() {
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setCollisionCategories(CATEGORIES);
        ArcadeBody platform = world.createKinematic(40, 100, 48, 8).setVelocityX(60);
        ArcadeBody rider = world.createActor(60, 88, 8, 12);
        ArcadeBody ghost = world.createActor(70, 88, 8, 12).setMask(ENEMY);
        steps(world, 2, TICK);
        assertSame(platform, rider.ground());
        assertEquals(88, rider.pixelY());
        assertTrue(ghost.pixelY() > 88, "falls through: " + ghost.pixelY());
        steps(world, 30, TICK);
        assertEquals(60 + 32 * 1, rider.pixelX(), "carried by the platform");
        assertEquals(70, ghost.pixelX(), "not carried");

        // A one-way platform too
        ArcadeWorld2D oneWay = new ArcadeWorld2D().setGravity(0, 1500);
        oneWay.createKinematic(40, 100, 48, 8).setOneWay(true);
        ArcadeBody stands = oneWay.createActor(60, 88, 8, 12);
        ArcadeBody falls = oneWay.createActor(70, 88, 8, 12).setMask(0);
        steps(oneWay, 10, TICK);
        assertEquals(88, stands.pixelY());
        assertTrue(falls.pixelY() > 100, "falls through: " + falls.pixelY());
    }

    @Test
    void theMaskOfAKinematicSolidHasNoEffect() {
        ArcadeWorld2D world = world();
        ArcadeBody door = world.createKinematic(80, 100, 16, 60).setMask(0);
        ArcadeBody player = walker(world, 40, 240);
        steps(world, 30, TICK);
        assertEquals(80, player.pixelX() + 8);
        assertEquals(80, door.pixelX());
    }
}
