package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.entities.EntityStates;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// A map in play: its tiles changed apart from the resource, put again when the map or the changes are others
class TileMapInstanceTest {
    private static final int WIDTH = 4, HEIGHT = 3;
    private static final int GROUND_ID = 3, FRONT_ID = 8;
    private static final int TILES = 6;

    private static TileSet tileSet(String name) {
        TileSet tileSet = new TileSet(name, name + ".tsj");
        tileSet.setTilesNumberAxis(TILES, 1);
        tileSet.setTileParameters(true, true);
        return tileSet;
    }

    // Empty but for the tile 1 of the first tile set at (0, 0)
    private static TileLayer layer(int id, int width, int height, int first) {
        TileLayer layer = new TileLayer(new Vector2i(width, height), new MapLayer.Attributes().id(id));
        for (int y = 0; y < height; ++y)
            for (int x = 0; x < width; ++x)
                layer.setTileType(x, y, x == 0 && y == 0 ? first : -1);
        return layer;
    }

    // The tile sets one after the other in the atlas, 16 types per tile
    private static TileMap map(int width, List<Integer> layerIds, String... tileSets) {
        TileMap map = new TileMap("room", "room.tmj");
        for (int i = 0; i < tileSets.length; ++i)
            map.addTileset(tileSet(tileSets[i]), i * TILES * 16);
        TileLayer[] layers = layerIds.stream().map(id -> layer(id, width, HEIGHT, 16)).toArray(TileLayer[]::new);
        map.setLayers(new Vector2i(width, HEIGHT), List.of(layers));
        return map;
    }

    private static TileMap room() {
        TileMap map = map(WIDTH, List.of(GROUND_ID, FRONT_ID), "walls", "ground");
        DataTypeTestAccess.markLoaded(map);
        return map;
    }

    private static List<String> warningsOf(Runnable action) {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().startsWith("Map room:"))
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

    @Test
    void theResourceNeverChanges() {
        TileMap map = room();
        TileMapInstance instance = new TileMapInstance(map);
        assertSame(map, instance.map());
        assertEquals(16, instance.getTileType(0, 0, 0));
        int version = instance.tilesVersion();

        instance.setTileType(0, 0, 0, -1);
        instance.setTileType(0, 2, 1, map.tileType("ground", 5, 6));
        assertEquals(-1, instance.getTileType(0, 0, 0));
        assertEquals(TILES * 16 + 5 * 16 + 6, instance.getTileType(0, 2, 1));
        assertEquals(version + 2, instance.tilesVersion());
        assertEquals(16, map.getTileType(0, 0, 0));
        assertEquals(-1, map.getTileType(0, 2, 1));
        assertEquals(16, new TileMapInstance(map).getTileType(0, 0, 0), "another game");

        assertTrue(new JSONArray("[{\"layer\": 3, \"tileset\": \"ground\", \"cells\": [2, 1, 5, 6]},"
                + "{\"layer\": 3, \"cells\": [0, 0]}]").similar(instance.changes().toJson()));
    }

    @Test
    void theTileOfTheMapForgetsTheChange() {
        TileMapInstance instance = new TileMapInstance(room());
        instance.setTileType(0, 0, 0, 32);
        int version = instance.tilesVersion();
        instance.setTileType(0, 0, 0, 32);
        assertEquals(version, instance.tilesVersion(), "the same tile");

        instance.setTileType(0, 0, 0, 16);
        assertEquals(16, instance.getTileType(0, 0, 0));
        assertTrue(instance.changes().isEmpty());
        assertEquals(version + 1, instance.tilesVersion());
    }

    @Test
    void whatIsNotInTheMapIsRefused() {
        TileMapInstance instance = new TileMapInstance(room());
        for (int type : new int[]{-2, 2 * TILES * 16, Integer.MAX_VALUE})
            assertThrows(IllegalArgumentException.class, () -> instance.setTileType(0, 1, 1, type));
        assertThrows(IndexOutOfBoundsException.class, () -> instance.setTileType(0, WIDTH, 0, 16));
        assertThrows(IndexOutOfBoundsException.class, () -> instance.getTileType(0, 0, HEIGHT));
        assertThrows(IndexOutOfBoundsException.class, () -> instance.getTileType(2, 0, 0));
        assertTrue(instance.changes().isEmpty());

        // The same once the layer has changes
        instance.setTileType(0, 1, 1, 16);
        assertThrows(IndexOutOfBoundsException.class, () -> instance.getTileType(0, 0, HEIGHT));
        assertThrows(IndexOutOfBoundsException.class, () -> instance.setTileType(0, -1, 0, 16));
        assertEquals(1, instance.changes().count());
    }

    @Test
    void theTypeOfATileByItsNames() {
        TileMap map = map(WIDTH, List.of(GROUND_ID), "walls", "room#inside");
        assertEquals(0, map.tileType("walls", 0, 0));
        assertEquals(2 * 16 + 15, map.tileType("walls", 2, 15));
        assertEquals(TILES * 16 + 16, map.tileType("room#inside", 1, 0));
        assertEquals(TILES * 16 + 16, map.tileType("#inside", 1, 0));
        assertEquals(-1, map.tileType("sky", 0, 0));
        assertEquals(-1, map.tileType("walls", TILES, 0));
        assertEquals(-1, map.tileType("walls", -1, 0));
        assertEquals(-1, map.tileType("walls", 0, 16));
        assertEquals(-1, map.tileType("walls", 0, -1));

        TileSet plain = new TileSet("plain", "plain.tsj");
        plain.setTilesNumberAxis(2, 2);
        TileMap flat = new TileMap("flat", "flat.tmj");
        flat.addTileset(plain, 1);
        assertEquals(4, flat.tileType("plain", 3, 0));
        assertEquals(-1, flat.tileType("plain", 3, 1), "no rotation in this tile set");
        assertEquals(-1, flat.tileType("plain", 3, 4), "no flip");
    }

    // Written in the map: its name follows the map a save renames
    @Test
    void aTilesetWrittenInTheMapIsNamedWithoutIt() {
        TileMap map = map(WIDTH, List.of(GROUND_ID), "room#inside");
        TileMapInstance instance = new TileMapInstance(map);
        instance.setTileType(0, 1, 1, 32);
        assertEquals("#inside", instance.changes().toJson().getJSONObject(0).getString("tileset"));
        assertEquals(32, new TileMapInstance(map, instance.changes()).getTileType(0, 1, 1));
    }

    @Test
    void propertiesAndZonesAreThoseOfTheTileShown() {
        TileSet walls = tileSet("walls");
        TileShape half = TileShape.box(EMapObjectShape.RECTANGLE, 0, 0, 16, 8, "", MapProperties.EMPTY);
        walls.setTile(2, MapProperties.builder().bool("Solid", true).build(), List.of(half));
        TileMap map = new TileMap("room", "room.tmj");
        map.addTileset(walls, 0);
        map.setLayers(new Vector2i(WIDTH, HEIGHT), List.of(layer(GROUND_ID, WIDTH, HEIGHT, 32)));
        TileMapInstance instance = new TileMapInstance(map);
        assertTrue(instance.tileProperties(0, 0, 0).getBool("Solid", false));

        instance.setTileType(0, 0, 0, -1);
        instance.setTileType(0, 1, 0, 32);
        assertFalse(instance.tileProperties(0, 0, 0).getBool("Solid", false));
        assertTrue(instance.tileShapes(0, 0, 0).isEmpty());
        assertTrue(instance.tileProperties(0, 1, 0).getBool("Solid", false));
        assertEquals(List.of(half), instance.tileShapes(0, 1, 0));
    }

    // The numbers of the tiles are others: they are found by their names
    @Test
    void aMapReloadedKeepsTheTilesOfTheGame() {
        TileMap map = room();
        TileMapInstance instance = new TileMapInstance(map);
        instance.setTileType(1, 2, 1, map.tileType("walls", 4, 5));
        instance.setTileType(0, 0, 0, -1);
        int version = instance.tilesVersion();

        // Another tile set before the others, another layer below, a larger map
        TileMap newer = map(WIDTH + 1, List.of(9, GROUND_ID, FRONT_ID), "sky", "walls", "ground");
        List<String> warnings = warningsOf(() -> {
            DataTypeTestAccess.takeReloadedContent(map, newer);
            assertTrue(instance.tilesVersion() > version);
        });
        assertEquals(List.of(), warnings);
        assertEquals(TILES * 16 + 4 * 16 + 5, instance.getTileType(2, 2, 1));
        assertEquals(-1, instance.getTileType(1, 0, 0));
        assertEquals(16, instance.getTileType(0, 0, 0), "the new layer");
        assertEquals(-1, instance.getTileType(2, WIDTH, 0), "the new column");
        assertEquals(2, instance.changes().count());
    }

    @Test
    void whatHasNoPlaceAnyMoreIsKeptAndReportedOnce() {
        TileMap map = room();
        TileMapInstance instance = new TileMapInstance(map);
        instance.setTileType(1, 0, 0, 32);                              // its layer goes
        instance.setTileType(0, 0, 0, map.tileType("ground", 1, 0));    // its tile set goes
        instance.setTileType(0, WIDTH - 1, 0, 32);                      // its cell goes
        instance.setTileType(0, 1, 1, 48);                              // stays

        TileMap newer = map(WIDTH - 1, List.of(GROUND_ID), "walls");
        List<String> warnings = warningsOf(() -> {
            DataTypeTestAccess.takeReloadedContent(map, newer);
            assertEquals(48, instance.getTileType(0, 1, 1));
            assertEquals(16, instance.getTileType(0, 0, 0), "the one of the map");
            instance.setTileType(0, 1, 1, 64);
            // Read again for its changes: the same version of the map
            instance.changes().renameTileset("nothing", "none");
            instance.changes().moveLayer(GROUND_ID, 5);
            instance.changes().moveLayer(5, GROUND_ID);
            assertEquals(64, instance.getTileType(0, 1, 1));
        });
        assertEquals(1, warnings.size(), warnings.toString());
        assertTrue(warnings.get(0).contains("3 of the 4 tiles"), warnings.get(0));
        assertEquals(4, instance.changes().count());

        // The map as before: they are shown again
        assertEquals(1, warningsOf(() -> new TileMapInstance(map, instance.changes()).getTileType(0, 0, 0)).size(),
                "once per instance");
        DataTypeTestAccess.takeReloadedContent(map, map(WIDTH, List.of(GROUND_ID, FRONT_ID), "ground", "walls"));
        assertEquals(TILES * 16 + 32, instance.getTileType(1, 0, 0));
        assertEquals(16, instance.getTileType(0, 0, 0), "the tile 1 of ground, now first");
        assertEquals(TILES * 16 + 32, instance.getTileType(0, WIDTH - 1, 0));
    }

    // Without place in the map, the change is forgotten by the tile of the map too
    @Test
    void theTileOfTheMapForgetsAChangeNotShown() {
        TileMap map = room();
        TileChanges changes = TileChanges.FromJson(new JSONArray(
                "[{\"layer\": 3, \"tileset\": \"gone\", \"cells\": [0, 0, 1, 0]}]"));
        TileMapInstance instance = new TileMapInstance(map, changes);
        assertEquals(1, warningsOf(() -> assertEquals(16, instance.getTileType(0, 0, 0))).size());
        instance.setTileType(0, 0, 0, 16);
        assertTrue(changes.isEmpty());
    }

    @Test
    void twoInstancesOverTheSameChanges() {
        TileMap map = room();
        TileChanges changes = new TileChanges();
        TileMapInstance left = new TileMapInstance(map, changes), right = new TileMapInstance(map, changes);
        int version = right.tilesVersion();
        left.setTileType(0, 1, 0, 32);
        assertEquals(32, right.getTileType(0, 1, 0));
        assertNotEquals(version, right.tilesVersion());
        right.setTileType(0, 1, 0, -1);
        assertEquals(-1, left.getTileType(0, 1, 0));
    }

    @Test
    void theStatesOfTheGameHoldTheChanges() {
        TileMap map = room();
        EntityStates states = new EntityStates();
        TileMapInstance instance = new TileMapInstance(map, states.tiles("room"));
        instance.setTileType(0, 0, 0, -1);
        EntityStates read = EntityStates.FromJson(new JSONObject(states.toJson().toString()));
        assertEquals(-1, new TileMapInstance(map, read.tiles("room")).getTileType(0, 0, 0));

        int version = instance.tilesVersion();
        states.resetMap("room");
        assertEquals(16, instance.getTileType(0, 0, 0), "the instance in use");
        assertNotEquals(version, instance.tilesVersion());
        instance.setTileType(0, 0, 0, 32);
        assertEquals(1, states.tiles("room").count());
    }

    private static List<String> changedSince(TileMapInstance instance, int version) {
        List<String> cells = new ArrayList<>();
        return instance.changedSince(version, (layer, x, y) -> cells.add(layer + " " + x + " " + y)) ? cells : null;
    }

    @Test
    void theCellsChangedSinceAVersion() {
        TileMap map = room();
        TileMapInstance instance = new TileMapInstance(map);
        int version = instance.tilesVersion();
        assertEquals(List.of(), changedSince(instance, version));
        instance.setTileType(0, 2, 1, 32);
        int second = instance.tilesVersion();
        instance.setTileType(1, 3, 2, -1);
        instance.setTileType(1, 3, 2, -1);
        instance.setTileType(1, 3, 2, 32);
        instance.setTileType(0, 2, 1, -1);
        assertEquals(List.of("0 2 1", "1 3 2", "0 2 1"), changedSince(instance, version), "nothing for no change");
        assertEquals(List.of("1 3 2", "0 2 1"), changedSince(instance, second));

        // Not known one by one
        instance.setTileType(0, 2, 1, 32);
        instance.changes().clear();
        assertNull(changedSince(instance, version));
        version = instance.tilesVersion();
        assertEquals(List.of(), changedSince(instance, version));
        for (int change = 0; change < 4096; ++change)
            instance.setTileType(0, 1, 1, change % 2 == 0 ? 32 : -1);
        assertEquals(4096, Objects.requireNonNull(changedSince(instance, version)).size());
        instance.setTileType(0, 2, 2, 32);
        assertNull(changedSince(instance, version), "too many");
        assertEquals("0 2 2", Objects.requireNonNull(changedSince(instance, version + 1)).get(4095));
    }

    // The engine's format: layers without id, named by their number
    @Test
    void aLayerWithoutIdIsNamedByItsNumber() {
        TileMap map = map(WIDTH, List.of(0, 0), "walls");
        TileMapInstance instance = new TileMapInstance(map);
        instance.setTileType(1, 1, 0, 32);
        assertEquals(1, instance.changes().toJson().getJSONObject(0).getInt("tileLayer"));
        assertEquals(32, new TileMapInstance(map, instance.changes()).getTileType(1, 1, 0));
        assertEquals(-1, new TileMapInstance(map, instance.changes()).getTileType(0, 1, 0));
    }

    // Made before the map is read, and a map whose layers the code gives later
    @Test
    void aMapNotLoadedYet() {
        TileMap map = new TileMap("room", "room.tmj");
        TileChanges changes = TileChanges.FromJson(new JSONArray("[{\"tileLayer\": 0, \"cells\": [0, 0]}]"));
        TileMapInstance instance = new TileMapInstance(map, changes);
        assertEquals(List.of(), warningsOf(instance::tilesVersion));
        assertThrows(IndexOutOfBoundsException.class, () -> instance.getTileType(0, 0, 0));
        map.setLayers(new Vector2i(WIDTH, HEIGHT), List.of(layer(0, WIDTH, HEIGHT, 16)));
        assertEquals(-1, instance.getTileType(0, 0, 0));
    }

    @Test
    void onlyTheLayerChangedIsCopied() throws ReflectiveOperationException {
        TileMapInstance instance = new TileMapInstance(room());
        Field field = TileMapInstance.class.getDeclaredField("changedLayers");
        field.setAccessible(true);
        instance.getTileType(0, 0, 0);
        assertNull(((int[][][]) field.get(instance))[0]);
        instance.setTileType(1, 0, 0, -1);
        assertNull(((int[][][]) field.get(instance))[0]);
        assertNotNull(((int[][][]) field.get(instance))[1]);
    }
}
