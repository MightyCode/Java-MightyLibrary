package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.LoaderTestAccess;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The command particles: the groups in text and in the data, an effect played without code, in the particles named or
// in the last ones, loaded first when nothing did; the names of the particles, no longer listed once unloaded
@ExtendWith(BareEngineExtension.class)
class ParticlesGenComTest {
    @TempDir
    Path folder;

    private Commands commands;

    private Resources resources;

    @BeforeEach
    void setUp() throws IOException, InterruptedException {
        MainThreadTestAccess.setCurrentAsMain();
        Engine engine = Engine.current();
        Path particles = Files.createDirectories(folder.resolve("particles"));
        Files.writeString(particles.resolve("chips.particles"),
                "{\"emitters\": {\"chips\": {\"burst\": 4, \"lifetime\": 3}}}");
        Files.writeString(particles.resolve("broken.particles"), "{\"emitters\": 3}");
        resources = new Resources(new Resources.BatchResourcesMethod("none"), 1,
                LoaderTestAccess.sources(folder), List.of(new ParticleEffectLoader()));
        resources.init();
        resources.addPreLoadedResource(new ParticleEffectData("spark",
                ParticleEffect.of(ParticleEmitter.builder().burst(3).capacity(8).build())));
        resources.addPreLoadedResource(new ParticleEffectData("fire",
                ParticleEffect.of(ParticleEmitter.builder().rate(3).build())));
        // Loaded by the ticks of the engine, as those of the files
        long end = System.currentTimeMillis() + 10_000;
        while (!(isLoaded("spark") && isLoaded("fire")) && System.currentTimeMillis() < end) {
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        assertTrue(isLoaded("spark") && isLoaded("fire"));
        commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new ParticlesGenCom(() -> engine, () -> resources),
                CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
    }

    private boolean isLoaded(String effect) {
        return resources.getResource(ParticleEffectData.class, effect).isLoaded();
    }

    private CommandResult run(String line) {
        CommandResult result = commands.execute(line);
        assertTrue(result.isSuccess(), line + ": " + result.getMessage());
        return result;
    }

    private void refused(String line, String expected) {
        CommandResult result = commands.execute(line);
        assertFalse(result.isSuccess(), line);
        assertTrue(result.getMessage().contains(expected), result.getMessage());
    }

    @Test
    void theGroupsInTextAndInTheData() {
        assertEquals("No particles", run("particles").getMessage());
        Particles2D particles = new Particles2D("rain");
        ParticleEffectData drop = new ParticleEffectData("drop", ParticleEffect.builder()
                .emitter("water", ParticleEmitter.builder().burst(5).capacity(4).layer(1)).build());
        particles.burst(drop, 0, 0, new ParticleOptions().layer(2).depth(1.5f));

        CommandResult result = run("particles");
        String[] lines = result.getMessage().split("\n");
        assertTrue(lines[0].startsWith("rain: 4 alive in 1 groups, 0 streams, 0 drawn, 1 refused, step "), lines[0]);
        assertEquals("  drop.water: layer 3, depth 1.5, world, 4 of 4 (peak 4, 1 refused)", lines[1]);
        JSONArray listed = result.getData().getJSONArray("particles");
        assertEquals(1, listed.length());
        JSONObject rain = listed.getJSONObject(0);
        assertEquals("rain", rain.getString("name"));
        assertEquals(4, rain.getInt("alive"));
        JSONObject group = rain.getJSONArray("groups").getJSONObject(0);
        assertEquals("drop", group.getString("effect"));
        assertEquals("water", group.getString("emitter"));
        assertEquals(3, group.getInt("layer"));
        assertEquals("world", group.getString("space"));
        assertEquals(4, group.getInt("capacity"));
        assertEquals(4, group.getInt("peak"));
        assertEquals(1, group.getLong("refused"));

        particles.unload();
        assertEquals("No particles", run("particles").getMessage());
        particles.burst(drop, 0, 0);
        assertEquals("rain", run("particles").getData().getJSONArray("particles").getJSONObject(0).getString("name"));
    }

    // The ticks of the engine until the command answers: its commands, its resources
    private CommandResult answer(CommandResult result) throws Exception {
        assertTrue(result.isDeferred(), result.getMessage());
        CompletableFuture<CommandResult> future = result.getDeferred();
        long end = System.currentTimeMillis() + 10_000;
        while (!future.isDone() && System.currentTimeMillis() < end) {
            resources.process(2);
            MainThreadTestAccess.processAll();
            commands.processPendingCommands();
            Thread.sleep(1);
        }
        return future.get(1, TimeUnit.SECONDS);
    }

    @Test
    void anEffectNothingLoadedIsLoadedFirst() throws Exception {
        refused("particles burst chips 1 2", "No particles nor world of entities");
        EntityWorld world = new EntityWorld("cave");
        try {
            CommandResult played = answer(commands.execute("particles burst chips 1 2"));
            assertEquals("Played at 1.0, 2.0 in cave: 4 more particles alive", played.getMessage());
            assertEquals(4, world.particles().aliveCount());

            // Kept: at once from now on
            assertFalse(commands.execute("particles burst chips 0 0").isDeferred());
            assertEquals(8, world.particles().aliveCount());

            CommandResult failed = answer(commands.execute("particles burst broken 0 0"));
            assertFalse(failed.isSuccess());
            assertTrue(failed.getMessage().contains("'broken' failed to load"), failed.getMessage());
        } finally {
            world.unregister();
        }
    }

    @Test
    void anEffectIsPlayedWithoutCode() {
        refused("particles burst spark 1 2", "No particles nor world of entities");
        EntityWorld world = new EntityWorld("cave");
        CommandResult result = run("particles burst spark 1 2");
        assertEquals("Played at 1.0, 2.0 in cave: 3 more particles alive", result.getMessage());
        assertEquals(3, world.particles().aliveCount());

        Particles2D other = new Particles2D("cave");
        assertEquals("cave#2", other.name());
        run("particles burst spark 0 0");
        assertEquals(3, other.aliveCount(), "in the last ones made");
        run("particles --in cave burst spark 0 0");
        assertEquals(6, world.particles().aliveCount());
        assertEquals(1, run("particles --in cave").getData().getJSONArray("particles").length());

        refused("particles burst fire 0 0", "emits without end");
        refused("particles burst nope 0 0", "No particle effect nope");
        refused("particles --in nowhere", "nowhere");
        world.unregister();
    }
}
