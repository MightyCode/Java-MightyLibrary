package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.algorithms.graph.Graph;
import io.github.mightycode.mightylib.algorithms.graph.Node;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The grid of the zones of Pathfinding2D: graph of the free cells linked to four neighbors, cell under a point
class WallGridTest {
    @Test
    void eachFreeCellIsLinkedToItsFourNeighbors() {
        WallGrid grid = new WallGrid(3, 3, 10, 0, 0);
        Graph graph = grid.graph();

        assertEquals(9, graph.size());
        // The center has four neighbors, a side three, a corner two
        assertEquals(4, grid.node(1, 1).size());
        assertEquals(3, grid.node(1, 0).size());
        assertEquals(2, grid.node(0, 0).size());
        assertTrue(grid.node(0, 0).contains(grid.node(1, 0)));
        assertTrue(grid.node(0, 0).contains(grid.node(0, 1)));
        // No diagonal
        assertFalse(grid.node(0, 0).contains(grid.node(1, 1)));
    }

    @Test
    void aWallIsLeftOutOfTheGraphAndOfTheLinks() {
        WallGrid grid = new WallGrid(3, 3, 10, 0, 0);
        Graph before = grid.graph();

        grid.setWall(1, 1, true);
        Graph after = grid.graph();

        assertNotSame(before, after);
        assertEquals(8, after.size());
        assertEquals(8, grid.freeCells());
        assertNull(grid.node(1, 1));
        assertEquals(2, grid.node(1, 0).size());
        assertFalse(after.containsId(4));
    }

    @Test
    void theGraphIsBuiltAgainOnlyAfterAChange() {
        WallGrid grid = new WallGrid(2, 2, 10, 0, 0);
        Graph graph = grid.graph();

        assertSame(graph, grid.graph());
        // The same state: nothing to build again
        grid.setWall(0, 0, false);
        assertSame(graph, grid.graph());

        grid.fill(true);
        assertEquals(0, grid.graph().size());
        assertEquals(0, grid.freeCells());
    }

    @Test
    void aPointOutOfTheGridHasNoCell() {
        WallGrid grid = new WallGrid(4, 2, 10, 0, 0);

        assertEquals(new Vector2i(0, 0), grid.cellAt(0, 0));
        assertEquals(new Vector2i(3, 1), grid.cellAt(39.9f, 19.9f));
        assertNull(grid.cellAt(-0.1f, 5));
        assertNull(grid.cellAt(5, -0.1f));
        assertNull(grid.cellAt(40, 5));
        assertNull(grid.cellAt(5, 20));
    }

    @Test
    void theOriginMovesTheCellsAndTheNodes() {
        WallGrid grid = new WallGrid(4, 2, 10, 100, 50);

        assertNull(grid.cellAt(5, 5));
        assertEquals(new Vector2i(0, 0), grid.cellAt(100, 50));
        assertEquals(new Vector2i(2, 1), grid.cellAt(125, 65));
        assertEquals(120f, grid.cellLeft(2));
        assertEquals(60f, grid.cellTop(1));

        Node node = grid.node(2, 1);
        assertEquals(new Vector2f(125, 65), node.getPosition());
        // y * columns + x
        assertEquals(6, node.getId());
    }

    @Test
    void aGridNeedsCellsAndASize() {
        assertThrows(IllegalArgumentException.class, () -> new WallGrid(0, 2, 10, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new WallGrid(2, 2, 0, 0, 0));
    }
}
