package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The generic model filled by hand: layers in order, objects, properties and zones of the tiles at a position
class TileMapModelTest {
    private static final Vector2i SIZE = new Vector2i(3, 2);

    // A tile set of 4 x 1 tiles of 16 px, with rotations and flips (16 ids per tile)
    private static TileSet tileSet() throws ReflectiveOperationException {
        TileSet tileSet = new TileSet("set", "set.tsj");
        Field number = TileSet.class.getDeclaredField("tileNumber");
        number.setAccessible(true);
        ((Vector2i) number.get(tileSet)).set(4, 1);
        Field size = TileSet.class.getDeclaredField("tileSize");
        size.setAccessible(true);
        ((Vector2i) size.get(tileSet)).set(16, 16);
        tileSet.setTileParameters(true, true);
        return tileSet;
    }

    private static TileLayer tiles(String name, int id) {
        TileLayer layer = new TileLayer(SIZE, new MapLayer.Attributes().id(id).name(name));
        for (int y = 0; y < SIZE.y; ++y)
            for (int x = 0; x < SIZE.x; ++x)
                layer.setTileType(x, y, -1);
        return layer;
    }

    @Test
    void layersInOrderAndObjectsById() {
        TileMap map = new TileMap("room", "room.tmj");
        TileLayer back = tiles("Background", 1);
        TileLayer back2 = tiles("Background", 2);
        MapObject spawn = MapObject.builder(7).point(10, 20).className("PlayerSpawner").build();
        ObjectLayer objects = new ObjectLayer(new MapLayer.Attributes().id(3).name("Objects").visible(false),
                List.of(spawn));
        TileLayer front = tiles("Foreground", 4);

        map.setLayers(SIZE, List.of(back, back2, objects, front));
        map.setTileType(2, 1, 1, 5);
        map.setProperties(MapProperties.builder().className("Room").decimal("Lighting", 0.5).build());

        assertEquals(List.of(back, back2, objects, front), map.layers());
        assertEquals(2, objects.index());
        assertEquals(3, front.index());
        assertEquals(2, front.tileLayerNumber(), "numbered among the tile layers");
        assertEquals(3, map.tileLayerCount());
        assertSame(front, map.tileLayer(2));
        assertEquals(5, map.getTileType(2, 1, 1));
        assertEquals(5, map.getTileType(TileLayer.DEFAULT_CATEGORY_NAME, 2, 1, 1));
        assertSame(spawn, map.object(7));
        assertNull(map.object(8));
        assertEquals(1, map.objectCount());
        assertFalse(objects.isVisible());
        assertEquals("Room", map.properties().className());
        assertEquals(0.5f, map.properties().getFloat("Lighting", 0));

        MapObject twin = MapObject.builder(7).point(0, 0).build();
        assertThrows(IllegalArgumentException.class, () -> new TileMap("twins", "twins.tmj").setLayers(SIZE,
                List.of(new ObjectLayer(new MapLayer.Attributes(), List.of(spawn)),
                        new ObjectLayer(new MapLayer.Attributes(), List.of(twin)))));
    }

    // Tile layers in a row form a slice; another layer cuts it; a map without tile layers has none
    @Test
    void slicesOfTheTileLayers() {
        TileMap map = new TileMap("room", "room.tmj");
        ObjectLayer first = new ObjectLayer(new MapLayer.Attributes().id(1), List.of());
        ObjectLayer middle = new ObjectLayer(new MapLayer.Attributes().id(4), List.of());
        map.setLayers(SIZE, List.of(first, tiles("A", 2), tiles("B", 3), middle, tiles("C", 5)));

        List<TileMapSlice> slices = map.slices();
        assertEquals(2, slices.size());
        assertEquals(0, slices.get(0).index());
        assertEquals(0, slices.get(0).firstTileLayer());
        assertEquals(1, slices.get(0).lastTileLayer());
        assertEquals(1, slices.get(0).firstLayerIndex());
        assertEquals(2, slices.get(0).lastLayerIndex());
        assertEquals(2, slices.get(1).firstTileLayer());
        assertEquals(2, slices.get(1).lastTileLayer());
        assertEquals(4, slices.get(1).firstLayerIndex());
        assertEquals(4, slices.get(1).lastLayerIndex());

        TileMap objectsOnly = new TileMap("objects", "objects.tmj");
        objectsOnly.setLayers(SIZE, List.of(first));
        assertTrue(objectsOnly.slices().isEmpty());

        TileMap engine = new TileMap("map", "map.tilemap");
        engine.setInformation(SIZE, new TileLayer[]{tiles("", 0), tiles("", 0)}, new String[]{"Back", "Front"},
                new int[]{0, 1});
        assertEquals(1, engine.slices().size(), "the engine's format: one slice");
        assertEquals(1, engine.slices().get(0).lastTileLayer());
    }

    private static TileLayer tiles(MapLayer.Attributes attributes) {
        return new TileLayer(SIZE, attributes);
    }

    private static MapLayer.Attributes light(String reception) {
        return new MapLayer.Attributes().properties(MapProperties.builder()
                .string(MapLayer.LIGHT_RECEPTION_PROPERTY, reception).build());
    }

    private static List<TileMapSlice> slicesOf(MapLayer... layers) {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(SIZE, List.of(layers));
        return map.slices();
    }

    // Each drawing attribute cuts a slice, the same ones share it
    @Test
    void aDrawingAttributeCutsTheSlices() {
        List<Supplier<MapLayer.Attributes>> looks = List.of(
                () -> new MapLayer.Attributes().opacity(0.5f),
                () -> new MapLayer.Attributes().tint(0xFF00FF00),
                () -> new MapLayer.Attributes().offset(1, 0),
                () -> new MapLayer.Attributes().offset(0, 1),
                () -> new MapLayer.Attributes().parallax(0.5f, 1),
                () -> new MapLayer.Attributes().parallax(1, 0.5f),
                () -> light("AMBIENT"));
        for (int i = 0; i < looks.size(); ++i) {
            Supplier<MapLayer.Attributes> look = looks.get(i);
            List<TileMapSlice> slices = slicesOf(tiles("A", 1), tiles(look.get()), tiles(look.get()), tiles("D", 4));
            assertEquals(3, slices.size(), "attribute " + i);
            assertEquals(1, slices.get(1).firstTileLayer());
            assertEquals(2, slices.get(1).lastTileLayer());
            assertEquals(1, slices.get(1).firstLayerIndex());
            assertEquals(2, slices.get(1).lastLayerIndex());
            assertEquals(i != 6, slices.get(1).usesDrawingAttributes());
            assertEquals(i >= 2 && i != 6, slices.get(1).isShifted());
            assertFalse(slices.get(0).usesDrawingAttributes());
            assertEquals(3, slices.get(2).firstTileLayer());
        }
        assertEquals(ELightReception2D.AMBIENT, slicesOf(tiles(light("AMBIENT"))).get(0).lightReception());
    }

    // A name that is no reception: INHERIT, reported with its layer
    @Test
    void anUnknownLightReceptionIsReported() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(SIZE, List.of(tiles(light("INHERIT")), tiles(light("Dark").id(3).name("Ground"))));
        assertEquals(ELightReception2D.INHERIT, map.layers().get(1).lightReception());

        List<String> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING && entry.message().startsWith("Map room:"))
                warnings.add(entry.message());
        };
        Logger.AddListener(listener);
        try {
            map.reportLightReceptions();
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of("Map room: property LightReception of the layer 3 Ground is not one of [INHERIT, FULL,"
                + " AMBIENT, NONE], INHERIT is used"), warnings);
    }

    // An invisible layer is not drawn: it cuts nothing and gives no attribute
    @Test
    void anInvisibleLayerDoesNotCutTheSlices() {
        TileLayer hidden = tiles(new MapLayer.Attributes().visible(false).opacity(0.5f));
        List<TileMapSlice> slices = slicesOf(hidden, tiles("A", 2),
                tiles(new MapLayer.Attributes().visible(false).tint(0)), tiles("B", 4));
        assertEquals(1, slices.size());
        assertEquals(0, slices.get(0).firstTileLayer());
        assertEquals(3, slices.get(0).lastTileLayer());
        assertEquals(1f, slices.get(0).opacity(), "the one of the first visible layer");

        assertEquals(1, slicesOf(tiles(new MapLayer.Attributes().visible(false))).size(), "all invisible");
    }

    @Test
    void engineFormatLayersAreTheLayersOfTheMap() {
        TileMap map = new TileMap("map", "map.tilemap");
        TileLayer[] layers = {tiles("", 0), tiles("", 0)};
        map.setInformation(SIZE, layers, new String[]{"Back", "Front"}, new int[]{0, 1});

        assertEquals(List.of(layers[0], layers[1]), map.layers());
        assertEquals(1, layers[1].tileLayerNumber());
        assertEquals(0, map.objectCount());
        assertSame(MapProperties.EMPTY, map.properties());
    }

    @Test
    void propertiesAndZonesOfTheTileAtAPosition() throws ReflectiveOperationException {
        TileSet tileSet = tileSet();
        TileShape halfTop = TileShape.box(EMapObjectShape.RECTANGLE, 0, 0, 16, 8, "", MapProperties.EMPTY);
        tileSet.setTile(2, MapProperties.builder().className("Ground").bool("Climbable", true).build(),
                List.of(halfTop));

        TileMap map = new TileMap("room", "room.tmj");
        map.addTileset(tileSet, 1);
        TileLayer layer = tiles("Ground", 1);
        layer.setTileType(0, 0, 1 + 2 * 16);                 // tile 2, as drawn
        layer.setTileType(1, 0, 1 + tileSet.getOrientedId(2, 4 + 1));  // flipped horizontally, then a quarter turn
        layer.setTileType(2, 0, 1 + 3 * 16);                 // a tile without properties
        map.setLayers(SIZE, List.of(layer));

        assertTrue(map.tileProperties(0, 0, 0).getBool("Climbable", false));
        assertEquals("Ground", map.tileProperties(0, 1, 0).className(), "the properties don't depend on the orientation");
        assertSame(MapProperties.EMPTY, map.tileProperties(0, 2, 0));
        assertSame(MapProperties.EMPTY, map.tileProperties(0, 0, 1), "empty tile");

        assertEquals(List.of(halfTop), map.tileShapes(0, 0, 0));
        List<TileShape> turned = map.tileShapes(0, 1, 0);
        assertEquals(1, turned.size());
        assertEquals(8f, turned.get(0).x(), "the top half becomes the right half");
        assertEquals(0f, turned.get(0).y());
        assertEquals(8f, turned.get(0).width());
        assertEquals(16f, turned.get(0).height());
        assertTrue(map.tileShapes(0, 2, 0).isEmpty());
        assertTrue(map.tileShapes(0, 0, 1).isEmpty());
        assertEquals(16, map.tileWidth(), "the tile size of the first tile set");
    }

    @Test
    void reloadExchangesLayersObjectsAndProperties() {
        TileMap map = new TileMap("room", "room.tmj");
        map.setLayers(SIZE, List.of(new ObjectLayer(new MapLayer.Attributes(),
                List.of(MapObject.builder(1).point(0, 0).build()))));
        map.setProperties(MapProperties.builder().integer("Version", 1).build());
        map.setTileSize(16, 16);

        TileMap newer = new TileMap("room", "room.tmj");
        TileLayer layer = tiles("Only", 1);
        newer.setLayers(SIZE, List.of(layer));
        newer.setProperties(MapProperties.builder().integer("Version", 2).build());
        newer.setTileSize(8, 8);

        map.swapContent(newer);
        assertEquals(List.of(layer), map.layers());
        assertNull(map.object(1), "the objects of the previous version are gone");
        assertEquals(2, map.properties().getInt("Version", 0));
        assertEquals(8, map.tileWidth());
        assertEquals(1, newer.properties().getInt("Version", 0), "the copy gets the previous version");
        assertNotNull(newer.object(1));

        map.internUnload();
        assertTrue(map.layers().isEmpty());
        assertSame(MapProperties.EMPTY, map.properties());
    }

    @Test
    void tileSetTilesAndOrientedIds() throws ReflectiveOperationException {
        TileSet tileSet = tileSet();
        assertEquals(2 * 16 + 4 * 2 + 3, tileSet.getOrientedId(2, 11));
        assertEquals(11, tileSet.getTileOrientation(tileSet.getOrientedId(2, 11)));
        tileSet.setTile(1, MapProperties.builder().bool("Collision", true).build(), List.of());
        assertTrue(tileSet.tileProperties(1).getBool("Collision", false));
        assertTrue(tileSet.tileShapes(1).isEmpty());
        tileSet.setTile(1, MapProperties.EMPTY, List.of());
        assertTrue(tileSet.describedTiles().isEmpty());

        TileSet plain = new TileSet("plain", "plain.tsj");
        assertEquals(3, plain.getOrientedId(3, 0));
        assertThrows(IllegalArgumentException.class, () -> plain.getOrientedId(3, 1));
    }
}
