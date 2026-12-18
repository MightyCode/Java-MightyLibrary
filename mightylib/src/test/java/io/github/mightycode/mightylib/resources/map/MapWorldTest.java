package io.github.mightycode.mightylib.resources.map;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapWorldTest {
    private static MapWorld.Placement map(String name, int x, int y, int width, int height) {
        return new MapWorld.Placement(name, "maps/" + name + ".tmj", x, y, width, height);
    }

    private static MapWorld world(MapWorld.Placement... placements) {
        MapWorld world = new MapWorld("world", "maps/world.world");
        world.setPlacements(Arrays.asList(placements));
        return world;
    }

    private static List<String> names(List<MapWorld.Placement> placements) {
        List<String> names = new ArrayList<>();
        for (MapWorld.Placement placement : placements)
            names.add(placement.mapName());
        return names;
    }

    private static List<String> neighbours(MapWorld world, String map, float margin, int depth) {
        List<MapWorld.Placement> out = new ArrayList<>();
        assertTrue(world.neighbours(map, margin, depth, out));
        return names(out);
    }

    @Test
    void mapAtIncludesTheLeftAndTopEdgesOnly() {
        MapWorld world = world(map("a", 0, 0, 100, 50), map("b", 100, 0, 100, 50));

        assertEquals("a", world.mapAt(0, 0).mapName());
        assertEquals("a", world.mapAt(99.5f, 49.5f).mapName());
        assertEquals("b", world.mapAt(100, 0).mapName());
        assertNull(world.mapAt(200, 0));
        assertNull(world.mapAt(0, 50));
        assertNull(world.mapAt(-0.5f, 10));
    }

    @Test
    void mapAtGivesTheFirstOfOverlappingMaps() {
        MapWorld world = world(map("first", 0, 0, 100, 100), map("second", 50, 50, 100, 100));

        assertEquals("first", world.mapAt(75, 75).mapName());
        assertEquals("second", world.mapAt(125, 125).mapName());
    }

    @Test
    void placementAndContainsByName() {
        MapWorld.Placement a = map("a", -320, 0, 1120, 270);
        MapWorld world = world(a, map("b", 800, 0, 800, 270));

        assertSame(a, world.placement("a"));
        assertTrue(world.contains("b"));
        assertFalse(world.contains("c"));
        assertNull(world.placement("c"));
        assertEquals(2, world.placements().size());
    }

    @Test
    void aMapNamedTwiceKeepsItsFirstPlacementOnly() {
        MapWorld.Placement first = map("a", 0, 0, 10, 10);
        MapWorld world = world(first, map("b", 10, 0, 10, 10), map("a", 5, 0, 10, 10), map("b", 20, 0, 10, 10),
                map("a", 100, 0, 10, 10));

        assertSame(first, world.placement("a"));
        assertEquals(Arrays.asList("a", "b"), names(world.placements()));
        // Neither the map itself nor a neighbour twice
        assertEquals(List.of("b"), neighbours(world, "a", 0, 2));
        // The point of a left out placement is out of the world
        assertNull(world.mapAt(105, 5));
    }

    @Test
    void mapsTouchingByAnEdgeAreNeighbours() {
        MapWorld world = world(map("a", 0, 0, 100, 100), map("right", 100, 20, 100, 100),
                map("below", 50, 100, 100, 100), map("far", 300, 0, 100, 100));

        assertEquals(Arrays.asList("right", "below"), neighbours(world, "a", 0, 1));
    }

    @Test
    void aCornerAloneIsNotANeighbour() {
        MapWorld world = world(map("a", 0, 0, 100, 100), map("corner", 100, 100, 100, 100));

        assertEquals(List.of(), neighbours(world, "a", 0, 1));
        // A margin does not make a diagonal map a neighbour
        assertEquals(List.of(), neighbours(world, "a", 50, 1));
    }

    @Test
    void theMarginReachesMapsThatDoNotTouch() {
        MapWorld world = world(map("a", 0, 0, 100, 100), map("gap10", 110, 0, 100, 100));

        assertEquals(List.of(), neighbours(world, "a", 0, 1));
        assertEquals(List.of(), neighbours(world, "a", 9.5f, 1));
        assertEquals(List.of("gap10"), neighbours(world, "a", 10, 1));
    }

    @Test
    void overlappingMapsAreNeighbours() {
        MapWorld world = world(map("a", 0, 0, 100, 100), map("inside", 25, 25, 10, 10));

        assertEquals(List.of("inside"), neighbours(world, "a", 0, 1));
    }

    @Test
    void theDepthFollowsTheChainOfNeighboursClosestFirst() {
        // e - a - b - c - d in a row, listed out of order in the file
        MapWorld world = world(map("c", 200, 0, 100, 100), map("a", 0, 0, 100, 100), map("d", 300, 0, 100, 100),
                map("b", 100, 0, 100, 100), map("e", -100, 0, 100, 100));

        assertEquals(List.of(), neighbours(world, "b", 0, 0));
        assertEquals(Arrays.asList("c", "a"), neighbours(world, "b", 0, 1));
        assertEquals(Arrays.asList("c", "a", "d", "e"), neighbours(world, "b", 0, 2));
        assertEquals(Arrays.asList("b", "e", "c"), neighbours(world, "a", 0, 2));
        assertEquals(Arrays.asList("b", "e", "c", "d"), neighbours(world, "a", 0, 10));
    }

    @Test
    void neighboursOfAnUnknownMapIsFalseAndEmpty() {
        MapWorld world = world(map("a", 0, 0, 100, 100));
        List<MapWorld.Placement> out = new ArrayList<>(List.of(map("stale", 0, 0, 1, 1)));

        assertFalse(world.neighbours("nope", 0, 1, out));
        assertTrue(out.isEmpty());
    }

    @Test
    void aNegativeSizeIsRefused() {
        assertThrows(IllegalArgumentException.class, () -> map("a", 0, 0, -1, 10));
    }
}
