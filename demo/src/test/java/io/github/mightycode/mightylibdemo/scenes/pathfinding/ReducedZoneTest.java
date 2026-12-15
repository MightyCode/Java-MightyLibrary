package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.algorithms.graph.ReducedGraph;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The links drawn by the zone reduced of Pathfinding2D: each link between two intersections once
class ReducedZoneTest {
    @Test
    void aLinkKnownByItsTwoIntersectionsIsDrawnOnce() {
        // One corridor of five cells: its two ends are intersections (one neighbor), the three cells between them
        WallGrid grid = new WallGrid(5, 1, 10, 0, 0);

        List<List<Vector2f>> links = ReducedZone.Links(ReducedGraph.constructFrom(grid.graph()));

        assertEquals(1, links.size());
        assertEquals(5, links.get(0).size());
    }

    @Test
    void aLoopBackToTheSameIntersectionIsDrawnOnce() {
        // A ring of eight cells around a wall, with a tail of one cell out of its left side: the cell where the tail
        // joins the ring has three neighbors, the end of the tail one
        WallGrid grid = new WallGrid(5, 5, 10, 0, 0);
        grid.fill(true);
        for (int y = 1; y <= 3; ++y) {
            for (int x = 1; x <= 3; ++x)
                grid.setWall(x, y, x == 2 && y == 2);
        }
        grid.setWall(0, 2, false);

        List<List<Vector2f>> links = ReducedZone.Links(ReducedGraph.constructFrom(grid.graph()));

        // The tail, between its two intersections without cell between them, and the ring, from the intersection to
        // itself through the seven other cells
        List<Integer> sizes = new ArrayList<>();
        for (List<Vector2f> link : links)
            sizes.add(link.size());
        sizes.sort(Integer::compare);
        assertEquals(List.of(2, 9), sizes);
    }
}
