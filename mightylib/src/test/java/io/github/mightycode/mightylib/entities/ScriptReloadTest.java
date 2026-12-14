package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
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

    @TempDir
    Path folder;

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
        write(FIRST);
        fixture = new ScriptedWorldFixture(folder, registry -> { });
        Entity mover = fixture.scripted("mover", 0, 0, 8, 8, MapProperties.EMPTY);
        fixture.world.update(TICK);
        assertEquals("update 1", get(mover, "last"));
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
}
