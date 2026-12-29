package io.github.mightycode.mightylib.resources.map.tiled;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.MainThreadTestAccess;
import io.github.mightycode.mightylib.resources.DataTypeTestAccess;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceException;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.AnimationSetLoader;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.EPropertyType;
import io.github.mightycode.mightylib.resources.map.ImageLayer;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.MapPropertyList;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// A map of Tiled read into a TileMap: tile sets by gid, encodings, flips, groups, objects; refused cases
@ExtendWith(BareEngineExtension.class)
class TiledMapReaderTest {
    private static final int IDS = TiledTileSets.IDS_PER_TILE;
    private TiledTestResources files;

    @BeforeEach
    void setUp() {
        MainThreadTestAccess.setCurrentAsMain();
        files = new TiledTestResources(List.of(new TiledProjectLoader(), new TiledTemplateLoader()),
                new TiledTileSetReader(), new TiledMapReader());
    }

    private TileMap read(String name) {
        TileMap map = files.resources.getResource(TileMap.class, name);
        assertNotNull(map, name);
        files.tileMaps.initWithFile(map);
        return map;
    }

    // Read, no longer wanted before its load, then read again: the tile sets of the first read are not kept
    @ParameterizedTest
    @CsvSource({"room", "embedded"})
    void aMapReadAgainAfterACancelledPreloadHasItsTileSetsOnce(String name) {
        TileMap map = read(name);
        int tileSets = map.tileSetAtlas().getNumberTileset();
        int width = map.mapWidth();
        assertTrue(tileSets > 0);

        DataTypeTestAccess.cancelPreload(map);
        assertEquals(0, map.tileSetAtlas().getNumberTileset());
        assertEquals(0, map.mapWidth());
        assertTrue(map.layers().isEmpty());

        read(name);
        assertEquals(tileSets, map.tileSetAtlas().getNumberTileset());
        assertEquals(width, map.mapWidth());
    }

    // The same for a tile set: nothing of the previous version of its file stays
    @Test
    void aTileSetGivesBackWhatItsReadSet() {
        TileSet tileSet = new TileSet("set", "set.tsj");
        tileSet.addAnimation(1, new TileSet.TileAnimation(1, 2));
        tileSet.setTileParameters(true, true);

        DataTypeTestAccess.cancelPreload(tileSet);
        assertTrue(tileSet.getAnimations().isEmpty());
        assertFalse(tileSet.usesRotation() || tileSet.usesFlip());

        tileSet.addAnimation(1, new TileSet.TileAnimation(1, 2));
        DataTypeTestAccess.markLoaded(tileSet);
        DataTypeTestAccess.cancelPreload(tileSet);
        assertTrue(tileSet.getAnimations().isEmpty(), "unloaded");
    }

    @Test
    void layersInTheirOrder() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read("room"));
        TileMap room = files.resources.getResource(TileMap.class, "room");

        assertEquals(4, room.mapWidth());
        assertEquals(3, room.mapHeight());
        assertEquals(16, room.tileWidth());
        List<MapLayer> layers = room.layers();
        assertEquals(4, layers.size(), "the group flattened, the image layer left out");
        assertEquals(List.of("Background", "Background", "Objects", "Foreground"),
                List.of(layers.get(0).name(), layers.get(1).name(), layers.get(2).name(), layers.get(3).name()),
                "two layers of the same name both kept");
        assertTrue(layers.get(0) instanceof TileLayer && layers.get(2) instanceof ObjectLayer);
        assertFalse(layers.get(1).isVisible());
        assertEquals(3, room.tileLayerCount());

        MapLayer objects = layers.get(2);
        assertEquals("Actors", objects.className());
        assertEquals(0.5f, objects.opacity(), 1e-6, "the opacity of its group");
        assertEquals(4f, objects.offsetX(), "the offset of its group");

        assertEquals("Room", room.properties().className());
        assertEquals("Room", room.properties().getString("Name", ""));
        assertEquals(1, room.properties().getObject("Spawn", 0));

        assertEquals(3, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("the image layer 7 Sky left out"), problems.toString());
        assertTrue(problems.get(1).message().contains("1 text objects"), problems.toString());
        assertTrue(problems.get(2).message().contains("kept for the game, not applied to the objects: 3 Objects"),
                problems.toString());
    }

    @Test
    void tilesAndTheirOrientations() {
        TileMap room = read("room");
        TileLayer back = room.tileLayer(0);

        assertEquals(0, back.getTile(0, 0), "gid 1: the first tile");
        assertEquals(IDS, back.getTile(1, 0));
        assertEquals(-1, back.getTile(2, 0), "gid 0: no tile");
        assertEquals(IDS + 4, back.getTile(0, 1), "flipped horizontally");
        assertEquals(IDS + 8, back.getTile(1, 1), "flipped vertically");
        assertEquals(IDS + 1, back.getTile(2, 1), "horizontal and diagonal: a quarter turn clockwise");
        assertEquals(7 * IDS, back.getTile(3, 2));
        assertEquals(5 * IDS, room.tileLayer(1).getTile(1, 1), "gid 6");

        TileLayer front = room.tileLayer(2);
        assertEquals(IDS, front.getTile(0, 0), "base64 and zlib");
        assertEquals(IDS + 2, front.getTile(3, 2), "both flips: a half turn");

        TileSet blocks = files.resources.getResource(TileSet.class, "blocks");
        files.tileSets.initWithFile(blocks);
        // Its texture is not loaded here: its number of tiles given
        blocks.setTilesNumberAxis(4, 2);
        assertTrue(room.tileProperties(0, 1, 0).getBool("Collision", false), "the properties of the tile");
        assertEquals(8f, room.tileShapes(0, 1, 0).get(0).y());
        assertEquals(0f, room.tileShapes(0, 1, 1).get(0).y(), "the zone of a tile flipped vertically: flipped");

        TileSet icons = files.resources.getResource(TileSet.class, "icons");
        assertEquals(1, room.tileSetAtlas().getNumberTileset(), "only the tile sets of the tile layers in the atlas");
        assertSame(blocks, room.tileSetAtlas().getTileSet(0));
        assertEquals(0, room.tileSetAtlas().getStartId(0));
        List<?> dependencies = DataTypeTestAccess.dependencies(room);
        assertTrue(dependencies.contains(blocks) && dependencies.contains(icons), "tile objects only: a dependency");
    }

    @Test
    void objects() {
        TileMap room = read("room");
        assertEquals(5, room.objectCount(), "the text object left out");

        MapObject spawner = room.object(1);
        assertEquals(EMapObjectShape.TILE, spawner.shape());
        assertEquals(32f, spawner.y(), "a tile object from its top left corner");
        assertSame(files.resources.getResource(TileSet.class, "icons"), spawner.tileSet());

        MapObject exit = room.object(2);
        assertEquals("Door", exit.className());
        assertEquals(-8f, exit.x(), "out of the map: kept");
        assertEquals(3.625f, exit.width(), "a width not made of pixels: kept");
        assertEquals(1, exit.properties().getObject("Target", 0));

        assertEquals(EMapObjectShape.POINT, room.object(3).shape());
        MapObject roof = room.object(4);
        assertEquals(EMapObjectShape.POLYGON, roof.shape());
        assertEquals(3, roof.pointCount());

        MapObject icon = room.object(5);
        assertEquals(1, icon.tileId(), "gid 10 of the tile set of first gid 9");
        assertEquals(4, icon.tileOrientation(), "flipped horizontally");
        assertFalse(icon.isVisible());
        assertNull(room.object(6));
    }

    @Test
    void encodings() {
        int[] expected = new int[12];
        TileLayer csv = read("room").tileLayer(0);
        for (int i = 0; i < 12; ++i)
            expected[i] = csv.getTile(i % 4, i / 4);

        for (String name : List.of("plain64", "gzip")) {
            TileLayer layer = read(name).tileLayer(0);
            for (int i = 0; i < 12; ++i)
                assertEquals(expected[i], layer.getTile(i % 4, i / 4), name + " " + i);
        }
    }

    // The property pixelsPerUnit of the map; without it, the project (1 without engine)
    @Test
    void pixelsPerUnitOfTheMap() {
        assertEquals(32f, read("gzip").pixelsPerUnit());
        assertEquals(1f, read("plain64").pixelsPerUnit());
    }

    @Test
    void tileSetWrittenInTheMap() {
        TileMap map = read("embedded");
        TileSet inline = map.tileSetAtlas().getTileSet(0);
        assertEquals("embedded#inline", inline.getDataName());
        assertNull(files.resources.getResource(TileSet.class, "embedded#inline"), "a tile set of the map only");
        assertEquals("icons", inline.texture());
        assertEquals(IDS, map.tileLayer(0).getTile(3, 2));
        assertTrue(map.tileProperties(0, 3, 2).getBool("Collision", false));
        assertTrue(DataTypeTestAccess.dependencies(map).contains(files.resources.getResource(TextureData.class,
                "icons")), "its texture: a dependency of the map");
    }

    // Tiled lets two tile sets have one name: the tile of each is found again by its own
    @Test
    void twoTileSetsOfOneNameWrittenInTheMapAreToldApart() {
        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().contains("several tile sets"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        TileMap map;
        try {
            map = read("twins");
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals("#inline", map.tilesetName(0));
        assertEquals("#inline~2", map.tilesetName(1));
        assertEquals(1, warnings.size(), warnings.toString());

        int second = map.getTileType(0, 0, 1);
        assertEquals(second, map.tileType("#inline~2", 1, 0));
        TileMapInstance instance = new TileMapInstance(map);
        instance.setTileType(0, 2, 2, second);
        assertEquals(second, new TileMapInstance(map, instance.changes()).getTileType(0, 2, 2), "found in the save");
    }

    @Test
    void theAlignmentOfATileSetWrittenInTheMapPlacesItsObjects() {
        MapObject icon = read("embeddedCentered").object(1);
        assertEquals(24f, icon.x());
        assertEquals(40f, icon.y());
        assertEquals(32f, icon.pivotX());
        assertEquals(48f, icon.pivotY());
    }

    // The set of animations of the tile set of a tile object (icons): loaded along with the map; not those of the tile
    // layers only (blocks)
    @Test
    void theAnimationsOfTheTileSetsOfTheTileObjectsLoadedWithTheMap() {
        TiledTestResources withAnimations = new TiledTestResources(
                List.of(new TiledProjectLoader(), new TiledTemplateLoader(), new AnimationSetLoader()),
                new TiledTileSetReader(), new TiledTileSetAnimationReader(), new TiledMapReader());
        TileMap room = withAnimations.resources.getResource(TileMap.class, "room");
        withAnimations.tileMaps.initWithFile(room);

        List<DataType> loose = DataTypeTestAccess.looseDependencies(room);
        assertTrue(loose.contains(withAnimations.resources.getResource(AnimationSetData.class, "icons")),
                loose.toString());
        assertFalse(loose.contains(withAnimations.resources.getResource(AnimationSetData.class, "blocks")),
                loose.toString());
        assertTrue(DataTypeTestAccess.looseDependencies(read("room")).isEmpty(), "without the reader of animations");
    }

    // Lists of Tiled 1.12: elements typed one by one, objects, classes of the project, nested lists
    @Test
    void listProperties() {
        TiledProjects projects = new TiledProjects(List.of("project/game.tiled-project"));
        TiledTestResources withProject = new TiledTestResources(
                List.of(new TiledProjectLoader(), new TiledTemplateLoader()), new TiledTileSetReader(projects),
                new TiledMapReader(projects));
        TileMap map = withProject.resources.getResource(TileMap.class, "lists");
        assertNotNull(map);
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> withProject.tileMaps.initWithFile(map));
        assertTrue(problems.isEmpty(), problems.toString());

        MapPropertyList mixed = map.properties().getList("Mixed");
        assertEquals(6, mixed.size());
        assertEquals(3, mixed.getInt(0, 0));
        assertEquals("a", mixed.getString(1, ""));
        assertTrue(mixed.getBool(2, false));
        assertEquals(0xff00ff00, mixed.getColorArgb(3, 0));
        assertEquals(-1, mixed.getColorArgb(4, -1), "an unset color keeps its place, read with the default");
        assertEquals(1.5, mixed.getDouble(5, 0));
        assertSame(MapPropertyList.EMPTY, map.properties().getList("None"));
        assertEquals(EPropertyType.LIST, map.properties().type("None"));

        MapProperties lever = map.object(1).properties();
        MapPropertyList activates = lever.getList("Activates");
        assertEquals(3, activates.size());
        assertEquals(EPropertyType.OBJECT, activates.type(0));
        assertEquals(2, activates.getObject(0, -1));
        assertEquals(3, activates.getObject(1, -1));
        assertEquals(0, activates.getObject(2, -1), "no object");

        MapPropertyList nested = lever.getList("Nested");
        assertEquals(7, nested.getList(0).getInt(0, 0));
        assertEquals(8, nested.getInt(1, 0), "an element without type: guessed");

        MapProperties shade = lever.getList("Shades").getNested(0);
        assertEquals("Shadow", shade.className());
        assertEquals("Shadow", lever.getList("Shades").customType(0));
        assertEquals(4f, shade.getFloat("Length", 0), "the default of its class");
        assertEquals(5, shade.getInt("Blur", 0));
    }

    @Test
    void drawingAttributesOfATileLayerNotReported() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read("tinted"));
        assertEquals(List.of(), problems);
        assertEquals(0xff00ff00, read("tinted").layers().get(0).tintArgb());
    }

    // The attributes of a group combined with those of its layers, its properties not given to them; the origin of the
    // parallax
    @Test
    void parallaxOriginAndAttributesOfAGroup() {
        TileMap map = read("parallax");
        assertEquals(8f, map.parallaxOriginX());
        assertEquals(24.5f, map.parallaxOriginY());

        assertEquals(3, map.slices().size());
        TileMapSlice hills = map.slices().get(0), trees = map.slices().get(1), ground = map.slices().get(2);
        assertEquals(0.25f, hills.opacity(), 1e-6);
        assertEquals(0xFF8080FF, hills.tintArgb());
        assertEquals(5f, hills.offsetX());
        assertEquals(-1f, hills.offsetY());
        assertEquals(0.25f, hills.parallaxX());
        assertEquals(0.25f, hills.parallaxY());
        assertEquals(ELightReception2D.AMBIENT, hills.lightReception());
        assertEquals(0.5f, trees.parallaxX());
        assertNull(trees.lightReception(), "the property of the group is not given to its layers");
        assertFalse(ground.usesDrawingAttributes());
        assertEquals(ELightReception2D.INHERIT, ground.lightReception());
        assertEquals(0f, read("room").parallaxOriginX(), "by default");
    }

    // Kept for the game, like the other attributes of an object layer
    @Test
    void theLightReceptionOfAnObjectLayerReported() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read("litObjects"));
        assertEquals(1, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("a light reception, kept for the game, not applied to the"
                + " objects: 1 Lamps"), problems.toString());
        assertEquals(ELightReception2D.NONE, read("litObjects").layers().get(0).lightReception());
    }

    // Each visible image layer is a slice at its place; an undeclared image is reported, the map read without it
    @Test
    void imageLayers() {
        List<LogEntry> problems = TiledTestResources.problemsOf(() -> read("images"));
        TileMap map = files.resources.getResource(TileMap.class, "images");
        assertEquals(6, map.layers().size(), "without the one left out");
        ImageLayer sky = (ImageLayer) map.layers().get(0), mist = (ImageLayer) map.layers().get(2);
        assertEquals("blocks", sky.image().getDataName());
        assertTrue(sky.repeatsX());
        assertFalse(sky.repeatsY());
        assertEquals(0.5f, sky.parallaxX());
        assertTrue(mist.repeatsY());

        List<TileMapSlice> slices = map.slices();
        assertEquals(3, slices.size());
        assertSame(sky, slices.get(0).imageLayer());
        assertEquals(0, slices.get(0).firstLayerIndex());
        assertEquals(0, slices.get(0).lastLayerIndex());
        assertEquals(-8f, slices.get(0).offsetY());
        assertEquals(0, slices.get(0).firstTileLayer());
        assertEquals(-1, slices.get(0).lastTileLayer(), "no tile layer");
        assertNull(slices.get(1).imageLayer());
        assertEquals(1, slices.get(1).firstLayerIndex());
        assertEquals(3, slices.get(1).lastLayerIndex(), "not cut by the invisible image");
        assertSame(map.layers().get(5), slices.get(2).imageLayer());
        assertEquals(2, map.tileLayerCount());

        assertEquals(2, problems.size(), problems.toString());
        assertTrue(problems.get(0).message().contains("the transparent color of the image layer 7 Frame"),
                problems.toString());
        assertTrue(problems.get(1).message().contains("the image layer 8 Missing left out"), problems.toString());
        assertTrue(problems.get(1).message().contains("../textures/sky.png"), problems.toString());
    }

    // The image of a visible layer loaded with the map, the one of an invisible layer not asked for
    @Test
    void theImageOfAVisibleLayerIsADependency() {
        List<DataType> dependencies = DataTypeTestAccess.dependencies(read("images"));
        assertTrue(dependencies.contains(files.resources.getResource(TextureData.class, "blocks")), "Sky");
        assertFalse(dependencies.contains(files.resources.getResource(TextureData.class, "icons")), "Mist");
    }

    @ParameterizedTest
    @CsvSource({
            "infinite, infinite map",
            "isometric, isometric map",
            "zstd, compression zstd",
            "bomb, more data than the tiles",
            "short, has 11 tiles",
            "unknown-gid, gid 50",
            "list, property Broken: a list needs an array"
    })
    void refusedMaps(String name, String reason) {
        TileMap map = files.resources.getResource(TileMap.class, name);
        assertNotNull(map, name);
        ResourceException failure = assertThrows(ResourceException.class, () -> files.tileMaps.initWithFile(map));
        assertTrue(failure.getMessage().contains("bad/" + name + ".tmj"), failure.getMessage());
        assertTrue(failure.getMessage().contains(reason), failure.getMessage());
    }
}
