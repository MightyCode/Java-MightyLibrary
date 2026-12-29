package io.github.mightycode.mightylib.entities;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.entities.internal.ScriptTiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scripting.IScriptCall;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The module tiles from the script of a hammer of a map of 6 x 4 tiles of 16 pixels, 16 pixels per unit: the tiles read,
// changed and kept, a point of the world to its cell, what is refused
@ExtendWith(BareEngineExtension.class)
class ScriptTilesModuleTest {
    private static final int WIDTH = 6, HEIGHT = 4, TILES = 8;
    private static final int CALLS = 2000;
    private static final String HAMMER = "local Hammer = {}\n"
            + "function Hammer:get(layer, column, row) local a, b, c = tiles.get(layer, column, row) return a, b, c end\n"
            + "function Hammer:set(layer, column, row, tileset, tile, orientation)\n"
            + "  tiles.set(layer, column, row, tileset, tile, orientation)\nend\n"
            + "function Hammer:clear(layer, column, row) tiles.clear(layer, column, row) end\n"
            + "function Hammer:cell(x, y) return tiles.cell(x, y) end\n"
            // Breaks the wall where it is
            + "function Hammer:strike() tiles.clear('Walls', tiles.cell(self:x(), self:y())) end\n"
            + "function Hammer:reads(count)\n"
            + "  local sum = 0\n"
            + "  for _ = 1, count do\n"
            + "    local _, tile = tiles.get('Walls', tiles.cell(12.5, 5.5))\n"
            + "    if tiles.get('Walls', 0, 0) == nil then sum = sum + tile end\n"
            + "  end\n"
            + "  return sum\nend\n"
            + "return Hammer\n";

    @TempDir
    Path folder;

    private ScriptedWorldFixture fixture;
    private EntityGroup group;
    private Entity hammer;

    @BeforeEach
    void setUp() throws Exception {
        Path file = folder.resolve("scripts/hammer.lua");
        Files.createDirectories(file.getParent());
        Files.write(file, HAMMER.getBytes(StandardCharsets.UTF_8));
        fixture = new ScriptedWorldFixture(folder, registry -> ScriptTiles.Register(registry.scripting()));
        enterRoom();
    }

    @AfterEach
    void tearDown() {
        fixture.close();
    }

    private static TileLayer layer(int id, String name, int type) {
        TileLayer layer = new TileLayer(new Vector2i(WIDTH, HEIGHT), new MapLayer.Attributes().id(id).name(name));
        for (int y = 0; y < HEIGHT; ++y)
            for (int x = 0; x < WIDTH; ++x)
                layer.setTileType(x, y, x == 0 ? -1 : type);
        return layer;
    }

    private static TileSet tileSet(String name) {
        TileSet tileSet = new TileSet(name, name + ".tsj");
        tileSet.setTilesNumberAxis(TILES, 1);
        tileSet.setTileParameters(true, true);
        return tileSet;
    }

    // Read again at each visit: walls everywhere but in the first column, at (10, 4) units
    private void enterRoom() {
        TileSet walls = tileSet("walls");
        TileMap map = new TileMap("room", "room.tmj");
        map.setTileSize(16, 16);
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", 16).build());
        map.addTileset(walls, 0);
        map.addTileset(tileSet("room#inside"), TILES * 16);
        MapObject object = MapObject.builder(1).name("hammer").rectangle(40, 24, 16, 16)
                .properties(MapProperties.builder().string("LuaScript", "hammer").build()).build();
        map.setLayers(new Vector2i(WIDTH, HEIGHT), List.of(layer(1, "Walls", 3 * 16 + 5), layer(2, "Front", -1),
                layer(3, "Front", -1), new ObjectLayer(new MapLayer.Attributes().id(4), List.of(object))));
        group = fixture.world.spawnMap(fixture.world.instance(map), 10, 4);
        hammer = fixture.world.find(new EntityId("room", 1));
        assertNotNull(hammer, fixture.errors());
    }

    private IScriptCall invoke(String function, int results, Object... arguments) {
        IScriptCall call = fixture.call(hammer, function);
        for (Object argument : arguments) {
            if (argument instanceof String)
                call.arg((String) argument);
            else if (argument instanceof Double)
                call.arg((Double) argument);
            else
                call.arg((Integer) argument);
        }
        assertTrue(call.invoke(results), fixture.errors());
        return call;
    }

    private void assertTile(String tileset, int tile, int orientation, int column, int row) {
        IScriptCall call = invoke("get", 3, "Walls", column, row);
        assertEquals(tileset, call.string(0));
        assertEquals(tile, call.integer(1));
        assertEquals(orientation, call.integer(2));
    }

    @Test
    void theTilesOfTheMapAreReadAndChanged() {
        assertTile("walls", 3, 5, 1, 1);
        IScriptCall empty = invoke("get", 3, "Walls", 0, 0);
        assertTrue(empty.isNone(0) && empty.isNone(1) && empty.isNone(2));

        invoke("set", 0, "Walls", 0, 0, "walls", 6);
        assertTile("walls", 6, 0, 0, 0);
        invoke("set", 0, "Walls", 0, 0, "walls", 6, 15);
        assertTile("walls", 6, 15, 0, 0);
        invoke("clear", 0, "Walls", 5, 3);
        assertTrue(invoke("get", 3, "Walls", 5, 3).isNone(0));

        TileMapInstance tiles = group.tiles();
        assertEquals(2, tiles.changes().count());
        assertEquals(tiles.map().tileType("walls", 6, 15), tiles.getTileType(0, 0, 0));
        assertEquals(-1, tiles.map().getTileType(0, 0, 0), "the map itself does not change");
    }

    // The room at (10, 4) units, a tile of one unit
    @Test
    void aPointOfTheWorldGivesItsCell() {
        for (double[] each : new double[][] { { 10, 4, 0, 0 }, { 10.99, 4.99, 0, 0 }, { 12.5, 7, 2, 3 },
                { 9.9, 3.9, -1, -1 }, { 30, 4, 20, 0 } }) {
            IScriptCall cell = invoke("cell", 2, each[0], each[1]);
            assertEquals((long) each[2], cell.integer(0));
            assertEquals((long) each[3], cell.integer(1));
        }
    }

    @Test
    void aWallBrokenStaysBrokenWhenTheRoomIsLeft() {
        invoke("strike", 0);
        assertEquals(-1, group.tiles().getTileType(0, 2, 1));
        fixture.world.removeGroup(group);
        assertNull(fixture.world.find(new EntityId("room", 1)));

        EntityStates written = EntityStates.FromJson(fixture.world.states().toJson());
        fixture.world.setStates(written);
        enterRoom();
        assertEquals(1, group.tiles().changes().count());
        assertTrue(invoke("get", 3, "Walls", 2, 1).isNone(0));
        assertTile("walls", 3, 5, 3, 1);
    }

    private void assertRefused(String message, String function, Object... arguments) {
        IScriptCall call = fixture.call(hammer, function);
        for (Object argument : arguments) {
            if (argument instanceof String)
                call.arg((String) argument);
            else
                call.arg((Integer) argument);
        }
        assertFalse(call.invoke(0), message);
        assertTrue(fixture.errors().contains(message), fixture.errors());
        // Disabled by its error: another one
        fixture.world.removeGroup(group);
        enterRoom();
        assertTrue(group.tiles().changes().isEmpty());
    }

    @Test
    void aWrongCallIsRefusedAtItsLine() {
        assertRefused("scripts/hammer.lua:2: tiles.get: the map room has no tile layer named Roof", "get", "Roof", 0, 0);
        assertRefused("scripts/hammer.lua:4: tiles.set: the map room has several tile layers named Front", "set",
                "Front", 0, 0, "walls", 1);
        assertRefused("scripts/hammer.lua:6: tiles.clear: the cell 6, 0 is outside of the map room of 6 x 4", "clear",
                "Walls", WIDTH, 0);
        assertRefused("tiles.get: the cell 0, -1 is outside", "get", "Walls", 0, -1);
        assertRefused("scripts/hammer.lua:4: tiles.set: no layer of the map room draws the tile set grass (walls, "
                + "#inside)",
                "set", "Walls", 0, 0, "grass", 1);
        assertRefused("tiles.set: the tile set walls has no tile 8 of orientation 0", "set", "Walls", 0, 0, "walls",
                TILES);
        assertRefused("tiles.set: the tile set walls has no tile 1 of orientation 16", "set", "Walls", 0, 0, "walls", 1,
                16);
    }

    @Test
    void anEntityOfNoMapHasNoTiles() {
        hammer = fixture.scripted("hammer", 0, 0, 1, 1, MapProperties.EMPTY);
        assertFalse(fixture.call(hammer, "strike").invoke(0));
        assertTrue(fixture.errors().contains("tiles.cell: the entity hammer comes from no map"), fixture.errors());
    }

    @Test
    void aReadAllocatesNothing() {
        assertReadsAllocateNothing();
        // A tile set written in the map, whose name is cut
        invoke("set", 0, "Walls", 2, 1, "#inside", 3, 0);
        assertTile("#inside", 3, 0, 2, 1);
        assertReadsAllocateNothing();
    }

    private void assertReadsAllocateNothing() {
        long[] sum = new long[1];
        Allocations.assertNoAllocationPerOperation(count -> {
            IScriptCall call = fixture.call(hammer, "reads").arg(count);
            if (!call.invoke(1))
                throw new IllegalStateException("the call failed");
            sum[0] = call.integer(0) / count;
        }, CALLS);
        assertEquals(3, sum[0]);
    }
}
