package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ScriptComponent;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import static org.junit.jupiter.api.Assertions.*;

// The garden, without window: the speed of the sprinkler changed by the command tweak, a new version of its file
// run by the command lua reload (fields and speed kept, onReload called, no init), then the command of the gardener
// that plants more sprinklers
class GardenScriptsTest {
    // The new version written above the script of the example: it goes up or down instead of sideways, counts its
    // reloads
    private static final String SECOND_VERSION = String.join("\n",
            "local T = tweaks.declare {",
            "    speed = { 2, min = 0, max = 10, step = 0.5, description = \"Units per second\" },",
            "    range = { 6, int = true, min = 1, max = 20, description = \"How far it goes, units\" },",
            "}",
            "local Sprinkler = {}",
            // Up for a new sprinkler: down for the one reloaded, whose init does not run again
            "function Sprinkler:init() self.dir = -1 end",
            "function Sprinkler:update(dt) self:moveBy(0, self.dir * T.speed * dt) end",
            "function Sprinkler:onReload() self.reloads = (self.reloads or 0) + 1 end",
            "function Sprinkler:reloadCount() return self.reloads end",
            "return Sprinkler",
            "");

    @TempDir
    Path above;

    private static CommandResult execute(TestEngine engine, String line) {
        CommandResult result = engine.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result);
        return result;
    }

    @Test
    void theSprinklerKeepsItsStateAcrossAReloadAndTheGardenerPlants() throws IOException {
        EngineConfig config = GardenScripts.config()
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                .setMaxCommandAccess(ECommandLevel.DEV)
                .setCommandAccess(ECommandLevel.DEV);
        try (TestEngine engine = MightyTest.headless(config).addSource(above).start()) {
            engine.run(() -> engine.resources().loadBatch("garden"));
            engine.loadUntilDone();

            EntityWorld world = engine.supply(() -> new EntityWorld("garden"));
            Entity sprinkler = engine.supply(() -> {
                Entity made = GardenScripts.place(world, "garden/sprinkler", 0, 0);
                GardenScripts.place(world, "garden/gardener", 10, 0);
                world.update(0);
                world.update(0.5f);
                return made;
            });
            assertEquals(1, sprinkler.x(), 1e-4f, "2 units per second, the default");

            execute(engine, "tweak set script.garden.sprinkler.speed 4");
            engine.run(() -> world.update(0.5f));
            assertEquals(3, sprinkler.x(), 1e-4f, "the tweak changed by hand");

            Path file = above.resolve("scripts/garden/sprinkler.lua");
            Files.createDirectories(file.getParent());
            Files.write(file, SECOND_VERSION.getBytes(StandardCharsets.UTF_8));
            CommandResult reload = execute(engine, "lua reload garden/sprinkler");
            assertEquals(1, reload.getData().getInt("entities"), reload.toString());
            engine.loadUntilDone();

            engine.run(() -> {
                world.update(0.5f);
                ScriptComponent script = sprinkler.component(ScriptComponent.class);
                assertFalse(script.isDisabled(), script.failure());
                assertEquals(3, sprinkler.x(), 1e-4f, "the new code: it no longer goes sideways");
                assertEquals(2, sprinkler.y(), 1e-4f, "self.dir kept (init not run), the speed changed by hand too");
                IScriptFunction reloads = script.function("reloadCount");
                assertNotNull(reloads);
                IScriptCall call = reloads.call().arg(script.self());
                assertTrue(call.invoke(1));
                assertEquals(1, call.integer(0), "onReload called once");
            });

            CommandResult plant = execute(engine, "garden:plant 2");
            assertEquals(2, plant.getData().getInt("asked"), plant.toString());
            execute(engine, "garden:plant cancel");
            execute(engine, "garden:plant 3");
            engine.run(() -> {
                world.update(0);
                assertEquals(5, world.size(), "the sprinkler, the gardener and the 3 sprinklers planted");
                world.clear();
                world.unregister();
            });
            assertTrue(engine.problems().isEmpty(), engine.problems().toString());
        }
    }
}
