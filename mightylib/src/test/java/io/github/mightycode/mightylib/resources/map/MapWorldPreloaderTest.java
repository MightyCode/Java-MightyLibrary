package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.tiled.TiledMapReader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledTileSetReader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledWorldReader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The maps a preloader holds as the current map moves in the world of the tests (tiled/world/castle.world):
 * hall - cave - tower in a row, region-0-1 below hall, region-1-1 below cave (corner with hall).
 */
@ExtendWith(BareEngineExtension.class)
class MapWorldPreloaderTest {
    private static final long TIMEOUT_MILLISECONDS = 10_000;
    private Resources resources;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        WorkersTestAccess.ensureThreads(2);
        resources = new Resources(new Resources.BatchResourcesMethod("unused"), 2,
                ResourceSources.builder().add(ResourceSources.GAME_OWNER, new FolderSource(TestFiles.path("tiled")))
                        .build(),
                List.of(new TextureDataLoader(), new TileSetLoader(), new TileMapLoader(), new MapWorldLoader()),
                ResourceReaders.of(List.of(new TiledTileSetReader(), new TiledMapReader(), new TiledWorldReader())));
        resources.init();
    }

    private void pumpUntil(String what, BooleanSupplier condition) throws InterruptedException {
        long end = System.currentTimeMillis() + TIMEOUT_MILLISECONDS;
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > end)
                fail(what + " still not true after " + TIMEOUT_MILLISECONDS + " ms");
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
    }

    private MapWorldPreloader loaded(String current) throws InterruptedException {
        MapWorldPreloader preloader = new MapWorldPreloader(resources, "castle", "scene");
        preloader.setCurrent(current);
        assertEquals(Set.of(current), preloader.heldMaps(), "the world is not loaded yet");
        MapWorld world = resources.getResource(MapWorld.class, "castle");
        pumpUntil("the world loaded", world::isLoaded);
        preloader.update();
        return preloader;
    }

    private List<String> references(String map) {
        return DataTypeTestAccess.references(resources.getResource(TileMap.class, map));
    }

    private static Set<String> set(String... names) {
        return new HashSet<>(Arrays.asList(names));
    }

    @Test
    void theHeldMapsFollowTheCurrentOneWithAMarginOfOneStep() throws Exception {
        MapWorldPreloader preloader = loaded("hall");
        assertEquals(set("hall", "cave", "region-0-1"), new HashSet<>(preloader.heldMaps()));
        assertTrue(references("hall").contains("owner:scene/current"), references("hall").toString());
        assertTrue(references("cave").contains("preload:owner:scene"), references("cave").toString());
        assertFalse(references("cave").contains("owner:scene/current"));

        preloader.setCurrent("cave");
        assertEquals(set("hall", "cave", "region-0-1", "tower", "region-1-1"), new HashSet<>(preloader.heldMaps()));
        assertFalse(references("hall").contains("owner:scene/current"), "no longer the current map");
        assertTrue(references("cave").contains("owner:scene/current"));

        // region-0-1 is three steps from the tower: released; hall is two steps away: kept
        preloader.setCurrent("tower");
        assertEquals(set("hall", "cave", "tower", "region-1-1"), new HashSet<>(preloader.heldMaps()));
        assertFalse(resources.getResource(TileMap.class, "region-0-1").isReferenced());

        // Back: nothing taken again but the maps of depth 1 (none missing)
        preloader.setCurrent("cave");
        assertEquals(set("hall", "cave", "tower", "region-1-1"), new HashSet<>(preloader.heldMaps()));

        pumpUntil("the current map and its neighbours loaded", () -> preloader.isReady("cave")
                && preloader.isReady("hall") && preloader.isReady("tower") && preloader.isReady("region-1-1"));

        preloader.close();
        pumpUntil("everything released", () -> !anyLoaded());
        assertTrue(preloader.heldMaps().isEmpty());
        assertFalse(resources.getResource(MapWorld.class, "castle").isReferenced());
    }

    private boolean anyLoaded() {
        for (String name : resources.getResourceNames(TileMap.class)) {
            DataType map = resources.getResource(TileMap.class, name);
            if (map.isReferenced() || map.isLoaded())
                return true;
        }
        MapWorld world = resources.getResource(MapWorld.class, "castle");
        return world.isReferenced() || world.isLoaded();
    }

    @Test
    void theDepthAndTheMarginChangeWhatIsPreloaded() throws Exception {
        MapWorldPreloader preloader = loaded("hall");

        preloader.setDepth(2);
        assertEquals(set("hall", "cave", "region-0-1", "tower", "region-1-1"), new HashSet<>(preloader.heldMaps()));

        // Depth 0: the current map only is taken, the neighbours already held stay (one step of margin)
        preloader.setDepth(0);
        assertEquals(set("hall", "cave", "region-0-1"), new HashSet<>(preloader.heldMaps()));

        // A margin reaching the tower (320 px from the right edge of hall) makes it a neighbour of depth 0 + 1
        preloader.setDepth(1).setMargin(320);
        assertTrue(preloader.heldMaps().contains("tower"), preloader.heldMaps().toString());

        assertThrows(IllegalArgumentException.class, () -> preloader.setDepth(-1));
        assertThrows(IllegalArgumentException.class, () -> preloader.setMargin(-1));
        preloader.close();
    }

    @Test
    void aMapOutOfTheWorldIsHeldAlone() throws Exception {
        MapWorldPreloader preloader = loaded("hall");
        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        // Those of the preloader only: the workers may still read the maps around hall, and warn about their tile sets
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("neighbours"))
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            preloader.setCurrent("plain64");
            preloader.update();
            preloader.setCurrent("plain64");
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(Set.of("plain64"), preloader.heldMaps());
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).message().contains("castle"), warnings.toString());
        assertFalse(resources.getResource(TileMap.class, "hall").isReferenced(), "the previous map released");
        preloader.close();
    }

    @Test
    void aWorldReadAgainChangesTheNeighbours() throws Exception {
        MapWorldPreloader preloader = loaded("hall");
        assertEquals(set("hall", "cave", "region-0-1"), new HashSet<>(preloader.heldMaps()));

        // The tower moves below the hall: the new version of the file, swapped in as a hot reload does
        MapWorld world = resources.getResource(MapWorld.class, "castle");
        MapWorld copy = (MapWorld) DataTypeTestAccess.reloadCopy(world);
        List<MapWorld.Placement> placements = new ArrayList<>();
        placements.add(world.placement("hall"));
        placements.add(new MapWorld.Placement("tower", "world/sub/tower.tmj", 0, 180, 160, 360));
        copy.setPlacements(placements);
        DataTypeTestAccess.takeReloadedContent(world, copy);

        preloader.update();
        assertEquals(set("hall", "tower"), new HashSet<>(preloader.heldMaps()));
        preloader.close();
    }

    @Test
    void aClosedPreloaderHoldsNothing() throws Exception {
        MapWorldPreloader preloader = loaded("hall");
        preloader.close();
        preloader.close();

        preloader.setCurrent("cave");
        assertTrue(preloader.heldMaps().isEmpty());
        assertNull(preloader.current());
        pumpUntil("everything released", () -> !anyLoaded());
    }
}
