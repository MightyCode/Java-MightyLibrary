package io.github.mightycode.mightylib.resources.map;

import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The box of every shape, the points relative to it
class MapObjectTest {
    @Test
    void polygonBoxAndPointsRelativeToIt() {
        MapObject polygon = MapObject.builder(4).polygon(100, 50, new float[]{0, 0, 20, -10, -5, 8}).build();

        assertEquals(EMapObjectShape.POLYGON, polygon.shape());
        assertEquals(95f, polygon.x());
        assertEquals(40f, polygon.y());
        assertEquals(25f, polygon.width());
        assertEquals(18f, polygon.height());
        assertEquals(3, polygon.pointCount());
        assertEquals(5f, polygon.pointX(0));
        assertEquals(10f, polygon.pointY(0));
        assertEquals(25f, polygon.pointX(1));
        assertEquals(0f, polygon.pointY(1));
        assertEquals(0f, polygon.pointX(2));
        assertEquals(18f, polygon.pointY(2));
    }

    @Test
    void shapesAndUnits() {
        MapObject point = MapObject.builder(1).point(-3.5f, 8).name("spawn").build();
        assertEquals(EMapObjectShape.POINT, point.shape());
        assertEquals(-3.5f, point.x(), "an object may be out of the map");
        assertEquals(0f, point.width());
        assertEquals(0, point.pointCount());
        assertNull(point.tileSet());
        assertEquals(-1, point.tileId());

        MapObject rectangle = MapObject.builder(2).rectangle(32, 16, 3.625f, 16).build();
        assertEquals(new Vector4f(2, 1, 3.625f / 16, 1), rectangle.boxInUnits(16, new Vector4f()));

        // By the property pixelsPerUnit of its map; without it, the project (1 without engine)
        TileMap map = new TileMap("map", "map.tilemap");
        assertEquals(new Vector4f(32, 16, 3.625f, 16), rectangle.boxInUnits(map, new Vector4f()));
        map.setProperties(MapProperties.builder().integer("pixelsPerUnit", 16).build());
        assertEquals(new Vector4f(2, 1, 3.625f / 16, 1), rectangle.boxInUnits(map, new Vector4f()));
        map.setProperties(MapProperties.builder().decimal("pixelsPerUnit", -2).build());
        assertEquals(1f, map.pixelsPerUnit(), "not a number > 0: the project");

        TileSet tileSet = new TileSet("set", "set.tileset");
        MapObject tile = MapObject.builder(3).tile(0, 0, 16, 16, tileSet, 5, 4).build();
        assertEquals(EMapObjectShape.TILE, tile.shape());
        assertSame(tileSet, tile.tileSet());
        assertEquals(5, tile.tileId());
        assertEquals(4, tile.tileOrientation());

        assertThrows(IllegalArgumentException.class, () -> MapObject.builder(0));
        assertThrows(IllegalArgumentException.class, () -> MapObject.builder(1).polygon(0, 0, new float[]{1, 2, 3}));
    }

    @Test
    void tileShapePath() {
        TileShape shape = TileShape.path(EMapObjectShape.POLYLINE, 2, 3, new float[]{0, 0, 4, 2},
                "edge", MapProperties.EMPTY);
        assertEquals(2f, shape.x());
        assertEquals(3f, shape.y());
        assertEquals(4f, shape.width());
        assertEquals(2f, shape.height());
        assertThrows(IllegalArgumentException.class, () -> TileShape.box(EMapObjectShape.TILE, 0, 0, 1, 1, "",
                MapProperties.EMPTY));
        assertThrows(IllegalArgumentException.class, () -> TileShape.box(EMapObjectShape.POLYGON, 0, 0, 1, 1, "",
                MapProperties.EMPTY));
    }
}
