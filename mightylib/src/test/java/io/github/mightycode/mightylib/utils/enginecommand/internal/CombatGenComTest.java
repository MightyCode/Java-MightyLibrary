package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.combat.Hit;
import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.entities.internal.EntitiesAccess;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import io.github.mightycode.mightylib.utils.enginecommand.ICommandSource;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import static org.junit.jupiter.api.Assertions.*;

// The command combat: the boxes by world and entity, a hit simulated without attacker, delivered at the next update
@ExtendWith(BareEngineExtension.class)
class CombatGenComTest {
    private static final float TICK = 0.25f;

    private Commands commands;
    private EntityWorld world;
    private Dummy dummy;

    static final class Dummy extends Entity {
        int hits;
        Entity attacker;
        float damage;
        float directionX;

        Dummy() {
            super("dummy");
        }

        @Override
        protected void onHit(Hit hit) {
            ++hits;
            attacker = hit.attacker();
            damage = hit.damage();
            directionX = hit.directionX();
        }
    }

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.current();
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new CombatGenCom(() -> EntityWorlds.of(engine)),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        world = new EntityWorld("arena");
        Entity spikes = new Entity("spikes").setBox(0, 0, 8, 8);
        spikes.add(new Hitbox(8, 0, 8, 8)).setRepeat(true).setAttack("spikes").deactivate();
        world.add(spikes);
        dummy = new Dummy();
        dummy.setBox(40, 0, 8, 8);
        dummy.add(new Hurtbox()).setInvincibleTime(1);
        world.add(dummy);
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    @Test
    void listsTheBoxesByWorldAndEntity() {
        CommandResult result = run("combat --world arena");
        assertEquals("arena: 1 hitboxes (0 active), 1 hurtboxes (0 invincible)\n"
                + "  Entity \"spikes\": hitbox inactive, damage 1 spikes, repeat;\n"
                + "  CombatGenComTest$Dummy \"dummy\": hurtbox actor;", result.getMessage());
        JSONObject arena = result.getData().getJSONArray("worlds").getJSONObject(0);
        JSONArray entities = arena.getJSONArray("entities");
        assertEquals(2, entities.length());
        JSONObject hurtbox = entities.getJSONObject(1).getJSONArray("boxes").getJSONObject(0);
        assertEquals("hurtbox", hurtbox.getString("kind"));
        assertEquals("actor", hurtbox.getJSONArray("categories").getString(0));
        assertEquals(40, hurtbox.getJSONArray("box").getDouble(0));
        assertEquals(1, hurtbox.getDouble("invincibleTime"));
    }

    @Test
    void aSimulatedHitIsDeliveredAtTheNextUpdate() {
        CommandResult result = run("combat hit dummy 2 -1 0 --world arena");
        assertEquals(1, result.getData().getInt("queued"));
        assertEquals(0, dummy.hits, "not before the update");

        world.update(TICK);
        assertEquals(1, dummy.hits);
        assertNull(dummy.attacker, "no attacker");
        assertEquals(2, dummy.damage);
        assertEquals(-1, dummy.directionX);
        assertTrue(dummy.component(Hurtbox.class).isInvincible(), "its invincibility started");
        assertTrue(run("combat --world arena").getMessage().contains("\"dummy\": hurtbox actor, invincible 1 s;"));

        // Damage 1 without direction by default
        run("combat hit dummy");
        world.update(TICK);
        assertEquals(2, dummy.hits);
        assertEquals(1, dummy.damage);
        assertEquals(0, dummy.directionX);

        // With a knockback, as the one of a hitbox
        CommandResult pushed = run("combat hit dummy 1 1 0 --knockback 100 20 0.5 --world arena");
        assertEquals(100, pushed.getData().getJSONObject("knockback").getDouble("speed"));
        world.update(TICK);
        assertEquals(3, dummy.hits);
        assertEquals(0.5f, dummy.component(Hurtbox.class).knockbackRemaining());
        assertFalse(commands.execute("combat hit dummy 1 1 0 --knockback 1 1 -1 --world arena").isSuccess(),
                "a negative time");
    }

    @Test
    void aHitNeedsAnEnabledHurtbox() {
        assertFalse(commands.execute("combat hit spikes").isSuccess());
        assertFalse(commands.execute("combat hit nobody").isSuccess());
        assertFalse(commands.execute("combat hit dummy 1e39").isSuccess(), "beyond a float");
        dummy.component(Hurtbox.class).setEnabled(false);
        assertFalse(commands.execute("combat hit dummy").isSuccess());
    }

    @Test
    void readingMakesNoCombat() {
        EntityWorld plain = new EntityWorld("plain");
        plain.add(new Entity("rock").setBox(0, 0, 8, 8));
        run("combat");
        assertFalse(commands.execute("combat hit rock --world plain").isSuccess());
        assertNull(EntitiesAccess.worldHits().existingCombat(plain), "a world without boxes given a combat");
    }

    @Test
    void theHitIsRefusedInRelease() {
        Commands release = new Commands(ECommandLevel.USER, ECommandLevel.USER);
        release.register(new CombatGenCom(() -> EntityWorlds.of(Engine.current())),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        ICommandSource console = ICommandSource.Named("console", release::getSessionLevel);
        assertTrue(release.execute("combat --world arena", console).isSuccess(), "the list is for the users");
        assertFalse(release.execute("combat hit dummy", console).isSuccess());
    }
}
