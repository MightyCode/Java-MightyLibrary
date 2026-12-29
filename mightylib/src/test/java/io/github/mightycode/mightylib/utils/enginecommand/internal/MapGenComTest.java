package io.github.mightycode.mightylib.utils.enginecommand.internal;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.ResourceReaders;
import io.github.mightycode.mightylib.entities.EntityGroup;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.internal.EntityWorlds;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.map.MapWorldLoader;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledMapReader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledProjectLoader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledTemplateLoader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledTileSetReader;
import io.github.mightycode.mightylib.resources.map.tiled.TiledWorldReader;
import io.github.mightycode.mightylib.resources.source.FolderSource;
import io.github.mightycode.mightylib.resources.source.ResourceSources;
import io.github.mightycode.mightylib.resources.texture.TextureDataLoader;
import io.github.mightycode.mightylib.utils.enginecommand.CommandOwner;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import io.github.mightycode.mightylib.utils.enginecommand.Commands;
import io.github.mightycode.mightylib.utils.enginecommand.ECommandLevel;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

// The command map: the layers, slices, objects and tiles of a loaded map of Tiled (test resources "tiled/")
@ExtendWith(BareEngineExtension.class)
class MapGenComTest {
    private Resources resources;
    private EntityWorlds worlds;

    @BeforeEach
    void setUp() throws InterruptedException {
        MainThreadTestAccess.setCurrentAsMain();
        worlds = EntityWorlds.of(Engine.current());
        WorkersTestAccess.ensureThreads(2);
        resources = new Resources(new Resources.AllResourcesMethod(), 2,
                ResourceSources.of(new FolderSource(TestFiles.path("tiled"))),
                List.of(new TextureDataLoader(), new TileSetLoader(), new TileMapLoader(), new TiledProjectLoader(),
                        new TiledTemplateLoader(), new MapWorldLoader()),
                ResourceReaders.of(List.of(new TiledTileSetReader(), new TiledMapReader(), new TiledWorldReader())));
        resources.init();
        resources.load();
        long end = System.currentTimeMillis() + 10_000;
        while (!resources.finishedCurrentLoading() && System.currentTimeMillis() < end) {
            resources.process(2);
            MainThreadTestAccess.processAll();
            Thread.sleep(1);
        }
        MainThreadTestAccess.processAll();
    }

    private CommandResult execute(String line) {
        Commands commands = new Commands(ECommandLevel.DEV, ECommandLevel.DEV);
        commands.register(new MapGenCom(() -> resources, () -> worlds), CommandOwner.Plugin(Identifier.ENGINE_NAMESPACE));
        return commands.execute(line);
    }

    @Test
    void info() {
        CommandResult result = execute("map info room");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("Map room: 4 x 3 tiles of 16 x 16, 4 layers, 2 slices, 1 tile sets drawn, 5 objects, 1 pixels per"
                + " unit, class Room", lines[0]);
        assertEquals("layer 0: tiles Background (id 1)", lines[1]);
        assertEquals("layer 1: tiles Background (id 2), hidden", lines[2]);
        assertEquals("layer 2: objects Objects (id 3): 5 objects", lines[3]);
        assertEquals("layer 3: tiles Foreground (id 5)", lines[4]);
        assertEquals("slice 0 (tile layers 0 to 1)", lines[5]);
        assertEquals("tile set blocks from id 0, pixels per unit of the camera", lines[7]);

        JSONObject data = result.getData();
        assertEquals(4, data.getJSONArray("layers").length());
        assertEquals("Actors", data.getJSONArray("layers").getJSONObject(2).getString("class"));
        assertEquals(3, data.getJSONArray("slices").getJSONObject(1).getJSONArray("layers").getInt(0),
                "after the object layer");
        assertEquals("Room", data.getString("class"));
        assertEquals(1.0, data.getDouble("pixelsPerUnit"), "without the property: the project");
        assertEquals("Room", data.getJSONObject("properties").getJSONObject("Name").getString("value"),
                data.toString());
        assertFalse(data.getJSONArray("layers").getJSONObject(0).getJSONObject("properties").has("properties"),
                "the values right under properties");
    }

    // The property pixelsPerUnit of the map (its tiles stay at the project's: a WARNING at its load, see TileMapTest)
    @Test
    void pixelsPerUnitOfTheMap() {
        CommandResult result = execute("map info gzip");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains(" objects, 32 pixels per unit"), result.getMessage());
        assertEquals(32.0, result.getData().getDouble("pixelsPerUnit"));
    }

    // The attributes of the slices, only those that are not the default ones
    @Test
    void drawingAttributesOfTheSlices() {
        CommandResult result = execute("map info parallax");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains(", parallax origin 8.0, 24.5\n"), result.getMessage());
        assertTrue(result.getMessage().contains("slice 0 (tile layers 0 to 0), opacity 0.25, tint #FF8080FF,"
                + " offset 5.0, -1.0, parallax 0.25, 0.25, light AMBIENT\n"), result.getMessage());
        JSONObject hills = result.getData().getJSONArray("slices").getJSONObject(0);
        assertEquals(0.25, hills.getDouble("opacity"), 1e-6);
        assertEquals("AMBIENT", hills.getString("light"));
        assertEquals(24.5, result.getData().getJSONArray("parallaxOrigin").getDouble(1));

        JSONObject plain = execute("map info room").getData().getJSONArray("slices").getJSONObject(0);
        assertEquals(Set.of("index", "tileLayers", "layers"), plain.keySet());
    }

    @Test
    void imageLayers() {
        CommandResult result = execute("map info images");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains("\nlayer 0: image Sky (id 1): blocks, repeated in x\n"),
                result.getMessage());
        assertTrue(result.getMessage().contains("\nlayer 2: image Mist (id 4): icons, repeated in x and y, hidden\n"),
                result.getMessage());
        assertTrue(result.getMessage().contains("\nslice 0 (image layer 0), opacity 0.5, offset 0.0, -8.0,"
                + " parallax 0.5, 1.0\n"), result.getMessage());
        JSONObject sky = result.getData().getJSONArray("layers").getJSONObject(0);
        assertEquals("image", sky.getString("kind"));
        assertEquals("blocks", sky.getString("image"));
        assertTrue(sky.getJSONArray("repeat").getBoolean(0));
    }

    // A tile set written in the map: read with the map, not again by the loader of tile sets (no file of its own)
    @Test
    void mapWithItsTileSetWrittenInIt() {
        CommandResult result = execute("map info embedded");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains("tile set embedded#inline from id 0"), result.getMessage());
    }

    // Tile layers whose tiles are all empty: no tile set drawn, the map loads all the same
    @Test
    void mapWithoutTileSetDrawn() {
        CommandResult result = execute("map info tinted");
        assertTrue(result.isSuccess(), result.getMessage());
        assertTrue(result.getMessage().contains(", 0 tile sets drawn, "), result.getMessage());
    }

    @Test
    void objects() {
        CommandResult all = execute("map objects room");
        assertTrue(all.isSuccess(), all.getMessage());
        assertTrue(all.getMessage().startsWith("Map room: 5 objects\n"), all.getMessage());
        JSONObject door = all.getData().getJSONArray("objects").getJSONObject(1);
        assertEquals("Door", door.getString("class"));
        assertEquals(3.625, door.getJSONArray("box").getDouble(2), 1e-6);

        CommandResult ofLayer = execute("map objects room --layer 3");
        assertTrue(ofLayer.getMessage().startsWith("Map room: 5 objects in the layer 3"), ofLayer.getMessage());
        assertEquals("icons", ofLayer.getData().getJSONArray("objects").getJSONObject(0).getJSONObject("tile")
                .getString("tileSet"));
        assertFalse(execute("map objects room --layer 1").isSuccess(), "a tile layer");
    }

    @Test
    void tile() {
        CommandResult result = execute("map tile room 1 1");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("Map room, cell 1, 1:", lines[0]);
        assertTrue(lines[1].startsWith("layer 0 Background: tile 1 of blocks, orientation 8, "), lines[1]);
        assertTrue(lines[1].endsWith(", 1 zones"), lines[1]);
        assertEquals("layer 1 Background: tile 5 of blocks, 1 zones", lines[2]);
        assertEquals("layer 2 Foreground: empty", lines[3]);
        JSONObject zone = result.getData().getJSONArray("tiles").getJSONObject(0).getJSONArray("zones")
                .getJSONObject(0);
        assertEquals(0, zone.getJSONArray("box").getDouble(1), 1e-6, "flipped vertically: the top half");
    }

    @Test
    void theTilesChangedInPlay() {
        assertFalse(execute("map changes room").isSuccess(), "in no group");
        TileMap room = resources.getResource(TileMap.class, "room");
        EntityWorld world = new EntityWorld("castle");
        EntityGroup group = world.spawnMap("cellar", world.instance("cellar", room), 0, 0);
        assertEquals("the group cellar of the world castle: 0 tiles changed",
                execute("map changes room").getMessage().split("\n")[1]);

        TileMapInstance tiles = group.tiles();
        tiles.setTileType(0, 1, 1, -1);
        tiles.setTileType(0, 3, 0, room.tileType("blocks", 5, 0));
        CommandResult tile = execute("map tile room 1 1");
        String[] lines = tile.getMessage().split("\n");
        assertTrue(lines[1].startsWith("layer 0 Background: tile 1 of blocks, orientation 8, "), lines[1]);
        assertEquals("  changed in the group cellar of the world castle: empty", lines[2]);
        assertEquals("layer 1 Background: tile 5 of blocks, 1 zones", lines[3]);
        JSONObject inPlay = tile.getData().getJSONArray("tiles").getJSONObject(0).getJSONArray("inPlay")
                .getJSONObject(0);
        assertEquals("cellar", inPlay.getString("group"));
        assertEquals(-1, inPlay.getInt("type"));

        CommandResult changes = execute("map changes room");
        assertEquals("Map room:\nthe group cellar of the world castle: 2 tiles changed"
                + "\n  layer 0 Background: 1 of blocks: (3, 0) tile 5"
                + "\n  layer 0 Background: 1 emptied: (1, 1)", changes.getMessage());
        assertEquals(2, changes.getData().getJSONArray("inPlay").getJSONObject(0).getInt("count"));

        assertTrue(execute("map changes room --reset").getMessage().endsWith("the tiles of the map again"));
        assertTrue(world.states().tiles("cellar").isEmpty());
        assertEquals(room.getTileType(0, 1, 1), tiles.getTileType(0, 1, 1));
    }

    @Test
    void errors() {
        assertTrue(execute("map info nowhere").getMessage().contains("No TileMap named nowhere"));
        assertTrue(execute("map info infinite").getMessage().contains("failed to load"));
        CommandResult outside = execute("map tile room 4 0");
        assertFalse(outside.isSuccess());
        assertTrue(outside.getMessage().contains("outside the map"), outside.getMessage());
    }

    @Test
    void worldMaps() {
        CommandResult result = execute("map world castle");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("World castle: 5 maps", lines[0]);
        assertEquals("hall (0, 0) 320 x 180", lines[1]);
        assertEquals("tower (640, -180) 160 x 360", lines[3]);
        assertEquals("world/sub/tower.tmj", result.getData().getJSONArray("maps").getJSONObject(2).getString("path"));
    }

    @Test
    void worldNeighboursOfAMap() {
        CommandResult result = execute("map world castle hall");
        assertTrue(result.isSuccess(), result.getMessage());
        String[] lines = result.getMessage().split("\n");
        assertEquals("Map hall (0, 0) 320 x 180 in castle: 2 neighbours (margin 0, depth 1)", lines[0]);
        assertEquals("cave (depth 1) (320, 0) 320 x 180: loaded", lines[1]);
        assertEquals("region-0-1 (depth 1) (0, 180) 320 x 180: loaded", lines[2]);

        result = execute("map world castle hall 0 2");
        assertTrue(result.isSuccess(), result.getMessage());
        JSONObject data = result.getData();
        assertEquals(4, data.getJSONArray("neighbours").length());
        assertEquals("tower", data.getJSONArray("neighbours").getJSONObject(2).getString("map"));
        assertEquals(2, data.getJSONArray("neighbours").getJSONObject(2).getInt("depth"));
        assertEquals("loaded", data.getJSONObject("map").getString("state"));

        assertEquals(3, execute("map world castle hall 320").getData().getJSONArray("neighbours").length(),
                "the margin reaches the tower");
    }

    @Test
    void worldErrors() {
        assertFalse(execute("map world castle nope").isSuccess());
        assertFalse(execute("map world nope").isSuccess());
        CommandResult broken = execute("map world broken");
        assertFalse(broken.isSuccess());
        assertTrue(broken.getMessage().contains("failed"), broken.getMessage());
    }
}
