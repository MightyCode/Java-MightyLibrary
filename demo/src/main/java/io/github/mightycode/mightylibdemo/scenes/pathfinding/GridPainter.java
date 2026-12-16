package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.List;

// The drawing shared by the zones of Pathfinding2D: the cells of a WallGrid, a marked cell, the bars of a path; one
// rectangle moved and drawn again for each
final class GridPainter {
    private static final Color4f FLOOR = new Color4f(0.18f, 0.2f, 0.25f, 1f);
    private static final Color4f WALL = new Color4f(0.03f, 0.03f, 0.05f, 1f);
    // The width of the bar between two nodes of a path, in units of the world
    private static final float BAR = 8f;

    private RectangleRenderer rectangle;

    void launch() {
        rectangle = new RectangleRenderer("colorShape2D");
    }

    // Each cell, a wall or the floor, a gap of one unit between two cells
    void cells(WallGrid grid) {
        for (int y = 0; y < grid.rows(); ++y) {
            for (int x = 0; x < grid.columns(); ++x)
                cell(grid, x, y, 1, grid.isWall(x, y) ? WALL : FLOOR);
        }
    }

    // A cell drawn smaller by this margin on each side
    void cell(WallGrid grid, int x, int y, float margin, Color4f color) {
        rectangle(grid.cellLeft(x) + margin, grid.cellTop(y) + margin, grid.cell() - 2 * margin,
                grid.cell() - 2 * margin, color);
    }

    // A bar between two consecutive points (the links of the grid are horizontal or vertical)
    void bars(List<Vector2f> points, Color4f color) {
        for (int i = 0; i + 1 < points.size(); ++i) {
            Vector2f a = points.get(i);
            Vector2f b = points.get(i + 1);
            rectangle(Math.min(a.x, b.x) - BAR / 2f, Math.min(a.y, b.y) - BAR / 2f,
                    Math.abs(a.x - b.x) + BAR, Math.abs(a.y - b.y) + BAR, color);
        }
    }

    // A square of this side around a point
    void square(Vector2f center, float side, Color4f color) {
        rectangle(center.x - side / 2f, center.y - side / 2f, side, side, color);
    }

    private void rectangle(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(width, height);
        rectangle.display();
    }

    void unload() {
        if (rectangle != null) {
            rectangle.unload();
            rectangle = null;
        }
    }
}
