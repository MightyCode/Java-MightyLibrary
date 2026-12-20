package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.resources.animation.AnimationResources;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.joml.Vector4f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The hitbox and the hurtbox declared by the scripts (declared/scripts/combat): fields, the form of a function,
// errors at the line of components, sub-objects (a box moved by setBox, the animation shown or hidden), callbacks
// onHit and onHitLanded with their arguments
@ExtendWith(BareEngineExtension.class)
class ScriptCombatTest {
    private static final float TICK = 0.25f;

    private ScriptedWorldFixture fixture;
    private EntityWorld world;
    private int enemy;

    // A target of Java that keeps the last hit it received
    static final class Dummy extends Entity {
        int hits;
        float damage;
        String attack;
        float directionX;
        float directionY;

        Dummy(String name) {
            super(name);
        }

        @Override
        protected void onHit(Hit hit) {
            ++hits;
            damage = hit.damage();
            attack = hit.attack();
            directionX = hit.directionX();
            directionY = hit.directionY();
        }
    }

    @BeforeEach
    void setUp() throws InterruptedException {
        fixture = new ScriptedWorldFixture("declared", registry -> registry.physics().category("enemy"));
        world = fixture.world;
        ArcadeWorld2D physics = new ArcadeWorld2D();
        physics.setCollisionCategories(fixture.registrations.collisionCategories());
        world.setPhysics(physics);
        enemy = physics.collisionCategories().bit("enemy");
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private Entity declared(String script, float x, MapProperties properties) {
        return fixture.scripted("combat/" + script, x, 0, 8, 8, properties);
    }

    private IScriptCall call(Entity entity, String function, int results) {
        IScriptCall call = fixture.call(entity, function);
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    private void update(int ticks) {
        for (int i = 0; i < ticks; ++i)
            world.update(TICK);
    }

    @Test
    void theFieldsOfTheDeclarations() {
        Hurtbox hurtbox = declared("fighter", 0, MapProperties.EMPTY).component(Hurtbox.class);
        assertNotNull(hurtbox, fixture.errors());
        assertEquals(enemy, hurtbox.categories());
        assertEquals(0.5f, hurtbox.invincibleTime());
        assertEquals(0, hurtbox.knockbackScale());

        // The function of the properties
        Entity attacker = declared("attacker", 20, MapProperties.builder().decimal("damage", 3).build());
        Hitbox hitbox = attacker.component(Hitbox.class);
        assertNotNull(hitbox, fixture.errors());
        assertEquals(3, hitbox.damage());
        assertEquals("light", hitbox.attack());
        assertEquals(1, hitbox.directionX(), "made of length 1");
        assertEquals(50, hitbox.knockback());
        assertEquals(10, hitbox.lift());
        assertEquals(0.25f, hitbox.knockbackTime());
        assertFalse(hitbox.isActive());
        Vector4f box = new Vector4f();
        assertTrue(hitbox.box(box));
        assertEquals(new Vector4f(28, 0, 8, 8), box);

        Hitbox spikes = declared("spikes", 40, MapProperties.EMPTY).component(Hitbox.class);
        assertTrue(spikes.isRepeat());
        assertEquals(enemy, spikes.mask());
    }

    @Test
    void theCallbacksReceiveTheHit() {
        Entity hero = new Entity("hero").setBox(0, 0, 8, 8);
        hero.add(new Hitbox(8, 0, 8, 8)).setDamage(2).setAttack("heavy");
        world.add(hero);
        Entity fighter = declared("fighter", 10, MapProperties.EMPTY);

        update(1);
        IScriptCall last = call(fighter, "last", 6);
        assertEquals(1, last.integer(0), fixture.errors());
        assertEquals("hero", last.string(1));
        assertEquals(2, last.number(2));
        assertEquals("heavy", last.string(3));
        assertEquals(1, last.number(4));
        assertEquals(0, last.number(5));
        IScriptCall invincible = call(fighter, "invincible", 2);
        assertTrue(invincible.bool(0));
        assertEquals(0, invincible.number(1), "scale 0: no knockback");

        // A hit simulated: no attacker, whatever the invincibility
        world.combat().simulateHit(fighter, 4, 0, 0);
        update(1);
        last = call(fighter, "last", 6);
        assertEquals(2, last.integer(0));
        assertEquals("none", last.string(1));
        assertEquals(4, last.number(2));
        assertEquals("", last.string(3), "no attack");

        // Made invincible by its script: the hero strikes again in vain
        assertTrue(fixture.call(fighter, "dodge").arg(5.0).invoke(), fixture.errors());
        hero.component(Hitbox.class).deactivate();
        update(1);
        hero.component(Hitbox.class).activate();
        update(1);
        assertEquals(2, call(fighter, "last", 6).integer(0));
    }

    @Test
    void theAttackerReceivesOnHitLandedAndDrivesItsHitbox() {
        Entity attacker = declared("attacker", 0, MapProperties.builder().decimal("damage", 3).build());
        Dummy dummy = new Dummy("dummy");
        dummy.setBox(10, 0, 8, 8);
        dummy.add(new Hurtbox());
        world.add(dummy);

        update(1);
        assertEquals(0, dummy.hits, "inactive from the start");
        IScriptCall strike = fixture.call(attacker, "strike");
        assertTrue(strike.invoke(), fixture.errors());
        update(1);
        assertEquals(1, dummy.hits);
        assertEquals(3, dummy.damage);
        assertEquals("light", dummy.attack);
        IScriptCall last = call(attacker, "last", 3);
        assertEquals(1, last.integer(0));
        assertEquals("dummy", last.string(1));
        assertTrue(last.bool(2));

        IScriptCall retune = fixture.call(attacker, "retune").arg(5.0).arg("heavy");
        assertTrue(retune.invoke(), fixture.errors());
        assertTrue(fixture.call(attacker, "strike").invoke(), fixture.errors());
        update(1);
        assertEquals(2, dummy.hits);
        assertEquals(5, dummy.damage);
        assertEquals("heavy", dummy.attack);
        assertEquals(0, dummy.directionX);
        assertEquals(-1, dummy.directionY);
    }

    @Test
    void theKnockbackSetFromLuaReplacesTheDeclaredOne() {
        Entity attacker = declared("attacker", 0, MapProperties.EMPTY);
        Hitbox hitbox = attacker.component(Hitbox.class);
        assertTrue(fixture.call(attacker, "pushHarder").arg(80.0).arg(20.0).arg(0.5).invoke(), fixture.errors());
        assertEquals(80, hitbox.knockback());
        assertEquals(20, hitbox.lift());
        assertEquals(0.5f, hitbox.knockbackTime());

        // A negative time: an error of the script, the knockback kept
        assertFalse(fixture.call(attacker, "pushHarder").arg(1.0).arg(1.0).arg(-1.0).invoke());
        assertTrue(fixture.errors().contains("hitbox:setKnockback"), fixture.errors());
        assertEquals(80, hitbox.knockback());
    }

    @Test
    void aBoxMovedBySetBoxHitsAtItsNewPlaceOnly() {
        Entity attacker = declared("attacker", 20, MapProperties.EMPTY);
        Dummy right = new Dummy("right");
        right.setBox(30, 0, 8, 8);
        right.add(new Hurtbox());
        world.add(right);
        Dummy above = new Dummy("above");
        above.setBox(20, -12, 8, 8);
        above.add(new Hurtbox());
        world.add(above);

        // Above the attacker (y down): the box of its declaration, at its right, is replaced
        assertTrue(fixture.call(attacker, "place").arg(0.0).arg(-8.0).arg(8.0).arg(8.0).invoke(), fixture.errors());
        Vector4f box = new Vector4f();
        assertTrue(attacker.component(Hitbox.class).box(box));
        assertEquals(new Vector4f(20, -8, 8, 8), box);
        assertTrue(fixture.call(attacker, "strike").invoke(), fixture.errors());
        update(1);
        assertEquals(1, above.hits);
        assertEquals(0, right.hits, "no longer at its former place");

        assertFalse(fixture.call(attacker, "place").arg(0.0).arg(0.0).arg(-1.0).arg(8.0).invoke(),
                "a negative size refused");
        assertTrue(fixture.errors().contains("hitbox:setBox"), fixture.errors());
    }

    @Test
    void theAnimationShownOrHiddenFromLua() {
        AnimationComponent animation = new AnimationComponent(new Animator());
        Entity blinker = fixture.scripted("combat/blinker", 0, 0, 8, 8, MapProperties.EMPTY, animation);
        assertTrue(animation.isVisible(), "visible by default");
        assertTrue(call(blinker, "visible", 1).bool(0));

        assertTrue(fixture.call(blinker, "hide").invoke(), fixture.errors());
        assertFalse(animation.isVisible());
        assertFalse(call(blinker, "visible", 1).bool(0));

        animation.setVisible(true);
        assertTrue(call(blinker, "visible", 1).bool(0));
        assertTrue(fixture.call(blinker, "hide").invoke(), fixture.errors());
        assertTrue(fixture.call(blinker, "show").invoke(), fixture.errors());
        assertTrue(animation.isVisible());
    }

    @Test
    void theClipsAndTheirFramesFromLua(@TempDir Path folder) throws Exception {
        // Without any clip
        Entity empty = fixture.scripted("combat/blinker", 0, 0, 8, 8, MapProperties.EMPTY,
                new AnimationComponent(new Animator()));
        IScriptCall none = fixture.call(empty, "clipFrames").arg("walk");
        assertTrue(none.invoke(2), fixture.errors());
        assertFalse(none.bool(0));
        assertEquals(0, none.integer(1));

        // A set of animations not loaded yet, then loaded: walk of 3 frames, run of 2
        AnimationResources animations = AnimationResources.create(folder);
        Entity hero = fixture.scripted("combat/blinker", 20, 0, 8, 8, MapProperties.EMPTY,
                new AnimationComponent(new Animator(animations.resources(), animations.set())));
        IScriptCall loading = fixture.call(hero, "clipFrames").arg(AnimationResources.RUN);
        assertTrue(loading.invoke(2), fixture.errors());
        assertFalse(loading.bool(0), "not known while the set loads");
        assertEquals(0, loading.integer(1));
        animations.load();
        for (String clip : new String[]{AnimationResources.WALK, AnimationResources.RUN, "jump"}) {
            IScriptCall frames = fixture.call(hero, "clipFrames").arg(clip);
            assertTrue(frames.invoke(2), fixture.errors());
            int expected = clip.equals(AnimationResources.WALK) ? 3 : clip.equals(AnimationResources.RUN) ? 2 : 0;
            assertEquals(expected > 0, frames.bool(0), clip);
            assertEquals(expected, frames.integer(1), clip);
        }
    }

    @Test
    void aLeverStruckPublishesIt() {
        List<Object> struck = new ArrayList<>();
        world.signals().subscribe("struck", (IEntitySignalListener) (signal, value, sender) -> struck.add(value));
        Entity hero = new Entity("hero").setBox(0, 0, 8, 8);
        hero.add(new Hitbox(8, 0, 8, 8)).setAttack("light");
        world.add(hero);
        declared("lever", 10, MapProperties.EMPTY);

        update(1);
        assertEquals(List.of("light"), struck, "published in onHit, delivered in the same update");
    }

    @Test
    void damageOnContactIsSpacedByTheInvincibilityUntilStopped() {
        Entity spikes = declared("spikes", 0, MapProperties.EMPTY);
        Entity fighter = declared("fighter", 4, MapProperties.EMPTY);

        // Invincible 0.5 s, ticks of 0.25 s: hits at ticks 0, 2 and 4
        update(5);
        IScriptCall last = call(fighter, "last", 6);
        assertEquals(3, last.integer(0), fixture.errors());
        assertEquals("combat/spikes", last.string(1), "an entity of a script is named after it");
        assertEquals(2, last.number(2));
        assertEquals("spikes", last.string(3));

        assertTrue(fixture.call(spikes, "stop").invoke(), fixture.errors());
        update(4);
        assertEquals(3, call(fighter, "last", 6).integer(0));
    }

    @Test
    void declarationsRefusedAtTheLineOfComponents() {
        Entity field = declared("badfield", 0, MapProperties.EMPTY);
        fixture.assertDisabled(field, "scripts/combat/badfield.lua:2: components.hitbox.damge: unknown field");
        fixture.assertDisabled(declared("unknowncategory", 0, MapProperties.EMPTY),
                "scripts/combat/unknowncategory.lua:2: components.hurtbox: categories: unknown collision category "
                        + "'enmy' (categories: solid, actor, enemy)");
        fixture.assertDisabled(declared("boxandframe", 0, MapProperties.EMPTY),
                "scripts/combat/boxandframe.lua:2: components.hitbox: box or frame, not both");
        Entity direction = declared("baddirection", 0, MapProperties.EMPTY);
        fixture.assertDisabled(direction, "scripts/combat/baddirection.lua:2: components.hitbox: direction: 2 "
                + "numbers {x, y}, got 1");
        assertNull(direction.component(Hitbox.class), "nothing added");
        assertTrue(world.combat().hitboxes().isEmpty());
    }
}
