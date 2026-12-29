package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.map.TileShape;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// Tile layers of a map as an occluder grid: kinds from the properties of the tiles, zones as boxes, read live
@ExtendWith(BareEngineExtension.class)
class TileMapOccluderGridTest {
    // Tile types: a tile number x 16 (the low bits are the flips)
    static final int WALL = 0;
    static final int HALF = 16;
    static final int ROUND = 2 * 16;
    static final int DECORATION = 3 * 16;

    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    // Tile 0: opaque wall; 1: a bottom half zone, "Shape"; 2: a round zone, "Shape"; 3: decoration
    static TileSet tileSet() throws ReflectiveOperationException {
        TileSet tileSet = new TileSet("set", "set.tsj");
        tileSet.setTilesNumberAxis(4, 1);
        Field size = TileSet.class.getDeclaredField("tileSize");
        size.setAccessible(true);
        ((Vector2i) size.get(tileSet)).set(16, 16);
        tileSet.setTileParameters(true, true);

        tileSet.setTile(0, MapProperties.builder().bool("Opaque", true).build(), List.of());
        MapProperties shaped = MapProperties.builder().bool("Shape", true).build();
        tileSet.setTile(1, shaped, List.of(TileShape.box(EMapObjectShape.RECTANGLE, 0, 8, 16, 8, "half",
                MapProperties.EMPTY)));
        tileSet.setTile(2, shaped, List.of(TileShape.box(EMapObjectShape.ELLIPSE, 4, 4, 8, 8, "round",
                MapProperties.EMPTY)));
        tileSet.setTile(3, MapProperties.builder().bool("Opaque", false).string("Dense", "true").build(), List.of());
        return tileSet;
    }

    private static TileLayer layer(Vector2i size, int id) {
        TileLayer layer = new TileLayer(size, new MapLayer.Attributes().id(id));
        for (int y = 0; y < size.y; ++y)
            for (int x = 0; x < size.x; ++x)
                layer.setTileType(x, y, -1);
        return layer;
    }

    // 8 x 4 tiles of 16 pixels at 1 pixel per unit (no property): a front layer (0) over a back layer (1)
    static TileMapInstance map() throws ReflectiveOperationException {
        Vector2i size = new Vector2i(8, 4);
        TileMap map = new TileMap("room", "room.tmj");
        map.addTileset(tileSet(), 0);
        map.setTileSize(16, 16);
        map.setLayers(size, List.of(layer(size, 1), layer(size, 2)));
        return new TileMapInstance(map);
    }

    private static EOccluderCell rule(MapProperties properties) {
        if (properties.getBool("Opaque", false))
            return EOccluderCell.OPAQUE;
        return properties.getBool("Shape", false) ? EOccluderCell.BOXES : EOccluderCell.CLEAR;
    }

    @Test
    void propertyGivesTheOpaqueTiles() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 2, 1, WALL);
        map.setTileType(1, 3, 1, DECORATION);
        map.setTileType(1, 4, 1, HALF);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(map, 16, "Opaque", 1);

        assertEquals(8, grid.columns());
        assertEquals(4, grid.rows());
        assertEquals(16, grid.cellSize());
        assertEquals(EOccluderCell.OPAQUE, grid.cell(2, 1));
        assertEquals(EOccluderCell.CLEAR, grid.cell(3, 1), "Opaque false");
        assertEquals(EOccluderCell.CLEAR, grid.cell(4, 1), "no Opaque property");
        assertEquals(EOccluderCell.CLEAR, grid.cell(0, 0), "empty tile");
        assertEquals(EOccluderCell.CLEAR, grid.cell(-1, 1), "outside");
        assertEquals(EOccluderCell.CLEAR, grid.cell(8, 1), "outside");
    }

    @Test
    void ruleGivesTheZonesAsBoxes() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 1, 2, HALF);
        map.setTileType(1, 2, 2, WALL);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofTileRule(map, 8, TileMapOccluderGridTest::rule, 1);

        assertEquals(EOccluderCell.BOXES, grid.cell(1, 2));
        assertEquals(1, grid.boxCount(1, 2));
        int[] box = new int[4];
        grid.box(1, 2, 0, box);
        assertArrayEquals(new int[]{0, 4, 8, 4}, box, "the bottom half, scaled to the cell of 8 pixels");
        assertEquals(EOccluderCell.OPAQUE, grid.cell(2, 2));
        assertEquals(0, grid.boxCount(2, 2), "an opaque cell has no box");
        assertEquals(0.5f, grid.pixelsPerUnit(), 1e-6f, "8 pixels per tile, a tile of 16 units");
    }

    @Test
    void zoneThatIsNotARectangleWarnedOnce() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 1, 0, ROUND);
        map.setTileType(1, 5, 0, ROUND);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofTileRule(map, 16, TileMapOccluderGridTest::rule, 1);

        int[] box = new int[4];
        grid.box(5, 0, 0, box);
        assertEquals(1, grid.boxCount(1, 0));
        assertArrayEquals(new int[]{4, 4, 8, 8}, box, "its bounding box");
        grid.cell(1, 0);
        assertEquals(1, logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).count());
    }

    @Test
    void propertyThatIsNotABooleanWarnedOncePerTile() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 1, 0, DECORATION);
        map.setTileType(1, 5, 0, DECORATION);
        // "Dense" is the text "true" on the decoration tile: not opaque, and said once
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(map, 16, "Dense", 1);

        assertEquals(EOccluderCell.CLEAR, grid.cell(1, 0));
        assertEquals(EOccluderCell.CLEAR, grid.cell(5, 0));
        List<LogEntry> warnings = logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING)
                .collect(Collectors.toList());
        assertEquals(1, warnings.size());
        assertTrue(warnings.get(0).message().contains("Dense"), warnings.get(0).message());

        // A boolean property, true or false, or no property: nothing to say
        logs.clear();
        TileMapOccluderGrid.ofProperty(map, 16, "Opaque", 1).cell(1, 0);
        assertEquals(0, logs.stream().filter(entry -> entry.level() == ELogLevel.WARNING).count());
    }

    @Test
    void kindsOfTheTilesBuiltAgainWhenTheMapIsLoadedAgain() throws ReflectiveOperationException {
        TileMapInstance map = map();
        map.setTileType(1, 2, 1, WALL);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(map, 16, "Opaque", 1);
        assertEquals(EOccluderCell.OPAQUE, grid.cell(2, 1));

        // The properties of a tile type are read once per version of the map: its load or reload
        map.map().tileSetAtlas().getTileSet(0).setTile(0, MapProperties.builder().bool("Opaque", false).build(), List.of());
        assertEquals(EOccluderCell.OPAQUE, grid.cell(2, 1), "kept until the map is loaded again");
        DataTypeTestAccess.markLoaded(map.map());
        assertEquals(EOccluderCell.CLEAR, grid.cell(2, 1));
    }

    @Test
    void firstLayerWhoseTileIsNotClearWins() throws ReflectiveOperationException {
        TileMapInstance map = map();
        // A decoration in front of a wall: the wall stops the light
        map.setTileType(0, 3, 3, DECORATION);
        map.setTileType(1, 3, 3, WALL);
        // A half tile in front of a wall: its zone gives the cell
        map.setTileType(0, 4, 3, HALF);
        map.setTileType(1, 4, 3, WALL);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofTileRule(map, 16, TileMapOccluderGridTest::rule, 0, 1);

        assertEquals(EOccluderCell.OPAQUE, grid.cell(3, 3));
        assertEquals(EOccluderCell.BOXES, grid.cell(4, 3));
    }

    @Test
    void tileChangedSeenAtOnce() throws ReflectiveOperationException {
        TileMapInstance map = map();
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(map, 16, "Opaque", 1);
        assertEquals(EOccluderCell.CLEAR, grid.cell(6, 2));

        map.setTileType(1, 6, 2, WALL);
        assertEquals(EOccluderCell.OPAQUE, grid.cell(6, 2), "read live, nothing to rebuild");
        map.setTileType(1, 6, 2, -1);
        assertEquals(EOccluderCell.CLEAR, grid.cell(6, 2));
    }

    @Test
    void pixelsPerUnitFollowTheMap() throws ReflectiveOperationException {
        TileMapInstance map = map();
        // 16 pixel tiles at 1 pixel per unit (16 units), 32 pixel cells: 2 pixels of the grid per unit
        assertEquals(2f, TileMapOccluderGrid.ofProperty(map, 32, "Opaque", 1).pixelsPerUnit(), 1e-6f);
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(map, 16, "Opaque", 1).setOrigin(-8, 4);
        assertEquals(1f, grid.pixelsPerUnit(), 1e-6f, "the pixels of the map");
        assertEquals(-8, grid.originX());
        assertEquals(4, grid.originY());
    }

    @Test
    void mapWithoutContentHasNoCell() {
        TileMapOccluderGrid grid = TileMapOccluderGrid.ofProperty(new TileMapInstance(new TileMap("empty", "empty.tmj")), 16,
                "Opaque", 0);
        assertEquals(0, grid.columns());
        assertEquals(EOccluderCell.CLEAR, grid.cell(0, 0));
    }

    @Test
    void invalidArguments() throws ReflectiveOperationException {
        TileMapInstance map = map();
        assertThrows(IllegalArgumentException.class, () -> TileMapOccluderGrid.ofProperty(map, 0, "Opaque", 1));
        assertThrows(IllegalArgumentException.class, () -> TileMapOccluderGrid.ofProperty(map, 16, "Opaque"));
        assertThrows(IllegalArgumentException.class, () -> TileMapOccluderGrid.ofProperty(map, 16, "Opaque", -1));
        assertThrows(NullPointerException.class, () -> TileMapOccluderGrid.ofTileRule(map, 16, null, 1));
    }
}
