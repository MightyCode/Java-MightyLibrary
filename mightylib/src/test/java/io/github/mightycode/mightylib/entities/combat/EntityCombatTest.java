package io.github.mightycode.mightylib.entities.combat;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.entities.ArcadeBodyComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeRole;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The resolution of the hits of a world: filter, once per activation, repeat, two steps checked again, knockback,
// order, hooks that change the world, no allocation
class EntityCombatTest {
    // Exact in binary: the sums of the ticks are exact
    static final float TICK = 0.25f;
    // A category of the game, past solid and actor
    private static final int ENEMY = 1 << 2;

    private final List<String> log = new ArrayList<>();
    private final EntityWorld world = new EntityWorld();

    // An attacker at (x, 0) whose hitbox covers the 8 units at its right
    private Fighter attacker(String name, float x) {
        Fighter fighter = new Fighter(name, log);
        fighter.setBox(x, 0, 8, 8);
        fighter.add(new Hitbox(8, 0, 8, 8));
        return fighter;
    }

    // A target at (x, 0) hit on its whole box
    private Fighter target(String name, float x) {
        Fighter fighter = new Fighter(name, log);
        fighter.setBox(x, 0, 8, 8);
        fighter.add(new Hurtbox());
        return fighter;
    }

    private void update(int ticks) {
        for (int i = 0; i < ticks; ++i)
            world.update(TICK);
    }

    @Test
    void aHitReachesTheTargetThenTheAttacker() {
        Fighter attacker = attacker("attacker", 0);
        attacker.component(Hitbox.class).setDamage(3).setAttack("light");
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);

        update(1);
        assertEquals(List.of("target hit by attacker", "attacker landed on target"), log);
        assertEquals(3, target.damage);
        assertSame("light", target.attack, "the name of the attack is interned");
        assertSame(attacker, target.attacker);
        assertSame(target.component(Hurtbox.class), target.hurtbox);
        // Overlap: x 10..16, y 0..8
        assertEquals(13, target.contactX);
        assertEquals(4, target.contactY);
        assertEquals(1, target.directionX, "away from the attacker");
        assertEquals(0, target.directionY);
    }

    @Test
    void aBoxHitsAnEntityOncePerActivation() {
        Fighter attacker = attacker("attacker", 0);
        Hitbox hitbox = attacker.component(Hitbox.class);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);

        update(5);
        assertEquals(1, target.received);
        assertTrue(hitbox.hasTouched(target));

        // Out of the box then back in the same activation: no second hit
        target.setPosition(100, 0);
        update(2);
        target.setPosition(10, 0);
        update(2);
        assertEquals(1, target.received);

        // activate on an active box: nothing new
        hitbox.activate();
        update(1);
        assertEquals(1, target.received);

        // A new activation: hit again
        hitbox.deactivate();
        update(1);
        assertEquals(1, target.received);
        hitbox.activate();
        assertEquals(0, hitbox.touchedCount(), "emptied when the box appears");
        update(1);
        assertEquals(2, target.received);
    }

    @Test
    void anEntityThatLeftAndCameBackIsANewOne() {
        Fighter attacker = attacker("attacker", 0);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        update(1);
        assertEquals(1, target.received);

        // Out of the world and back between two passes, the box still active: hit as a new entity
        world.remove(target);
        world.add(target);
        update(1);
        assertEquals(2, target.received);
        update(1);
        assertEquals(2, target.received, "then once per activation again");
    }

    @Test
    void theMaskOfTheHitboxMeetsTheCategoriesOfTheHurtbox() {
        Fighter attacker = attacker("attacker", 0);
        attacker.component(Hitbox.class).setMask(ENEMY);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);

        update(1);
        assertEquals(0, target.received, "actor by default, not enemy");

        target.component(Hurtbox.class).setCategories(ENEMY);
        update(1);
        assertEquals(1, target.received);
    }

    @Test
    void neitherItselfNorTheEntitiesAttachedToIt() {
        Fighter attacker = attacker("attacker", 0);
        attacker.add(new Hurtbox(0, 0, 16, 8));
        Fighter carried = target("carried", 10);
        Fighter carrier = target("carrier", 10);
        world.add(carrier);
        world.add(attacker);
        world.add(carried);
        attacker.attachTo(carrier, -10, 0);
        carried.attachTo(attacker, 10, 0);

        update(2);
        assertEquals(0, attacker.received, "not itself");
        assertEquals(0, carried.received, "not what it carries");
        assertEquals(0, carrier.received, "not what carries it");

        carried.detach();
        update(1);
        assertEquals(1, carried.received);
    }

    @Test
    void aRepeatedBoxIsSpacedByTheInvincibility() {
        Fighter attacker = attacker("spikes", 0);
        attacker.component(Hitbox.class).setRepeat(true);
        Fighter target = target("target", 10);
        target.component(Hurtbox.class).setInvincibleTime(1);
        world.add(attacker);
        world.add(target);

        // Hits at ticks 0, 4 and 8: 1 second apart
        List<Integer> ticks = new ArrayList<>();
        for (int tick = 0; tick < 10; ++tick) {
            int before = target.received;
            update(1);
            if (target.received != before)
                ticks.add(tick);
        }
        assertEquals(List.of(0, 4, 8), ticks);
        assertEquals(0, attacker.component(Hitbox.class).touchedCount(), "a repeated box keeps no list");

        // Without invincibility: every tick
        target.component(Hurtbox.class).setInvincibleTime(0).setInvincible(0);
        int before = target.received;
        update(3);
        assertEquals(before + 3, target.received);
    }

    @Test
    void twoAttackersInOnePassHitOnceWhenTheFirstMakesTheTargetInvincible() {
        Fighter first = attacker("first", 0);
        Fighter second = attacker("second", 4);
        Fighter target = target("target", 10);
        target.component(Hurtbox.class).setInvincibleTime(1);
        world.add(first);
        world.add(second);
        world.add(target);

        update(1);
        assertEquals(List.of("target hit by first", "first landed on target"), log);

        // Without invincibility, both hit in the same pass
        world.remove(target);
        update(1);
        log.clear();
        Fighter other = target("other", 10);
        world.add(other);
        update(1);
        assertEquals(List.of("other hit by first", "first landed on other", "other hit by second",
                "second landed on other"), log);
    }

    @Test
    void severalHurtboxesOfAnEntityMakeOneHitThroughTheFirst() {
        Fighter attacker = attacker("attacker", 0);
        attacker.component(Hitbox.class).setRepeat(true);
        Fighter target = new Fighter("target", log);
        target.setBox(10, 0, 8, 8);
        Hurtbox head = target.add(new Hurtbox(0, 0, 8, 4));
        target.add(new Hurtbox(0, 4, 8, 4));
        world.add(attacker);
        world.add(target);

        update(1);
        assertEquals(1, target.received);
        assertSame(head, target.hurtbox);

        // The first one disabled: the next one takes the hit
        head.setEnabled(false);
        update(1);
        assertEquals(2, target.received);
        assertNotSame(head, target.hurtbox);
    }

    @Test
    void theKnockbackIsSetOnceOnTheBodyAndScaled() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        Fighter attacker = attacker("attacker", 0);
        Hitbox hitbox = attacker.component(Hitbox.class).setKnockback(100, 50, 0.5f);
        Fighter target = target("target", 10);
        Hurtbox hurtbox = target.component(Hurtbox.class);
        target.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(attacker);
        world.add(target);

        update(1);
        assertEquals(100, target.velocityX, "set before onHit");
        assertEquals(-50, target.velocityY, "the lift goes up");
        assertEquals(100, target.knockbackX);
        assertEquals(-50, target.knockbackY);
        assertEquals(0.5f, hurtbox.knockbackRemaining());
        assertEquals(1, hurtbox.lastHitDirectionX());
        update(1);
        assertEquals(0.25f, hurtbox.knockbackRemaining(), "counts down");
        update(2);
        assertEquals(0, hurtbox.knockbackRemaining());

        // Half the knockback, toward a given direction
        hurtbox.setKnockbackScale(0.5f);
        hitbox.setDirection(-2, 0).deactivate();
        update(1);
        hitbox.activate();
        update(1);
        assertEquals(-50, target.velocityX);
        assertEquals(-25, target.velocityY);
        assertEquals(0.25f, hurtbox.knockbackRemaining());
        assertEquals(-1, hurtbox.lastHitDirectionX(), "made of length 1");

        // Scale 0: never moved
        hurtbox.setKnockbackScale(0);
        target.component(ArcadeBodyComponent.class).body().setVelocity(0, 0);
        hitbox.deactivate();
        update(1);
        hitbox.activate();
        update(2);
        assertEquals(3, target.received);
        assertEquals(0, target.velocityX);
        assertEquals(0, target.velocityY);
        assertEquals(0, target.knockbackX);
        assertEquals(0, target.knockbackY);
        assertEquals(0, hurtbox.knockbackRemaining());
    }

    @Test
    void withoutDirectionTheHitGoesAwayFromTheCenterOfTheAttacker() {
        Fighter attacker = new Fighter("attacker", log);
        attacker.setBox(20, 0, 8, 8);
        attacker.add(new Hitbox(-8, 0, 8, 8)).setKnockback(10, 0, 0);
        Fighter target = target("target", 14);
        world.add(attacker);
        world.add(target);

        update(1);
        assertEquals(-1, target.directionX);
        assertEquals(-10, target.knockbackX);
    }

    @Test
    void theHitsAreDeliveredInTheOrderOfTheWorld() {
        // Order of the world: t2, a1, t1, a2; both attackers reach both targets
        Fighter t2 = target("t2", 12);
        Fighter a1 = attacker("a1", 0);
        a1.component(Hitbox.class).setBox(8, 0, 16, 8);
        Fighter t1 = target("t1", 10);
        Fighter a2 = attacker("a2", 2);
        a2.component(Hitbox.class).setBox(8, 0, 16, 8);
        world.add(t2);
        world.add(a1);
        world.add(t1);
        world.add(a2);

        update(1);
        assertEquals(List.of("t2 hit by a1", "a1 landed on t2", "t1 hit by a1", "a1 landed on t1",
                "t2 hit by a2", "a2 landed on t2", "t1 hit by a2", "a2 landed on t1"), log);
    }

    @Test
    void aTargetRemovedInItsOnHitIsNotHitAgain() {
        Fighter first = attacker("first", 0);
        Fighter second = attacker("second", 4);
        Fighter target = target("target", 10);
        target.onHit = target::removeFromWorld;
        world.add(first);
        world.add(second);
        world.add(target);

        update(1);
        assertEquals(List.of("target hit by first", "first landed on target"), log);
        assertNull(target.world());
        assertEquals(0, world.combat().hurtboxes().size());
        assertEquals(1, first.component(Hitbox.class).touchedCount());
        update(1);
        assertEquals(0, first.component(Hitbox.class).touchedCount(), "gone from its world: forgotten next pass");
    }

    @Test
    void aBoxDeactivatedByAnEarlierHitOfThePassDoesNotHit() {
        Fighter first = attacker("first", 0);
        Fighter second = attacker("second", 4);
        Fighter target = target("target", 10);
        first.onHitLanded = () -> second.component(Hitbox.class).deactivate();
        world.add(first);
        world.add(second);
        world.add(target);

        update(1);
        assertEquals(1, target.received);
        assertSame(first, target.attacker);
    }

    @Test
    void anInjectedFilterDecides() {
        Fighter attacker = attacker("attacker", 0);
        attacker.component(Hitbox.class).setBox(8, 0, 16, 8);
        Fighter ally = target("ally", 10);
        Fighter enemy = target("enemy", 12);
        world.add(attacker);
        world.add(ally);
        world.add(enemy);
        world.combat().setFilter(HitFilters.DEFAULT.and((hitbox, hurtbox) -> !hurtbox.entity().name().equals("ally")));

        update(1);
        assertEquals(0, ally.received);
        assertEquals(1, enemy.received);
        assertThrows(NullPointerException.class, () -> world.combat().setFilter(null));
    }

    @Test
    void theAttackerMustBeActiveNotTheTarget() {
        Fighter attacker = attacker("attacker", 0);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        // Only the attacker in the active area
        world.setActiveArea(0, 0, 9, 8);
        update(1);
        assertFalse(target.isActive());
        assertEquals(1, target.received, "a target out of the active area is hit");

        attacker.component(Hitbox.class).deactivate();
        update(1);
        attacker.component(Hitbox.class).activate();
        world.setActiveArea(10, 0, 8, 8);
        update(1);
        assertFalse(attacker.isActive());
        assertEquals(1, target.received, "an attacker out of the active area does not hit");
    }

    @Test
    void aSimulatedHitGivesItsKnockbackAsAHitboxDoes() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        Fighter target = target("target", 10);
        Hurtbox hurtbox = target.component(Hurtbox.class).setKnockbackScale(0.5f);
        target.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
        world.add(target);
        EntityCombat combat = world.combat();

        // Two hits queued, the second waits behind the first one with its own knockback
        combat.simulateHit(target, 1, -3, 0, 100, 40, 0.5f);
        combat.simulateHit(target, 2, 0, 0);
        update(1);
        assertEquals(2, target.received);
        assertEquals(-50, target.velocityX, "the first hit, scaled by the hurtbox");
        assertEquals(-20, target.velocityY, "the lift goes up");
        assertEquals(0, target.knockbackX, "the second hit has none");
        assertEquals(0.25f, hurtbox.knockbackRemaining(), "a hit without knockback keeps the one in progress");

        update(2);
        assertEquals(0, hurtbox.knockbackRemaining());
        combat.simulateHit(target, 1, 1, 0, 100, 0, 0.5f);
        update(1);
        assertEquals(50, target.velocityX);
        assertEquals(50, target.knockbackX);
        assertEquals(0.25f, hurtbox.knockbackRemaining());

        assertThrows(IllegalArgumentException.class, () -> combat.simulateHit(target, 1, 0, 0, 1, 1, -1));
        assertEquals(0, combat.simulatedHits());
    }

    @Test
    void anAttackerBackInTheActiveAreaKeepsItsActivation() {
        Fighter attacker = attacker("attacker", 0);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        update(1);
        assertEquals(1, target.received);

        // The attacker leaves the active area, then comes back with the same activation
        world.setActiveArea(10, 0, 8, 8);
        update(2);
        assertFalse(attacker.isActive());
        world.setActiveArea(0, 0, 18, 8);
        update(2);
        assertTrue(attacker.isActive());
        assertEquals(1, target.received, "an attacker back in the active area hits again in the same activation");
        assertEquals(1, attacker.component(Hitbox.class).touchedCount());
    }

    @Test
    void aHitSimulatedDuringTheDeliveryOfTheSimulatedHitsWaitsForTheNextResolution() {
        Fighter target = target("target", 0);
        world.add(target);
        EntityCombat combat = world.combat();
        // Each hit simulates another one: one per resolution, never an endless loop
        target.onHit = () -> combat.simulateHit(target, target.damage + 1, 0, -1);
        combat.simulateHit(target, 1, 2, 0);
        update(1);
        assertEquals(1, target.received);
        assertEquals(1f, target.damage);
        assertEquals(1f, target.directionX);
        assertEquals(1, combat.simulatedHits());

        update(1);
        assertEquals(2, target.received);
        assertEquals(2f, target.damage);
        assertEquals(-1f, target.directionY);
        assertEquals(1, combat.simulatedHits());
    }

    @Test
    void anInactiveHitboxForgetsTheEntitiesGone() {
        Fighter attacker = attacker("attacker", 0);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        update(1);
        Hitbox hitbox = attacker.component(Hitbox.class);
        hitbox.deactivate();
        update(1);
        assertEquals(1, hitbox.touchedCount(), "the entities hit stay counted after the deactivation");

        world.remove(target);
        update(1);
        assertEquals(0, hitbox.touchedCount(), "an entity gone stays held by an inactive hitbox");
    }

    @Test
    void theBoxesLeaveTheCombatWithTheirEntity() {
        Fighter attacker = attacker("attacker", 0);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        EntityCombat combat = world.combat();
        assertEquals(1, combat.hitboxes().size());
        assertEquals(1, combat.hurtboxes().size());

        world.remove(attacker);
        target.remove(target.component(Hurtbox.class));
        assertEquals(0, combat.hitboxes().size());
        assertEquals(0, combat.hurtboxes().size());
        update(1);
        assertEquals(0, target.received);
    }

    @Test
    void theBoxesTakenOutLeaveTheListsOnceInTheirOrder() {
        Fighter first = target("first", 0);
        Fighter second = target("second", 10);
        Fighter third = target("third", 20);
        world.add(first);
        world.add(second);
        world.add(third);
        EntityCombat combat = world.combat();
        world.remove(first);
        world.remove(third);
        assertEquals(1, combat.hurtboxes().size());
        assertSame(second, combat.hurtboxes().get(0).entity());

        // Back in the world: listed once, after the boxes already there
        world.add(third);
        assertEquals(2, combat.hurtboxes().size());
        assertSame(second, combat.hurtboxes().get(0).entity());
        assertSame(third, combat.hurtboxes().get(1).entity());
    }

    @Test
    void aBoxTakenOutDuringTheResolutionLeavesAfterIt() {
        Fighter attacker = attacker("attacker", 0);
        attacker.component(Hitbox.class).setRepeat(true);
        Fighter target = target("target", 10);
        world.add(attacker);
        world.add(target);
        target.onHit = () -> target.remove(target.component(Hurtbox.class));
        update(1);
        assertEquals(1, target.received);
        assertEquals(0, world.combat().hurtboxes().size());
        update(2);
        assertEquals(1, target.received, "a hurtbox taken out is still hit");
    }

    @Test
    void theBoxesAreListedInTheOrderOfTheWorld() {
        Fighter first = target("first", 0);
        Fighter second = target("second", 20);
        world.add(first);
        world.add(second);
        // A hurtbox added later to the first entity comes before the one of the second
        Hurtbox late = first.add(new Hurtbox(0, 0, 4, 4));
        List<Hurtbox> hurtboxes = world.combat().hurtboxes();
        assertSame(first.component(Hurtbox.class), hurtboxes.get(0));
        assertSame(late, hurtboxes.get(1));
        assertSame(second.component(Hurtbox.class), hurtboxes.get(2));
    }

    @Test
    void theWrongValuesAreRefused() {
        Hitbox hitbox = new Hitbox();
        assertThrows(IllegalArgumentException.class, () -> hitbox.setDamage(Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> hitbox.setKnockback(1, 0, -1));
        assertThrows(IllegalArgumentException.class, () -> hitbox.setDirection(Float.POSITIVE_INFINITY, 0));
        assertThrows(IllegalArgumentException.class, () -> hitbox.setBox(0, 0, -1, 1));
        assertThrows(NullPointerException.class, () -> hitbox.setAttack(null));
        hitbox.setDirection(0, 0);
        assertFalse(hitbox.hasDirection());
    }

    @Test
    void aPassAllocatesNothing() {
        ArcadeWorld2D physics = new ArcadeWorld2D();
        for (int i = 0; i < 20; ++i) {
            Fighter attacker = new Fighter("attacker", null);
            attacker.setBox(i * 40, 0, 8, 8);
            attacker.add(new Hitbox(8, 0, 8, 8)).setRepeat(true).setKnockback(10, 5, 0.25f);
            Fighter target = new Fighter("target", null);
            target.setBox(i * 40 + 10, 0, 8, 8);
            target.add(new Hurtbox()).setInvincibleTime(TICK * 2);
            target.add(new ArcadeBodyComponent(physics, EArcadeRole.ACTOR));
            world.add(attacker);
            world.add(target);
        }
        update(4);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                world.update(TICK);
        }, 2000);
        Entity target = world.entities().get(1);
        assertTrue(((Fighter) target).received > 2000);
    }
}
