package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.algorithms.graph.Graph;
import io.github.mightycode.mightylib.algorithms.graph.Node;
import org.joml.Vector2i;

/**
 * A grid of cells, each free or a wall, placed in the world, without GL: its Graph has one Node per free cell (at the
 * center of the cell, id = y * columns + x) linked to its four free neighbors, built again on demand after a change
 * of the walls. The grids of the zones of Pathfinding2D.
 */
public final class WallGrid {
    private final int columns;
    private final int rows;
    private final float cell;
    private final float left;
    private final float top;
    private final boolean[][] walls;

    private Graph graph;
    private Node[][] nodes;

    /**
     * @param cell the size of a cell, in units of the world
     * @param left the left side of the grid in the world
     * @param top  the top side of the grid in the world
     */
    public WallGrid(int columns, int rows, float cell, float left, float top) {
        if (columns <= 0 || rows <= 0 || cell <= 0)
            throw new IllegalArgumentException("A grid needs columns, rows and a size of cell: " + columns + " x "
                    + rows + ", " + cell);
        this.columns = columns;
        this.rows = rows;
        this.cell = cell;
        this.left = left;
        this.top = top;
        walls = new boolean[rows][columns];
    }

    public int columns() {
        return columns;
    }

    public int rows() {
        return rows;
    }

    /** The size of a cell, in units of the world. */
    public float cell() {
        return cell;
    }

    /** The left side of the cell of this column, in the world. */
    public float cellLeft(int x) {
        return left + x * cell;
    }

    /** The top side of the cell of this row, in the world. */
    public float cellTop(int y) {
        return top + y * cell;
    }

    public boolean isWall(int x, int y) {
        return walls[y][x];
    }

    /** Makes the cell a wall or free; the graph is built again at its next use. */
    public void setWall(int x, int y, boolean wall) {
        if (walls[y][x] == wall)
            return;
        walls[y][x] = wall;
        graph = null;
    }

    /** Makes every cell a wall or free. */
    public void fill(boolean wall) {
        for (int y = 0; y < rows; ++y) {
            for (int x = 0; x < columns; ++x)
                walls[y][x] = wall;
        }
        graph = null;
    }

    /** The cell under this point of the world, null when the point is out of the grid. */
    public Vector2i cellAt(float worldX, float worldY) {
        int x = (int) Math.floor((worldX - left) / cell);
        int y = (int) Math.floor((worldY - top) / cell);
        if (x < 0 || x >= columns || y < 0 || y >= rows)
            return null;
        return new Vector2i(x, y);
    }

    /** The number of cells that are not walls. */
    public int freeCells() {
        int free = 0;
        for (int y = 0; y < rows; ++y) {
            for (int x = 0; x < columns; ++x) {
                if (!walls[y][x])
                    ++free;
            }
        }
        return free;
    }

    /** The graph of the free cells, built again when the walls changed since the last call. */
    public Graph graph() {
        if (graph == null)
            build();
        return graph;
    }

    /** The node of the cell in graph(), null for a wall. */
    public Node node(int x, int y) {
        graph();
        return nodes[y][x];
    }

    private void build() {
        graph = new Graph();
        nodes = new Node[rows][columns];

        for (int y = 0; y < rows; ++y) {
            for (int x = 0; x < columns; ++x) {
                if (walls[y][x])
                    continue;
                nodes[y][x] = new Node((long) y * columns + x, cellLeft(x) + cell / 2f, cellTop(y) + cell / 2f);
                graph.add(nodes[y][x]);
            }
        }

        for (int y = 0; y < rows; ++y) {
            for (int x = 0; x < columns; ++x) {
                if (nodes[y][x] == null)
                    continue;
                if (x + 1 < columns && nodes[y][x + 1] != null) {
                    nodes[y][x].add(nodes[y][x + 1]);
                    nodes[y][x + 1].add(nodes[y][x]);
                }
                if (y + 1 < rows && nodes[y + 1][x] != null) {
                    nodes[y][x].add(nodes[y + 1][x]);
                    nodes[y + 1][x].add(nodes[y][x]);
                }
            }
        }
    }
}
