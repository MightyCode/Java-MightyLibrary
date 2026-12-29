package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import io.github.mightycode.mightylib.scripting.IScriptFunction;
import io.github.mightycode.mightylib.test.MightyTest;
import io.github.mightycode.mightylib.test.TestEngine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.function.Consumer;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/*
 * The declarable tiles of a script in an engine without window (no renderer, the same calls): its fields, each refusal
 * at the line of the components; the texture of its tile set sent to the card although a batch lists it with "gpu":
 * false, by the batch of the script and by a map whose object names the script.
 */
class TilesDeclarationTest {
    static EngineConfig config(Resources.LoadingMethod method) {
        return new EngineConfig()
                .setResourcesFolder(Paths.get("src", "test", "resources", "tiles-component").toString())
                .setResourcesLoadingMethod(method).setPixelsPerUnit(16).addPlugin(new IPlugin() {
                    @Override
                    public String namespace() {
                        return "tilescomponent";
                    }

                    @Override
                    public void register(EngineRegistry registry) {
                        registry.resources().add(new TileSetLoader()).add(new TileMapLoader());
                        Tiled.register(registry);
                    }
                });
    }

    // The code run in an engine that loaded everything, with a world
    private static void inWorld(TestEngine engine, Consumer<EntityWorld> test) {
        engine.loadUntilDone();
        engine.run(() -> {
            EntityWorld world = new EntityWorld();
            try {
                test.accept(world);
            } finally {
                world.clear();
            }
        });
    }

    static Entity scripted(EntityWorld world, String script, float x, float y, float width, float height) {
        Entity entity = new Entity(script).setBox(x, y, width, height);
        entity.add(new ScriptComponent(script));
        world.add(entity);
        return entity;
    }

    // Calls a function of the script of the entity, numbers and booleans as arguments
    static IScriptCall call(Entity entity, String name, int results, Object... arguments) {
        ScriptComponent script = entity.component(ScriptComponent.class);
        IScriptFunction function = script.function(name);
        assertNotNull(function, name + ": " + script.failure());
        IScriptCall call = function.call().arg(script.self());
        for (Object argument : arguments) {
            if (argument instanceof Boolean)
                call.arg((boolean) argument);
            else
                call.arg(((Number) argument).doubleValue());
        }
        assertTrue(call.invoke(results), name);
        return call;
    }

    @Test
    void withoutWindowTheSameCalls() {
        try (TestEngine engine = MightyTest.headless(config(new Resources.AllResourcesMethod())).start()) {
            inWorld(engine, world -> {
                Entity shaft = scripted(world, "tiles/shaft", 2, 3, 2, 5);
                TilesComponent tiles = shaft.component(TilesComponent.class);
                assertNotNull(tiles, shaft.component(ScriptComponent.class).failure());
                assertNull(tiles.renderer());
                assertEquals(2, tiles.width(), "the size of the entity");
                shaft.setSize(2, 8);
                assertEquals(8, tiles.height(), "read again");

                call(shaft, "cutBelow", 0, 5);
                call(shaft, "cutAll", 0, 1, 2, 3, 4);
                call(shaft, "whole", 0);
                assertFalse(call(shaft, "show", 1, false).bool(0));
                assertFalse(tiles.isVisible());
                assertTrue(call(shaft, "show", 1, true).bool(0));
                call(shaft, "resize", 0, 3, 4, 1, -1);
                assertEquals(3, tiles.width());
                assertEquals(4, tiles.height());
                call(shaft, "whiten", 0);
                world.update(0.1f);
                world.draw();
            });
        }
    }

    private void refused(TestEngine engine, EntityWorld world, String script, String message) {
        engine.expectProblem(ELogLevel.ERROR, Pattern.quote("scripts/" + script + ".lua:2: components.tiles: "
                + message));
        Entity entity = scripted(world, script, 0, 0, 1, 1);
        ScriptComponent component = entity.component(ScriptComponent.class);
        assertTrue(component.isDisabled(), script);
        assertTrue(component.failure().contains("components.tiles: " + message), component.failure());
        assertNull(entity.component(TilesComponent.class));
    }

    private static final String[][] REFUSED = {
            {"noset", "tiles = {1}", "set: the name of a set of animations is required"},
            {"unknownset", "set = \"no\" .. \"where\", tiles = {1}", "set: no set of animations 'nowhere'"},
            {"notiles", "set = \"kitTiles\"", "tiles: a list of tiles is required"},
            {"emptylist", "set = \"kitTiles\", tiles = {}", "tiles: "},
            {"onlyempty", "set = \"kitTiles\", tiles = {-1, -1}", "tiles: a pattern has at least one tile"},
            {"halftile", "set = \"kitTiles\", tiles = {1.5}", "tiles: integers expected, got 1.5"},
            {"unknowntile", "set = \"kitTiles\", tiles = {8}", "tiles: no tile 8 in the set kitTiles, of 8 tiles"},
            {"columns", "set = \"kitTiles\", tiles = {1, 2, 3}, columns = 2",
                    "tiles: 3 tiles do not fill rows of 2 columns"},
            {"nocolumn", "set = \"kitTiles\", tiles = {1, 2, 3}, columns = 0", "columns: at least 1 column, got 0"},
            {"threeborders", "set = \"kitTiles\", tiles = {1, 2, 3}, borders = {1, 0, 1}",
                    "borders: 4 numbers {left, top, right, bottom}, got 3"},
            {"allborders", "set = \"kitTiles\", tiles = {1, 2}, borders = {1, 0, 1, 0}",
                    "borders: borders of 1 and 1 columns leave no tile"},
            {"offset", "set = \"kitTiles\", tiles = {1}, offset = {1}", "offset: 2 numbers {x, y}, got 1"},
            {"size", "set = \"kitTiles\", tiles = {1}, size = {1, -2}", "size: a size of at least 0 expected"},
    };

    @Test
    void theFieldsAndWhatIsRefused(@TempDir Path folder) throws IOException {
        Path scripts = Files.createDirectories(folder.resolve("scripts/refused"));
        for (String[] refused : REFUSED)
            Files.write(scripts.resolve(refused[0] + ".lua"), ("local Thing = {}\nThing.components = { tiles = { "
                    + refused[1] + " } }\nreturn Thing\n").getBytes(StandardCharsets.UTF_8));
        Files.write(scripts.resolve("full.lua"), ("local Thing = {}\nThing.components = { tiles = { set = "
                + "\"kitTiles\", tiles = {0, 1, 2, 4, 5, -1}, columns = 3, borders = {1, 1, 1, 0}, offset = {1, -2}, "
                + "size = {5, 6} } }\nreturn Thing\n").getBytes(StandardCharsets.UTF_8));

        try (TestEngine engine = MightyTest.headless(config(new Resources.AllResourcesMethod())).addSource(folder)
                .start()) {
            inWorld(engine, world -> {
                Entity full = scripted(world, "refused/full", 0, 0, 1, 1);
                TilesComponent tiles = full.component(TilesComponent.class);
                assertNotNull(tiles, full.component(ScriptComponent.class).failure());
                assertEquals(5, tiles.width());
                assertEquals(6, tiles.height());
                for (String[] refused : REFUSED)
                    refused(engine, world, "refused/" + refused[0], refused[2]);
            });
        }
    }

    // ---- The texture of the tiles ----

    private static int requests(TestEngine engine) {
        return engine.glElementRequests()
                .getOrDefault(engine.resources().getResource(TextureData.class, "kitTilesSheet"), 0);
    }

    // Its texture listed without its GL element, then what holds the script
    private static void sentWith(String batch) {
        EngineConfig config = config(new Resources.BatchResourcesMethod("start"));
        try (TestEngine engine = MightyTest.headless(config).start().loadUntilDone()) {
            Resources resources = engine.resources();
            engine.run(() -> resources.loadBatch("sheet"));
            engine.loadUntilDone();
            assertTrue(resources.getResource(TextureData.class, "kitTilesSheet").isLoaded());
            assertEquals(0, requests(engine), "\"gpu\": false");

            engine.run(() -> resources.loadBatch(batch));
            engine.loadUntilDone();
            assertTrue(resources.getResource(AnimationSetData.class, "kitTiles").isLoaded(),
                    "loaded with the script that names it");
            assertTrue(requests(engine) > 0, "drawn by the script");
            assertTrue(resources.isBatchReady(batch));
        }
    }

    @Test
    void theTextureIsSentWithTheBatchOfTheScript() {
        sentWith("script");
    }

    @Test
    void theTextureIsSentWithTheMapThatNamesTheScript() {
        sentWith("room");
    }
}
