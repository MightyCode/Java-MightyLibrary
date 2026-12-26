package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.utils.ManualClock;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.entities.combat.EntityCombatTest.TICK;
import static org.junit.jupiter.api.Assertions.*;

// The times of a hurtbox: invincibility and knockback counted in the time of its world, only while its entity is
// active; nothing in a pause; a disabled box is not hit
class HurtboxTest {
    private final EntityWorld world = new EntityWorld();

    private Fighter spikes() {
        Fighter spikes = new Fighter("spikes", null);
        spikes.setBox(0, 0, 8, 8);
        spikes.add(new Hitbox(8, 0, 8, 8)).setRepeat(true).setKnockback(0, 0, 1);
        return spikes;
    }

    private Fighter target() {
        Fighter target = new Fighter("target", null);
        target.setBox(10, 0, 8, 8);
        target.add(new Hurtbox()).setInvincibleTime(0.5f);
        return target;
    }

    @Test
    void theInvincibilityCountsDownAndCanBeSetByTheGame() {
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class);
        world.add(target);
        assertFalse(hurtbox.isInvincible());

        hurtbox.setInvincible(1);
        assertTrue(hurtbox.isInvincible());
        world.update(TICK);
        assertEquals(0.75f, hurtbox.invincibleRemaining());
        hurtbox.setInvincible(0);
        assertFalse(hurtbox.isInvincible(), "0 ends it");

        assertThrows(IllegalArgumentException.class, () -> hurtbox.setInvincible(-1));
        assertThrows(IllegalArgumentException.class, () -> hurtbox.setInvincibleTime(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> hurtbox.setKnockbackScale(-0.5f));
    }

    @Test
    void aHitNeverShortensALongerInvincibility() {
        Fighter spikes = spikes();
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class);
        world.add(spikes);
        world.add(target);
        world.combat().setFilter(HitFilters.CATEGORIES);
        hurtbox.setInvincible(2);

        world.update(TICK);
        assertEquals(1, target.received, "the filter without invincibility lets it through");
        assertEquals(1.75f, hurtbox.invincibleRemaining());
    }

    @Test
    void nothingCountsDownInAPause() {
        ManualClock clock = new ManualClock();
        world.setClock(clock);
        Fighter spikes = spikes();
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class);
        world.add(spikes);
        world.add(target);

        clock.tick(TICK);
        world.update();
        assertEquals(1, target.received);
        assertEquals(0.5f, hurtbox.invincibleRemaining());
        assertEquals(1, hurtbox.knockbackRemaining());

        // Paused (a freeze takes the same path: the clock does not move): no hit, nothing counted down
        clock.setPaused(true);
        for (int i = 0; i < 10; ++i) {
            clock.tick(TICK);
            world.update();
        }
        assertEquals(1, target.received);
        assertEquals(0.5f, hurtbox.invincibleRemaining());
        assertEquals(1, hurtbox.knockbackRemaining());

        clock.setPaused(false);
        clock.tick(TICK);
        world.update();
        assertEquals(0.25f, hurtbox.invincibleRemaining());
        assertEquals(0.75f, hurtbox.knockbackRemaining());
    }

    @Test
    void theTimesStopOutOfTheActiveArea() {
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class);
        world.add(target);
        hurtbox.setInvincible(1);
        world.setActiveArea(100, 100, 10, 10);
        world.update(TICK);
        assertEquals(1, hurtbox.invincibleRemaining());

        world.clearActiveArea();
        world.update(TICK);
        assertEquals(0.75f, hurtbox.invincibleRemaining());
    }

    @Test
    void aDisabledBoxIsNotHitNorCounted() {
        Fighter attacker = new Fighter("attacker", null);
        attacker.setBox(0, 0, 8, 8);
        Hitbox hitbox = attacker.add(new Hitbox(8, 0, 8, 8));
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class).setEnabled(false);
        world.add(attacker);
        world.add(target);

        world.update(TICK);
        assertEquals(0, target.received);
        assertFalse(hitbox.hasTouched(target));

        // Enabled again in the same activation: hit then
        hurtbox.setEnabled(true);
        world.update(TICK);
        assertEquals(1, target.received);
    }

    // 1 less 100 times 0.01f is 6e-7, not 0
    @Test
    void aRoundTimeEndsAtItsLastTick() {
        Fighter target = target();
        Hurtbox hurtbox = target.component(Hurtbox.class);
        world.add(target);
        hurtbox.setInvincible(1);
        for (int i = 0; i < 99; ++i)
            world.update(0.01f);
        assertTrue(hurtbox.isInvincible());
        world.update(0.01f);
        assertFalse(hurtbox.isInvincible());
        assertEquals(0, hurtbox.invincibleRemaining());
    }
}
