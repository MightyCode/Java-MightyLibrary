package io.github.mightycode.mightylib.resources;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.graphics.text.FontFace;
import io.github.mightycode.mightylib.graphics.text.FontLoader;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledMapReader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledTileSetReader;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectLoader;
import io.github.mightycode.mightylib.resources.script.ScriptData;
import io.github.mightycode.mightylib.resources.script.ScriptDataLoader;
import io.github.mightycode.mightylib.resources.source.ClasspathSource;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.scripting.internal.LuaScriptService;
import io.github.mightycode.mightylib.scripting.internal.ScriptTestAccess;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * What each type of the library draws, held with it: the GL elements asked by an owner that only holds the data (the
 * batches take theirs the same way), all given back with it.
 */
@ExtendWith(BareEngineExtension.class)
class DrawnDependenciesTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;
    private static final String OWNER = "scene";

    @TempDir
    Path folder;

    private LuaScriptService scripts;
    private Resources resources;
    private ResourcesGLElementsTest.FakeSink sink;

    @BeforeEach
    void setUp() throws IOException {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        write("animations/hero.anim", "{\"texture\":\"icons\",\"clips\":{\"still\":{\"frames\":"
                + "[{\"rect\":[0,0,8,8],\"duration\":1}]}}}");
        write("particles/dust.particles", "{\"emitters\":{\"grain\":{\"burst\":2,\"lifetime\":1,"
                + "\"texture\":\"blocks\"}}}");
        // Each creates the other
        write("scripts/chief.lua", "local fight = require(\"fight\")\nlocal Chief = {}\n"
                + "function Chief.call(self)\nspawn(\"minion\")\nend\nreturn Chief\n");
        write("scripts/minion.lua", "local Minion = {}\nMinion.components = {sprite = {set = \"hero\"}}\n"
                + "function Minion.call(self)\nspawn(\"chief\")\nend\nreturn Minion\n");
        write("scripts/fight.lua", "local fight = {}\nfunction fight.hit(self)\nburst(\"dust\")\nend\nreturn fight\n");

        scripts = ScriptTestAccess.open();
        resources = new Resources(new Resources.BatchResourcesMethod("unused"), 2, ResourceSources.builder()
                .add("engine", new ClasspathSource(getClass().getClassLoader(), "assets/mightylib/"))
                .add(ResourceSources.GAME_OWNER, new FolderSource(TestFiles.path("tiled")))
                .add("test", new FolderSource(folder)).build(),
                List.of(new TextureDataLoader(), new FontLoader(), new TileSetLoader(), new TileMapLoader(),
                        new AnimationSetLoader(), new ParticleEffectLoader(), new ScriptDataLoader(() -> scripts)),
                ResourceReaders.of(readers()));
        sink = new ResourcesGLElementsTest.FakeSink();
        resources.setGLElementSink(sink);
        resources.init();
        scripts.setRequire(name -> ScriptData.Require(resources, name));
    }

    private static List<IResourceReader<?>> readers() {
        List<IResourceReader<?>> readers = new ArrayList<>(LibraryLoaders.readers());
        readers.add(new TiledTileSetReader());
        readers.add(new TiledMapReader());
        return readers;
    }

    @AfterEach
    void tearDown() {
        resources.unload();
        scripts.terminate();
    }

    private void write(String path, String content) throws IOException {
        Path file = folder.resolve(path);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    private void pump() throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!resources.finishedCurrentLoading()) {
            if (System.currentTimeMillis() > end)
                fail("Still loading after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
    }

    // Held, asserted, then given back
    private void whileHeld(Class<? extends DataType> type, String name, Runnable assertions) throws InterruptedException {
        resources.reference(type, name, OWNER);
        pump();
        assertTrue(resources.getResource(type, name).isLoaded(), name);
        assertions.run();

        resources.releaseAll(OWNER);
        pump();
        sink.assertAllReleased();
        assertTrue(resources.getResource(type, name).glElementHolds.isEmpty());
        assertFalse(resources.getResource(type, name).isLoaded());
    }

    // Once by the owner, its element asked with its urgency
    private void assertHeld(Class<? extends DataType> type, String name) {
        assertEquals(1, resources.getResource(type, name).glElementHolds.size(), name);
        assertTrue(sink.urgent(name) > 0, name);
    }

    private void assertNotHeld(String texture, String reason) {
        DataType data = resources.getResource(TextureData.class, texture);
        assertTrue(data.glElementHolds.isEmpty(), reason);
    }

    @Test
    void aSetOfAnimationsHoldsItsTexture() throws Exception {
        whileHeld(AnimationSetData.class, "hero", () -> assertHeld(TextureData.class, "icons"));
    }

    @Test
    void anEffectHoldsTheTextureOfItsParticles() throws Exception {
        whileHeld(ParticleEffectData.class, "dust", () -> assertHeld(TextureData.class, "blocks"));
    }

    // The atlas is a data of the font, declared by its read: another read (after an unload) declares it again
    @Test
    void aFontHoldsItsAtlas() throws Exception {
        for (int i = 0; i < 2; ++i) {
            whileHeld(FontFace.class, "engineSansBold", () -> {
                DataType atlas = resources.getResource(FontFace.class, "engineSansBold").getTexture();
                assertTrue(atlas.isLoaded());
                assertEquals(1, atlas.glElementHolds.size());
            });
        }
    }

    @Test
    void aFontOfAnUnknownTextureNamesBoth() throws IOException {
        write("textures/fonts/fonts.json", "{\"fonts\":{\"title\":{\"texture\":\"tilte\",\"info\":\"title.fnt\"}}}");
        Resources other = new Resources(new Resources.BatchResourcesMethod("unused"), 2,
                ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(TestFiles.path("tiled")))
                        .add("test", new FolderSource(folder)).build(), List.of(new TextureDataLoader(), new FontLoader()));
        String message = assertThrows(IllegalArgumentException.class, other::init).getMessage();
        assertTrue(message.contains("title") && message.contains("tilte"), message);
    }

    // Through the script it creates, which creates it, and the module it requires
    @Test
    void aScriptHoldsWhatTheScriptsItReachesDraw() throws Exception {
        for (String script : new String[]{"chief", "minion"}) {
            whileHeld(ScriptData.class, script, () -> {
                assertHeld(AnimationSetData.class, "hero");
                assertHeld(TextureData.class, "icons");
                assertHeld(ParticleEffectData.class, "dust");
                assertHeld(TextureData.class, "blocks");
            });
        }
    }

    // The tiles are drawn from the atlas of the map (its own GL element)
    @Test
    void aMapDoesNotHoldTheImagesOfItsTileSets() throws Exception {
        whileHeld(TileMap.class, "embedded", () -> {
            assertHeld(TileMap.class, "embedded");
            assertTrue(resources.getResource(TextureData.class, "icons").isLoaded());
            assertNotHeld("icons", "a tile set written in the map");
        });
        whileHeld(TileMap.class, "plain64", () -> {
            assertTrue(resources.getResource(TextureData.class, "blocks").isLoaded());
            assertNotHeld("blocks", "an external tile set");
        });
    }

    // The same image is the one of the tile set and of visible image layers; the other layer is hidden
    @Test
    void aMapHoldsTheImagesOfItsVisibleLayers() throws Exception {
        whileHeld(TileMap.class, "images", () -> {
            assertHeld(TextureData.class, "blocks");
            assertNotHeld("icons", "a hidden layer");
        });
    }
}
