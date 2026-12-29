package io.github.mightycode.mightylib.physics.arcade;

import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.TICK;
import static io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2DTest.steps;
import static org.junit.jupiter.api.Assertions.*;

class TileMapArcadeGridTest {
    private static final int SOLID_TILE = 7;
    private static final int ONE_WAY_TILE = 3;

    private static EArcadeCell kind(int tile) {
        if (tile == SOLID_TILE)
            return EArcadeCell.SOLID;
        if (tile == ONE_WAY_TILE)
            return EArcadeCell.ONE_WAY;
        return tile == 99 ? null : EArcadeCell.EMPTY;
    }

    // A map of 10 x 8 tiles, three layers: "Back" (layer 0), "Front" (layers 1 and 2), every tile empty
    private static TileMap map() {
        TileSet tileSet = new TileSet("set", "set.tileset");
        tileSet.setTilesNumberAxis(100, 1);
        TileMap map = new TileMap("map", "map.tilemap");
        map.addTileset(tileSet, 0);
        Vector2i size = new Vector2i(10, 8);
        TileLayer[] layers = new TileLayer[3];
        for (int i = 0; i < layers.length; ++i) {
            layers[i] = new TileLayer(size);
            for (int y = 0; y < size.y; ++y) {
                for (int x = 0; x < size.x; ++x)
                    layers[i].setTileType(x, y, -1);
            }
        }
        map.setInformation(size, layers, new String[]{"Back", "Front"}, new int[]{0, 1});
        return map;
    }

    // A cell keeps the size of a tile in world units: tiles of 16 pixels at 16 per unit and of 32 at 32 per unit are
    // one unit, the cells of a world at 16 pixels per unit
    @Test
    void cellSizeKeepsTheTilesInWorldUnits() {
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(16);
        TileMap low = map();
        low.setTileSize(16, 16);
        low.setProperties(MapProperties.builder().integer("pixelsPerUnit", 16).build());
        TileMap high = map();
        high.setTileSize(32, 32);
        high.setProperties(MapProperties.builder().integer("pixelsPerUnit", 32).build());

        assertEquals(16, TileMapArcadeGrid.CellSizeOf(low, world));
        assertEquals(16, TileMapArcadeGrid.CellSizeOf(high, world));
        world.setPixelsPerUnit(1);
        assertEquals(1, TileMapArcadeGrid.CellSizeOf(high, world));

        // Without the property: the project (1 without engine), the tile is 32 units
        TileMap project = map();
        project.setTileSize(32, 32);
        assertEquals(32, TileMapArcadeGrid.CellSizeOf(project, world));
    }

    private static List<String> warningsOf(Runnable action) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            action.run();
        } finally {
            Logger.RemoveListener(listener);
        }
        return warnings;
    }

    // The cells stay on the grid of the map: a layer read that is drawn elsewhere is reported once, by its name
    @Test
    void aLayerWithAnOffsetOrAParallaxReported() {
        Vector2i size = new Vector2i(1, 1);
        TileLayer plain = new TileLayer(size, new MapLayer.Attributes().id(1).name("Ground").opacity(0.5f));
        TileLayer offset = new TileLayer(size, new MapLayer.Attributes().id(2).name("Ledges").offset(4, 0));
        TileLayer parallax = new TileLayer(size, new MapLayer.Attributes().id(3).name("Hills").parallax(0.5f, 1));
        TileMap map = new TileMap("room", "room.tmj");
        TileMapInstance tiles = new TileMapInstance(map);
        String category = TileLayer.DEFAULT_CATEGORY_NAME;

        // A map not loaded yet: at the first cell read
        TileMapArcadeGrid early = new TileMapArcadeGrid(tiles, category, 1, 16, TileMapArcadeGridTest::kind);
        map.setLayers(size, List.of(plain, offset, parallax));
        List<String> late = warningsOf(() -> {
            early.cell(0, 0);
            early.cell(0, 0);
        });
        assertEquals(1, late.size(), late.toString());
        assertTrue(late.get(0).contains("tile layer 2 Ledges ignores its offset"), late.get(0));

        List<String> several = warningsOf(() ->
                TileMapArcadeGrid.ofTileRule(tiles, 16, properties -> EArcadeCell.SOLID, 0, 1, 2, 9));
        assertEquals(2, several.size(), several.toString());
        assertTrue(several.get(1).contains("3 Hills"), several.get(1));
        assertEquals(List.of(), warningsOf(() ->
                new TileMapArcadeGrid(tiles, category, 0, 16, TileMapArcadeGridTest::kind)));
    }

    // A tile that is not a whole number of physics pixels: rounded, reported
    @Test
    void cellSizeNotAWholeNumberOfPixelsReported() {
        TileMap map = map();
        map.setTileSize(16, 16);
        map.setProperties(MapProperties.builder().integer("pixelsPerUnit", 16).build());
        ArcadeWorld2D world = new ArcadeWorld2D().setPixelsPerUnit(2.5f);

        List<String> warnings = warningsOf(() -> assertEquals(3, TileMapArcadeGrid.CellSizeOf(map, world)));
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("2.5 physics pixels"), warnings.get(0));
    }

    @Test
    void readsItsLayerOnly() {
        TileMapInstance map = new TileMapInstance(map());
        TileMapArcadeGrid grid = new TileMapArcadeGrid(map, "Front", 1, 16, TileMapArcadeGridTest::kind);
        map.setTileType(2, 3, 4, SOLID_TILE);
        map.setTileType(1, 4, 4, SOLID_TILE);
        map.setTileType(0, 5, 4, SOLID_TILE);
        map.setTileType(2, 6, 4, ONE_WAY_TILE);
        map.setTileType(2, 7, 4, 99);

        assertEquals(10, grid.columns());
        assertEquals(8, grid.rows());
        assertEquals(16, grid.cellSize());
        assertEquals(EArcadeCell.SOLID, grid.cell(3, 4));
        assertEquals(EArcadeCell.EMPTY, grid.cell(4, 4), "other layer of the category");
        assertEquals(EArcadeCell.EMPTY, grid.cell(5, 4), "other category");
        assertEquals(EArcadeCell.ONE_WAY, grid.cell(6, 4));
        assertEquals(EArcadeCell.EMPTY, grid.cell(7, 4), "null kind");
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 0));
    }

    @Test
    void outsideTheMap() {
        TileMapArcadeGrid grid = new TileMapArcadeGrid(new TileMapInstance(map()), "Back", 0, 16, TileMapArcadeGridTest::kind);
        assertEquals(EArcadeCell.EMPTY, grid.cell(-1, 0));
        assertEquals(EArcadeCell.EMPTY, grid.cell(10, 0));
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 8));
        grid.setOutside(EArcadeCell.SOLID);
        assertEquals(EArcadeCell.SOLID, grid.cell(0, -1));
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 0));
    }

    @Test
    void mapWithoutContentHasNoCell() {
        TileMap empty = new TileMap("empty", "empty.tilemap");
        TileMapArcadeGrid grid = new TileMapArcadeGrid(new TileMapInstance(empty), "Back", 0, 16, TileMapArcadeGridTest::kind);
        assertEquals(0, grid.columns());
        assertEquals(EArcadeCell.EMPTY, grid.cell(0, 0));
    }

    @Test
    void unknownCategoryOrLayer() {
        TileMapInstance map = new TileMapInstance(map());
        assertThrows(IllegalStateException.class,
                () -> new TileMapArcadeGrid(map, "Middle", 0, 16, TileMapArcadeGridTest::kind).cell(0, 0));
        assertThrows(IllegalStateException.class,
                () -> new TileMapArcadeGrid(map, "Back", 1, 16, TileMapArcadeGridTest::kind).cell(0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> new TileMapArcadeGrid(map, "Back", -1, 16, TileMapArcadeGridTest::kind));
        assertThrows(IllegalArgumentException.class,
                () -> new TileMapArcadeGrid(map, "Back", 0, 0, TileMapArcadeGridTest::kind));
    }

    @Test
    void tileChangedActsAtTheNextStep() {
        TileMapInstance map = new TileMapInstance(map());
        for (int x = 0; x < 10; ++x)
            map.setTileType(0, x, 7, SOLID_TILE);
        TileMapArcadeGrid grid = new TileMapArcadeGrid(map, "Back", 0, 16, TileMapArcadeGridTest::kind);
        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
        ArcadeBody body = world.createActor(36, 0, 8, 8);

        steps(world, 60, TICK);
        assertEquals(104, body.pixelY(), "on the row 7");

        // The tile under the body becomes a one-way tile, then empty: it falls to the bottom of the map
        map.setTileType(0, 2, 7, ONE_WAY_TILE);
        world.step(TICK);
        assertTrue(body.isOnGround());
        map.setTileType(0, 2, 7, -1);
        steps(world, 60, TICK);
        assertTrue(body.pixelY() > 128, "fell out of the map: " + body.pixelY());
    }

    @Test
    void originAndCellSize() {
        TileMapInstance map = new TileMapInstance(map());
        for (int x = 0; x < 10; ++x)
            map.setTileType(0, x, 2, SOLID_TILE);
        TileMapArcadeGrid grid = new TileMapArcadeGrid(map, "Back", 0, 8, TileMapArcadeGridTest::kind)
                .setOrigin(100, -4);
        assertEquals(100, grid.originX());
        assertEquals(-4, grid.originY());
        assertSame(map, grid.tiles());

        ArcadeWorld2D world = new ArcadeWorld2D().setGravity(0, 1500).setGrid(grid);
        ArcadeBody body = world.createActor(110, -40, 4, 4);
        steps(world, 60, TICK);
        assertEquals(8, body.pixelY(), "on the row 2 of cells of 8 pixels, the grid 4 pixels up");
    }
}
