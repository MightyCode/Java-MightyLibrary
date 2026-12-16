package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.algorithms.graph.NodeIntersection;
import io.github.mightycode.mightylib.algorithms.graph.NodeIntersectionList;
import io.github.mightycode.mightylib.algorithms.graph.ReducedGraph;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * ReducedGraph: the graph of the free cells of a grid (WallGrid) reduced to its intersections (nodes with other than
 * two neighbors, white squares); the cells between two intersections are drawn as one colored link. Left click
 * paints or erases walls, and the reduced graph is built again.
 */
public final class ReducedZone {
    private static final Color4f INTERSECTION = new Color4f(0.95f, 0.95f, 0.95f, 1f);
    private static final Color4f[] LINKS = {
            new Color4f(0.95f, 0.6f, 0.2f, 1f), new Color4f(0.3f, 0.75f, 0.95f, 1f),
            new Color4f(0.5f, 0.9f, 0.4f, 1f), new Color4f(0.9f, 0.4f, 0.75f, 1f),
            new Color4f(0.95f, 0.9f, 0.3f, 1f), new Color4f(0.6f, 0.5f, 0.95f, 1f)
    };
    // The side of the square of an intersection, in units of the world
    private static final float INTERSECTION_SIDE = 18f;

    private final DemoZoneArea area;
    private final WallGrid grid;
    private final WallBrush brush;
    private final GridPainter painter = new GridPainter();

    // Each link between two intersections: its positions, from an intersection to the other through its sub-nodes
    private final List<List<Vector2f>> links = new ArrayList<>();
    private final List<Vector2f> intersections = new ArrayList<>();

    private Text counts;

    // rect = {left, top, width, height} in units of the world
    public ReducedZone(float[] rect) {
        area = new DemoZoneArea(rect);
        grid = new WallGrid(PathsZone.COLUMNS, PathsZone.ROWS, PathsZone.CELL, rect[0] + DemoZoneArea.MARGIN,
                rect[1] + PathsZone.GRID_TOP);
        brush = new WallBrush(grid, (x, y) -> false);
    }

    public void launch() {
        area.launch();
        painter.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Reduced graph: intersections and links");
        counts = area.text(DemoZoneArea.MARGIN, 48, 20);

        // Corridors one cell wide: five rows, linked by two passages between each pair (shifted from pair to pair)
        int columns = grid.columns();
        grid.fill(true);
        for (int y = 1; y < grid.rows(); y += 3) {
            for (int x = 1; x < columns - 1; ++x)
                grid.setWall(x, y, false);
            if (y + 3 < grid.rows()) {
                for (int passage : new int[]{3 + y * 2, 17 + y}) {
                    grid.setWall(passage, y + 1, false);
                    grid.setWall(passage, y + 2, false);
                }
            }
        }

        reduce();
    }

    // Reduces the graph of the grid again and keeps what is drawn
    private void reduce() {
        ReducedGraph reduced = ReducedGraph.constructFrom(grid.graph());
        intersections.clear();
        for (NodeIntersection intersection : reduced.getNodes())
            intersections.add(intersection.getPosition());
        links.clear();
        links.addAll(Links(reduced));

        counts.setText(grid.freeCells() + " free cells, " + reduced.size() + " intersections, " + links.size()
                + " links");
    }

    // Each link between two intersections once: its positions, from an intersection to the other through its sub-nodes
    static List<List<Vector2f>> Links(ReducedGraph reduced) {
        List<List<Vector2f>> links = new ArrayList<>();
        for (NodeIntersection intersection : reduced.getNodes()) {
            for (NodeIntersectionList link : intersection.getNodes()) {
                // Each link is known by both of its intersections: drawn once. A loop back to the same intersection
                // is known twice by it, once each way: kept the way its first sub-node has the smaller id
                long to = link.getReferenceNodeTo().getId();
                if (to < intersection.getId())
                    continue;
                if (to == intersection.getId() && link.size() > 1
                        && link.get(0).getId() > link.get(link.size() - 1).getId())
                    continue;
                List<Vector2f> points = new ArrayList<>();
                points.add(intersection.getPosition());
                for (int i = 0; i < link.size(); ++i)
                    points.add(link.get(i).getPosition());
                points.add(link.getReferenceNodeTo().getPosition());
                links.add(points);
            }
        }
        return links;
    }

    /** The mouse in the world: walls painted on the cell under it, unless clickTaken (the click was another's). */
    public void update(IInputManager input, Vector2f mouse, boolean clickTaken) {
        boolean press = input.inputPressed(ActionId.LEFT_CLICK) && !clickTaken;
        if (brush.update(grid.cellAt(mouse.x, mouse.y), press, input.inputReleased(ActionId.LEFT_CLICK)))
            reduce();
    }

    public void display() {
        area.display();
        painter.cells(grid);
        for (int i = 0; i < links.size(); ++i)
            painter.bars(links.get(i), LINKS[i % LINKS.length]);
        for (Vector2f intersection : intersections)
            painter.square(intersection, INTERSECTION_SIDE, INTERSECTION);
    }

    public void unload() {
        area.unload();
        painter.unload();
    }
}
