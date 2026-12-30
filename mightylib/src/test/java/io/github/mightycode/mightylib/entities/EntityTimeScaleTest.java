package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import io.github.mightycode.mightylib.physics.route.Route;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The time of one entity slowed down or stopped: its updates, its scheduler, its body, its route, its hurtbox; the
// others keep the time of their world
@ExtendWith(BareEngineExtension.class)
class EntityTimeScaleTest {
    // Exact in binary
    private static final float TICK = 1f / 64;
    private static final float EPSILON = 1e-4f;

    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private final EntityWorld world = new EntityWorld();

    private static final class Counter extends Entity {
        private int updates;
        private float seconds;

        @Override
        protected void update(float seconds) {
            ++updates;
            this.seconds += seconds;
        }
    }

    private Counter counter() {
        Counter counter = new Counter();
        world.add(counter);
        return counter;
    }

    private Entity withBody(EArcadeRole role, float x, float y) {
        Entity entity = new Entity().setBox(x, y, 8, 8);
        entity.add(new ArcadeBodyComponent(physics, role));
        world.add(entity);
        return entity;
    }

    private static ArcadeBody bodyOf(Entity entity) {
        return entity.component(ArcadeBodyComponent.class).body();
    }

    private void ticks(int count) {
        for (int i = 0; i < count; ++i) {
            physics.step(TICK);
            world.update(TICK);
        }
    }

    @Test
    void theUpdatesAndTheSchedulerOfThisEntityAlone() {
        Counter slow = counter(), other = counter();
        int[] calls = new int[1];
        slow.setTimeScale(0.5f);
        slow.scheduler().after(4 * TICK, () -> ++calls[0]);

        ticks(7);
        assertEquals(0, calls[0]);
        ticks(1);
        assertEquals(1, calls[0], "four ticks of its time: eight of the world");
        assertEquals(8, slow.updates, "still updated at each tick");
        assertEquals(4 * TICK, slow.seconds);
        assertEquals(8 * TICK, other.seconds);
    }

    @Test
    void atZeroNothingOfItIsUpdated() {
        Counter stopped = counter();
        stopped.setTimeScale(0);
        ticks(5);
        assertEquals(0, stopped.updates, "never an update of 0 seconds");
        stopped.setTimeScale(1);
        ticks(1);
        assertEquals(1, stopped.updates);
    }

    @Test
    void itsBodyMovesAtItsPace() {
        Entity slow = withBody(EArcadeRole.ACTOR, 0, 0), other = withBody(EArcadeRole.ACTOR, 0, 100);
        slow.setTimeScale(0.5f);
        bodyOf(slow).setVelocity(64, 0);
        bodyOf(other).setVelocity(64, 0);
        ticks(20);
        assertEquals(20, other.x(), EPSILON);
        assertEquals(10, slow.x(), EPSILON);
        assertEquals(64, bodyOf(slow).velocityX(), "its velocity is the one of its own time");
    }

    // The scale set before the body exists, then the gravity over the time of the body
    @Test
    void aScaleSetBeforeTheWorldReachesTheBody() {
        Entity entity = new Entity().setBox(0, 0, 8, 8).setTimeScale(0.25f);
        entity.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(entity);
        physics.setGravity(0, 640);
        ticks(4);
        assertEquals(0.25f, bodyOf(entity).timeScale());
        assertEquals(10, bodyOf(entity).velocityY(), EPSILON, "one tick of gravity in four");
    }

    @Test
    void stoppedItIsStillCarriedByAPlatform() {
        physics.setGravity(0, 640);
        Entity platform = withBody(EArcadeRole.KINEMATIC, 0, 8);
        Entity rider = withBody(EArcadeRole.ACTOR, 0, 0);
        ticks(3);
        rider.setTimeScale(0);
        bodyOf(rider).setVelocity(300, 0);
        bodyOf(platform).setVelocity(64, 0);
        ticks(10);
        assertEquals(10, platform.x(), EPSILON);
        assertEquals(10, rider.x(), EPSILON, "carried, without its own move");
        assertEquals(300, bodyOf(rider).velocityX(), "kept for its return");
    }

    // Stopped against a wall: its velocity is not a hit, kept too
    @Test
    void stoppedAgainstAWallItKeepsItsVelocity() {
        withBody(EArcadeRole.KINEMATIC, 8, 0);
        Entity stopped = withBody(EArcadeRole.ACTOR, 0, 0);
        stopped.setTimeScale(0);
        bodyOf(stopped).setVelocity(64, 0);
        ticks(3);
        assertEquals(64, bodyOf(stopped).velocityX());
        stopped.setTimeScale(1);
        ticks(1);
        assertEquals(0, bodyOf(stopped).velocityX(), "a hit once its time goes on");
    }

    @Test
    void itsRouteAdvancesAtItsPaceByItsBody() {
        Entity platform = new Entity().setBox(0, 0, 8, 8);
        platform.add(new ArcadeBodyComponent(physics, EArcadeRole.KINEMATIC));
        platform.add(new RouteComponent(Route.of(0, 0, 100, 0)).setAnchor(0, 0).setSpeed(64));
        platform.setTimeScale(0.5f);
        world.add(platform);
        ticks(20);
        assertEquals(10, platform.x(), 1);
    }

    @Test
    void theInvincibilityOfItsHurtboxLastsInItsTime() {
        Entity target = new Entity().setBox(0, 0, 8, 8);
        Hurtbox hurtbox = target.add(new Hurtbox());
        world.add(target);
        world.combat();
        target.setTimeScale(0.5f);
        hurtbox.setInvincible(4 * TICK);
        ticks(7);
        assertTrue(hurtbox.isInvincible());
        ticks(1);
        assertFalse(hurtbox.isInvincible());
    }

    // A sword held by a slowed enemy, a gem on its sword: at the speed of the enemy, times their own
    @Test
    void whatItCarriesFollowsItsTime() {
        Counter holder = counter(), held = new Counter(), gem = counter();
        held.setBox(0, 0, 8, 8);
        ArcadeBodyComponent body = held.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(held);
        held.attachTo(holder, 0, 0);
        gem.attachTo(held, 0, 0);
        gem.setTimeScale(0.5f);
        holder.setTimeScale(0.5f);
        assertEquals(1f, held.timeScale(), "its own is not changed");
        assertEquals(0.5f, held.totalTimeScale());
        assertEquals(0.25f, gem.totalTimeScale());
        assertEquals(0.5f, body.body().timeScale());
        ticks(8);
        assertEquals(4 * TICK, held.seconds);
        assertEquals(2 * TICK, gem.seconds);

        holder.setTimeScale(0);
        ticks(8);
        assertEquals(4 * TICK, held.seconds, "stopped with what holds it");

        held.detach();
        assertEquals(1f, held.totalTimeScale(), "let go: the time of the world again");
        assertEquals(1f, body.body().timeScale());
        assertEquals(0.5f, gem.totalTimeScale());
        ticks(4);
        assertEquals(8 * TICK, held.seconds);
    }

    // Carried without a change of speed, the body keeps the scale the game gave to it alone
    @Test
    void beingCarriedAtTheSameSpeedKeepsTheScaleOfTheBody() {
        Entity held = withBody(EArcadeRole.ACTOR, 0, 0);
        bodyOf(held).setTimeScale(0.25f);
        held.attachTo(counter(), 0, 0);
        assertEquals(0.25f, bodyOf(held).timeScale());
        held.detach();
        assertEquals(0.25f, bodyOf(held).timeScale());
    }

    @Test
    void aScaleIsPositiveOrZero() {
        Entity entity = new Entity();
        assertThrows(IllegalArgumentException.class, () -> entity.setTimeScale(-1));
        assertThrows(IllegalArgumentException.class, () -> entity.setTimeScale(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> entity.setTimeScale(Float.POSITIVE_INFINITY));
        ArcadeBody body = physics.createActor(0, 0, 1, 1);
        assertThrows(IllegalArgumentException.class, () -> body.setTimeScale(-1));
    }
}
