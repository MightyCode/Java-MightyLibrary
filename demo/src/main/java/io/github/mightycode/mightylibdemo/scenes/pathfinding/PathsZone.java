package io.github.mightycode.mightylibdemo.scenes.pathfinding;

import io.github.mightycode.mightylib.algorithms.astar.AStar;
import io.github.mightycode.mightylib.algorithms.dijkstra.Dijkstra;
import io.github.mightycode.mightylib.algorithms.graph.Graph;
import io.github.mightycode.mightylib.algorithms.graph.Node;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.ValueSelector;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.List;

/**
 * Graph, Dijkstra and A*: the free cells of a grid make a Graph (WallGrid), and the algorithm chosen in the selector
 * (fixed in the top right corner of the window) looks for the shortest path between the start (green) and the end
 * (red). Left click paints or erases walls, shift + left click moves the start, right click moves the end.
 */
public final class PathsZone {
    // The space above the grid in the zone, for its texts, in units of the world
    static final float GRID_TOP = 80f;
    // The columns, the rows and the size of a cell of the grids of both zones
    static final int COLUMNS = 32;
    static final int ROWS = 15;
    static final float CELL = 40f;

    /** The size of each zone of the grids (paths, reduced), around its grid and its texts, in units of the world. */
    public static final float ZONE_WIDTH = COLUMNS * CELL + 2 * DemoZoneArea.MARGIN;
    public static final float ZONE_HEIGHT = GRID_TOP + ROWS * CELL + DemoZoneArea.MARGIN;

    private static final String DIJKSTRA = "Dijkstra";
    private static final String ASTAR = "A*";
    private static final float SELECTOR_WIDTH = 330f;
    private static final float SELECTOR_HEIGHT = 58f;

    private static final Color4f PATH = new Color4f(0.95f, 0.8f, 0.2f, 1f);
    private static final Color4f START = new Color4f(0.2f, 0.85f, 0.35f, 1f);
    private static final Color4f END = new Color4f(0.9f, 0.25f, 0.25f, 1f);

    private final Scene scene;
    private final DemoZoneArea area;
    private final WallGrid grid;
    private final WallBrush brush;
    private final GridPainter painter = new GridPainter();

    private int startX = 2;
    private int startY = 2;
    private int endX = COLUMNS - 3;
    private int endY = ROWS - 3;
    private final List<Vector2f> path = new ArrayList<>();

    private Text result;
    private ButtonStyle selectorStyle, arrowStyle;
    private ValueSelector<String> selector;
    // The selector changed at this tick
    private boolean algorithmChanged;

    // rect = {left, top, width, height} in units of the world
    public PathsZone(Scene scene, float[] rect) {
        this.scene = scene;
        area = new DemoZoneArea(rect);
        grid = new WallGrid(COLUMNS, ROWS, CELL, rect[0] + DemoZoneArea.MARGIN, rect[1] + GRID_TOP);
        brush = new WallBrush(grid, (x, y) -> (x == startX && y == startY) || (x == endX && y == endY));
    }

    public void launch() {
        area.launch();
        painter.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Shortest path: Dijkstra or A*");
        result = area.text(DemoZoneArea.MARGIN, 48, 20).setColor(PATH);

        // The selector is drawn with the screen camera: fixed in the top right corner of the window
        Vector2i window = scene.context().getWindow().getInfo().getVirtualSizeRef();
        selectorStyle = new ButtonStyle().setBackground(new ColorDrawable(new Color4f(1f)));
        arrowStyle = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, new Color4f(0.5f))
                .setTextColor(EGUIState.PRESSED, new Color4f(0.5f));
        selector = new ValueSelector<>(scene.context(), selectorStyle, arrowStyle, List.of(DIJKSTRA, ASTAR),
                String::valueOf, scene.screenCamera2D());
        selector.setPosition(window.x - DemoZoneArea.MARGIN - SELECTOR_WIDTH, DemoZoneArea.MARGIN)
                .setSize(SELECTOR_WIDTH, SELECTOR_HEIGHT).setFontSize(24)
                .onChange(algorithm -> algorithmChanged = true);

        // A few walls to make the path bend
        for (int y = 3; y < ROWS - 2; ++y)
            grid.setWall(10, y, true);
        for (int y = 2; y < ROWS - 3; ++y)
            grid.setWall(20, y, true);

        search();
    }

    // Looks for the path again in the graph of the grid
    private void search() {
        path.clear();
        Graph graph = grid.graph();
        Node start = grid.node(startX, startY);
        Node end = grid.node(endX, endY);

        List<Node> nodes = ASTAR.equals(selector.getSelected()) ? AStar.findShortestPath(graph, start, end)
                : Dijkstra.findShortestPath(graph, start, end);
        for (Node node : nodes)
            path.add(node.getPosition());

        if (path.isEmpty())
            result.setText("No path: the end is closed off");
        else
            result.setText(selector.getSelected() + ": " + path.size() + " nodes, " + graph.size()
                    + " nodes in the graph");
    }

    /** The mouse in the world: walls, start and end on the cell under it. */
    public void update(IInputManager input, Vector2f mouse) {
        algorithmChanged = false;
        selector.update(input, ActionId.LEFT_CLICK);
        boolean changed = algorithmChanged;

        Vector2i cell = grid.cellAt(mouse.x, mouse.y);
        // A click on the selector is its own, not one of the cell under it
        boolean press = input.inputPressed(ActionId.LEFT_CLICK) && !selectorClicked();
        if (cell != null && press && input.getState(ActionId.SHIFT)) {
            // The start moves, never on the end, and its cell becomes free
            press = false;
            if (!(cell.x == endX && cell.y == endY)) {
                grid.setWall(cell.x, cell.y, false);
                startX = cell.x;
                startY = cell.y;
                changed = true;
            }
        } else if (cell != null && input.inputPressed(ActionId.RIGHT_CLICK)
                && !(cell.x == startX && cell.y == startY)) {
            grid.setWall(cell.x, cell.y, false);
            endX = cell.x;
            endY = cell.y;
            changed = true;
        }

        if (brush.update(cell, press, input.inputReleased(ActionId.LEFT_CLICK)) || changed)
            search();
    }

    /** true when the last update took the left click on the selector: the other grids leave it. */
    public boolean selectorClicked() {
        return selector.isActivated();
    }

    public void display() {
        area.display();
        painter.cells(grid);
        painter.bars(path, PATH);
        painter.cell(grid, startX, startY, 6, START);
        painter.cell(grid, endX, endY, 6, END);
        selector.display();
    }

    public void unload() {
        area.unload();
        painter.unload();
        if (selector != null) {
            selector.unload();
            selectorStyle.unload();
            arrowStyle.unload();
            selector = null;
        }
    }
}
