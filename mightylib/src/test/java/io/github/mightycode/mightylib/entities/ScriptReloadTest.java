package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.entities.combat.Hitbox;
import io.github.mightycode.mightylib.entities.combat.Hurtbox;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.tweaks.TweakGroup;
import io.github.mightycode.mightylib.tweaks.Tweaks;
import io.github.mightycode.mightylib.tweaks.internal.ScriptTweaks;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/*
 * A script of entities reloaded while its entities live: one type for the script, rebound to each version; the
 * tables of the entities kept (fields, no init again), the new code run by the callbacks, the calls of the game and
 * the waits, a method taken out of the file gone; a version refused (a field with the name of a method of the
 * entities, a file that does not compile) leaves the previous one running, with a WARNING at its line.
 */
@ExtendWith(BareEngineExtension.class)
class ScriptReloadTest {
    private static final float TICK = 0.25f;

    // The first version: init counts, update and ring write their version in self.last
    private static final String FIRST = "local Mover = {}\n"
            + "function Mover:init() self.inits = (self.inits or 0) + 1; self.marker = \"kept\" end\n"
            + "function Mover:update(seconds) self.last = \"update 1\" end\n"
            + "function Mover:ring() self.last = \"ring 1\" end\n"
            + "function Mover:old() return \"old\" end\n"
            + "function Mover:get(name) return tostring(self[name]) end\n"
            + "function Mover:has(name) return self[name] ~= nil end\n"
            + "function Mover:wait() self:after(0.5, \"ring\") end\n"
            + "return Mover\n";
    // The second: no old, a method fresh
    private static final String SECOND = "local Mover = {}\n"
            + "function Mover:init() self.inits = (self.inits or 0) + 1 end\n"
            + "function Mover:update(seconds) self.last = \"update 2\" end\n"
            + "function Mover:ring() self.last = \"ring 2\" end\n"
            + "function Mover:fresh() return \"fresh\" end\n"
            + "function Mover:get(name) return tostring(self[name]) end\n"
            + "function Mover:has(name) return self[name] ~= nil end\n"
            + "function Mover:wait() self:after(0.5, \"ring\") end\n"
            + "return Mover\n";

    // A version of the first with these lines before its return
    private static String First(String lines) {
        return FIRST.replace("return Mover\n", lines + "\nreturn Mover\n");
    }

    private static String Second(String lines) {
        return SECOND.replace("return Mover\n", lines + "\nreturn Mover\n");
    }

    @TempDir
    Path folder;

    private final ArcadeWorld2D physics = new ArcadeWorld2D();
    private ScriptedWorldFixture fixture;

    @AfterEach
    void tearDown() {
        if (fixture != null)
            fixture.close();
    }

    private void write(String source) throws IOException {
        Path file = folder.resolve("scripts/mover.lua");
        Files.createDirectories(file.getParent());
        Files.write(file, source.getBytes(StandardCharsets.UTF_8));
    }

    private Entity start() throws Exception {
        Entity mover = start(FIRST);
        assertEquals("update 1", get(mover, "last"));
        return mover;
    }

    // An entity of this first version in a world with a physics world, after one tick
    private Entity start(String source) throws Exception {
        write(source);
        fixture = new ScriptedWorldFixture(folder, registry -> ScriptTweaks.Register(registry.scripting()));
        physics.setCollisionCategories(fixture.registrations.collisionCategories());
        fixture.world.setPhysics(physics);
        Entity mover = fixture.scripted("mover", 0, 0, 8, 8, MapProperties.EMPTY);
        fixture.world.update(TICK);
        return mover;
    }

    private void reload(String source) throws Exception {
        write(source);
        fixture.reload("mover");
    }

    private String get(Entity entity, String field) {
        IScriptCall call = fixture.call(entity, "get").arg(field);
        assertTrue(call.invoke(1), fixture.errors());
        return call.string(0);
    }

    private boolean has(Entity entity, String field) {
        IScriptCall call = fixture.call(entity, "has").arg(field);
        assertTrue(call.invoke(1), fixture.errors());
        return call.bool(0);
    }

    private EntityScripts.ScriptType type() {
        for (EntityScripts.ScriptType type : fixture.scripts.types()) {
            if (type.name().equals("mover"))
                return type;
        }
        return fail("no type for mover");
    }

    private void assertRunning(Entity entity) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        assertFalse(script.isDisabled(), script.failure());
        assertEquals("[]", fixture.errors());
    }

    @Test
    void theEntitiesKeepTheirFieldsAndRunTheNewCode() throws Exception {
        Entity mover = start();
        EntityScripts.ScriptType type = type();

        reload(SECOND);
        fixture.world.update(TICK);

        assertEquals("update 2", get(mover, "last"));
        assertEquals("kept", get(mover, "marker"), "the fields of the entity stay");
        assertEquals("1", get(mover, "inits"), "init is not run again");
        assertSame(type, type(), "one type for the script");
        assertRunning(mover);
    }

    @Test
    void theCallsOfTheGameFindTheNewVersion() throws Exception {
        Entity mover = start();
        ScriptComponent script = mover.component(ScriptComponent.class);
        assertNotNull(script.function("old"));

        reload(SECOND);

        IScriptCall fresh = fixture.call(mover, "fresh");
        assertTrue(fresh.invoke(1), fixture.errors());
        assertEquals("fresh", fresh.string(0));
        assertNull(script.function("old"), "a method taken out of the file is gone");
        assertFalse(has(mover, "old"), "and self no longer finds it");
        assertTrue(has(mover, "fresh"));
        assertRunning(mover);
    }

    @Test
    void aFunctionGivenBeforeTheReloadCallsTheNewVersion() throws Exception {
        Entity mover = start();
        ScriptComponent script = mover.component(ScriptComponent.class);
        // Kept by the game across the reload
        IScriptFunction ring = script.function("ring");

        reload(SECOND);

        assertTrue(ring.call().arg(script.self()).invoke(), fixture.errors());
        assertEquals("ring 2", get(mover, "last"));
        assertRunning(mover);
    }

    @Test
    void aFunctionGoneAfterTheReloadFailsWithAnError() throws Exception {
        Entity mover = start();
        ScriptComponent script = mover.component(ScriptComponent.class);
        IScriptFunction old = script.function("old");

        reload(SECOND);

        assertTrue(old.isReleased());
        assertFalse(old.call().arg(script.self()).invoke());
        assertFalse(old.invoke());
        assertTrue(fixture.messages(ELogLevel.ERROR).stream().anyMatch(line -> line.contains("'old'")),
                fixture.errors());
        assertFalse(script.isDisabled(), "the script keeps running");
    }

    @Test
    void aWaitArmedBeforeTheReloadRunsTheNewCode() throws Exception {
        Entity mover = start();
        IScriptCall wait = fixture.call(mover, "wait");
        assertTrue(wait.invoke(), fixture.errors());

        reload(SECOND);
        fixture.world.update(TICK);
        fixture.world.update(TICK);

        // The wait runs before the update of its tick: the update writes after it
        assertEquals("update 2", get(mover, "last"));
        ScriptComponent script = mover.component(ScriptComponent.class);
        assertFalse(script.cancel("ring"), "the wait ran");
        assertRunning(mover);
    }

    @Test
    void theCountsOfTheTypeFollowTheReload() throws Exception {
        Entity mover = start();
        Entity other = fixture.scripted("mover", 16, 0, 8, 8, MapProperties.EMPTY);

        reload(SECOND);
        fixture.world.update(TICK);

        assertEquals(2, type().entities);
        assertEquals(0, type().disabled);
        assertRunning(mover);
        assertRunning(other);
        fixture.world.remove(other);
        fixture.world.update(TICK);
        assertEquals(1, type().entities);
    }

    @Test
    void aVersionWithTheNameOfAMethodIsRefusedAndThePreviousOneKept() throws Exception {
        Entity mover = start();

        reload(SECOND.replace("function Mover:fresh()", "function Mover:x()"));
        fixture.world.update(TICK);

        assertEquals("update 1", get(mover, "last"), "the previous version runs");
        assertTrue(fixture.messages(ELogLevel.WARNING).stream().anyMatch(line -> line.contains("mover.lua:5")
                && line.contains("'x'") && line.contains("previous")), fixture.messages(ELogLevel.WARNING).toString());
        assertRunning(mover);

        // Fixed: taken
        reload(SECOND);
        fixture.world.update(TICK);
        assertEquals("update 2", get(mover, "last"));
        assertRunning(mover);
    }

    // The version refused ran to its end: what it declared goes with it, the code that runs keeps its own values
    @Test
    void aVersionRefusedByTheEntitiesGivesItsTweaksBack() throws Exception {
        String speed = "\nfunction Mover:speed() return tostring(T.speed) end";
        Entity mover = start(First("local T = tweaks.declare { speed = 1.5 }" + speed));
        int alive = fixture.service.liveReferences();

        reload(Second("local T = tweaks.declare { speed = 2.5, added = 1 }" + speed
                + "\nfunction Mover:x() end"));
        assertNull(group().find("added"), "a value of the version refused, before any update");
        assertEquals("1.5", group().find("speed").defaultText());
        assertEquals(alive, fixture.service.liveReferences(), "the table of the version refused is released");

        group().find("speed").setText("4.5");
        fixture.world.update(TICK);
        IScriptCall call = fixture.call(mover, "speed");
        assertTrue(call.invoke(1), fixture.errors());
        assertEquals("4.5", call.string(0), "the version that runs follows its tweaks");
        assertEquals("update 1", get(mover, "last"));
        assertRunning(mover);

        // Fixed: taken with its declarations, the value set by hand kept
        reload(Second("local T = tweaks.declare { speed = 2.5, added = 1 }" + speed));
        fixture.world.update(TICK);
        assertEquals("update 2", get(mover, "last"));
        assertNotNull(group().find("added"));
        assertEquals("4.5", group().find("speed").text());
        assertRunning(mover);
    }

    private static TweakGroup group() {
        for (TweakGroup group : Tweaks.groups()) {
            if (group.name().equals("script.mover"))
                return group;
        }
        throw new AssertionError("no group of the script in " + Tweaks.groups());
    }

    @Test
    void aFileThatDoesNotCompileLeavesThePreviousVersion() throws Exception {
        Entity mover = start();

        reload(SECOND.replace("return Mover\n", "return Mover end\n"));
        fixture.world.update(TICK);

        assertEquals("update 1", get(mover, "last"));
        assertTrue(fixture.messages(ELogLevel.WARNING).stream().anyMatch(line -> line.contains("mover.lua:9")),
                fixture.messages(ELogLevel.WARNING).toString());
        assertRunning(mover);
    }

    @Test
    void theTypeOfAScriptUnloadedReleasesItsHandles() throws Exception {
        Entity mover = start();
        assertRunning(mover);
        fixture.world.clear();
        int alive = fixture.service.liveReferences();

        fixture.resources.unload();

        assertTrue(fixture.scripts.types().isEmpty(), "type forgotten");
        assertTrue(fixture.service.liveReferences() < alive, "handles of the type released");
        assertEquals("[]", fixture.errors());
    }

    // The reload step

    private static final String TRACED = "function Mover:onReload() self.trace = (self.trace or \"\") .. \"r\" end\n"
            + "function Mover:update(seconds) self.trace = (self.trace or \"\") .. \"u\"; self.last = \"update 2\" end";

    @Test
    void onReloadIsCalledOncePerEntityBeforeItsUpdate() throws Exception {
        Entity mover = start();
        Entity other = fixture.scripted("mover", 16, 0, 8, 8, MapProperties.EMPTY);
        fixture.world.update(TICK);

        reload(Second(TRACED));
        fixture.world.update(TICK);
        fixture.world.update(TICK);

        assertEquals("ruu", get(mover, "trace"));
        assertEquals("ruu", get(other, "trace"));
        assertEquals("1", get(mover, "inits"), "init is not run again");
        assertRunning(mover);
    }

    @Test
    void anErrorInOnReloadDisables() throws Exception {
        Entity mover = start();

        reload(Second("function Mover:onReload() error(\"no reload\") end"));
        fixture.world.update(TICK);

        fixture.assertDisabled(mover, "scripts/mover.lua:9: no reload");
        assertEquals(1, type().disabled);
    }

    @Test
    void aDisabledEntityRunsAgainWithTheNewVersion() throws Exception {
        Entity mover = start(First("function Mover:update(seconds) error(\"broken\") end"));
        ScriptComponent script = mover.component(ScriptComponent.class);
        assertTrue(script.isDisabled());
        assertEquals(1, type().disabled);
        fixture.logs.clear();

        reload(Second(TRACED));
        fixture.world.update(TICK);

        assertRunning(mover);
        assertEquals(0, type().disabled);
        assertEquals("1", get(mover, "inits"), "its init had ended: not run again");
        assertEquals("ru", get(mover, "trace"));
    }

    @Test
    void anEntityWhoseInitFailedRunsItAgain() throws Exception {
        Entity mover = start(First("function Mover:init() error(\"no init\") end"));
        assertTrue(mover.component(ScriptComponent.class).isDisabled());
        fixture.logs.clear();

        reload(Second(TRACED));
        fixture.world.update(TICK);

        assertRunning(mover);
        assertEquals("1", get(mover, "inits"));
        assertEquals("u", get(mover, "trace"), "init in place of onReload");
    }

    @Test
    void anEntityRefusedAtItsAdditionRunsTheNewVersion() throws Exception {
        Entity mover = start(First("function Mover:y() end"));
        assertTrue(mover.component(ScriptComponent.class).isDisabled());
        fixture.logs.clear();

        reload(SECOND);
        fixture.world.update(TICK);

        assertRunning(mover);
        assertEquals("1", get(mover, "inits"));
        assertEquals("update 2", get(mover, "last"));
    }

    @Test
    void aRestartRunsInitAgainForEveryEntity() throws Exception {
        Entity mover = start();
        fixture.scripts.restart(type().data);

        reload(Second(TRACED));
        fixture.world.update(TICK);

        assertEquals("2", get(mover, "inits"));
        assertEquals("u", get(mover, "trace"), "init in place of onReload");
        assertRunning(mover);

        // Once
        reload(Second(TRACED + "\n"));
        fixture.world.update(TICK);
        assertEquals("2", get(mover, "inits"));
    }

    @Test
    void aCallOfTheGameBeforeTheUpdateLeavesTheReloadStepToTheUpdate() throws Exception {
        Entity mover = start();

        reload(Second(TRACED));

        assertFalse(has(mover, "trace"), "no onReload out of the update");
        fixture.world.update(TICK);
        assertEquals("ru", get(mover, "trace"));
        assertRunning(mover);
    }

    @Test
    void aRestartOfAVersionRefusedDoesNotWaitForTheNextOne() throws Exception {
        Entity mover = start();
        fixture.scripts.restart(type().data);

        reload(SECOND.replace("return Mover\n", "return Mover end\n"));
        fixture.world.update(TICK);
        reload(Second(TRACED));
        fixture.world.update(TICK);

        assertEquals("1", get(mover, "inits"), "no init again");
        assertEquals("ru", get(mover, "trace"), "onReload, then update");
        assertRunning(mover);
    }

    @Test
    void theComponentsDeclaredAreMadeAgainWhenTheyChange() throws Exception {
        Entity mover = start(First("Mover.components = { body = { gravity = 0 } }"));
        ArcadeBodyComponent body = mover.component(ArcadeBodyComponent.class);
        assertNotNull(body);
        body.body().setVelocity(5, -3);

        // The same components: kept
        reload(Second("Mover.components = { body = { gravity = 0 } }"));
        fixture.world.update(TICK);
        assertSame(body, mover.component(ArcadeBodyComponent.class));

        reload(Second("Mover.components = { body = { gravity = 0, pushable = true } }"));
        fixture.world.update(TICK);

        ArcadeBodyComponent made = mover.component(ArcadeBodyComponent.class);
        assertNotSame(body, made);
        assertTrue(made.body().isPushable());
        assertEquals(5, made.body().velocityX(), 1e-6);
        assertEquals(-3, made.body().velocityY(), 1e-6);
        assertEquals(0, mover.x(), 1e-6, "the entity stays");
        assertEquals(1, mover.components().stream().filter(c -> c instanceof ArcadeBodyComponent).count());
        assertRunning(mover);

        // No more components: removed
        reload(SECOND);
        fixture.world.update(TICK);
        assertNull(mover.component(ArcadeBodyComponent.class));
    }

    // The file saved with a wrong value, twice, then corrected
    @Test
    void aBodyKeepsItsVelocityAcrossRefusedDeclarations() throws Exception {
        Entity mover = start(First("Mover.components = { body = { gravity = 0 } }"));
        mover.component(ArcadeBodyComponent.class).body().setVelocity(5, -3);

        for (int i = 0; i < 2; ++i) {
            reload(Second("Mover.components = { body = { gravity = \"heavy\" } }"));
            fixture.world.update(TICK);
            assertTrue(fixture.errors().contains("gravity"), fixture.errors());
            assertTrue(mover.component(ScriptComponent.class).isDisabled());
            assertNull(mover.component(ArcadeBodyComponent.class));
        }

        reload(Second("Mover.components = { body = { gravity = 0 } }"));
        fixture.world.update(TICK);
        ArcadeBodyComponent made = mover.component(ArcadeBodyComponent.class);
        assertFalse(mover.component(ScriptComponent.class).isDisabled());
        assertEquals(5, made.body().velocityX(), 1e-6);
        assertEquals(-3, made.body().velocityY(), 1e-6);
    }

    @Test
    void aVersionAcceptedWithoutBodyForgetsTheVelocity() throws Exception {
        Entity mover = start(First("Mover.components = { body = { gravity = 0 } }"));
        mover.component(ArcadeBodyComponent.class).body().setVelocity(5, -3);

        reload(Second("Mover.components = { body = { gravity = \"heavy\" } }"));
        fixture.world.update(TICK);
        reload(SECOND);
        fixture.world.update(TICK);
        assertNull(mover.component(ArcadeBodyComponent.class));

        reload(Second("Mover.components = { body = { gravity = 0 } }"));
        fixture.world.update(TICK);
        ArcadeBodyComponent made = mover.component(ArcadeBodyComponent.class);
        assertEquals(0, made.body().velocityX(), 1e-6);
        assertEquals(0, made.body().velocityY(), 1e-6);
    }

    @Test
    void theBoxesDeclaredKeptKeepTheirStateTheBoxesMadeAgainLoseIt() throws Exception {
        String boxes = "Mover.components = { hurtbox = { invincibleTime = 5 }, hitbox = { box = {8, 0, 8, 8} } }";
        Entity mover = start(First(boxes));
        Hurtbox hurtbox = mover.component(Hurtbox.class);
        Hitbox hitbox = mover.component(Hitbox.class);
        assertNotNull(hurtbox);
        assertNotNull(hitbox);
        hurtbox.setInvincible(5);

        // The same boxes: kept, their invincibility going on
        reload(Second(boxes));
        fixture.world.update(TICK);
        assertSame(hurtbox, mover.component(Hurtbox.class));
        assertSame(hitbox, mover.component(Hitbox.class));
        assertTrue(hurtbox.isInvincible());

        // Changed: made again, the invincibility lost, the hitbox listed once
        reload(Second("Mover.components = { hurtbox = { invincibleTime = 2 }, hitbox = { box = {8, 0, 8, 8} } }"));
        fixture.world.update(TICK);
        Hurtbox made = mover.component(Hurtbox.class);
        assertNotSame(hurtbox, made);
        assertFalse(made.isInvincible());
        assertEquals(2, made.invincibleTime(), 1e-6);
        assertEquals(1, fixture.world.combat().hurtboxes().size());
        assertEquals(1, fixture.world.combat().hitboxes().size());
        assertRunning(mover);
    }
}
