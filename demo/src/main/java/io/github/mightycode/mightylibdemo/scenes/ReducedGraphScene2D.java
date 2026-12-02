package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.algorithms.graph.Graph;
import io.github.mightycode.mightylib.algorithms.graph.Node;
import io.github.mightycode.mightylib.algorithms.graph.NodeIntersection;
import io.github.mightycode.mightylib.algorithms.graph.NodeIntersectionList;
import io.github.mightycode.mightylib.algorithms.graph.ReducedGraph;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * ReducedGraph: the graph of the free cells of a grid (one Node per cell, linked to its four neighbors) reduced to its
 * intersections (nodes with other than two neighbors, white squares); the nodes between two intersections are their
 * sub-nodes, drawn as one colored path per link. The counts of the graph, of the reduced graph and of the graphs it
 * creates (createCorresponding, createCorrespondingSubGraph) are shown. Left click paints or erases walls (drag), the
 * reduced graph is built again at each change.
 */
public class ReducedGraphScene2D extends Scene {
    private static final int COLUMNS = 32;
    private static final int ROWS = 15;
    private static final float CELL = 40f;
    private static final float TOP = 100f;

    private static final Color4f FLOOR = new Color4f(0.18f, 0.2f, 0.25f, 1f);
    private static final Color4f WALL = new Color4f(0.03f, 0.03f, 0.05f, 1f);
    private static final Color4f INTERSECTION = new Color4f(0.95f, 0.95f, 0.95f, 1f);
    private static final Color4f[] LINKS = {
            new Color4f(0.95f, 0.6f, 0.2f, 1f), new Color4f(0.3f, 0.75f, 0.95f, 1f),
            new Color4f(0.5f, 0.9f, 0.4f, 1f), new Color4f(0.9f, 0.4f, 0.75f, 1f),
            new Color4f(0.95f, 0.9f, 0.3f, 1f), new Color4f(0.6f, 0.5f, 0.95f, 1f)
    };

    private final boolean[][] walls = new boolean[ROWS][COLUMNS];
    // Each link between two intersections: its positions, from an intersection to the other through its sub-nodes
    private final List<List<Vector2f>> links = new ArrayList<>();
    private final List<Vector2f> intersections = new ArrayList<>();

    private RectangleRenderer rectangle;
    private Text help;
    private Text counts;

    // true when the current drag adds walls, false when it removes them
    private boolean painting;
    private boolean dragging;

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(0.1f, 0.1f, 0.12f);
        context().getMouseManager().setCursor(true);
        Camera2D hud = camera2D().copy();

        rectangle = new RectangleRenderer("colorShape2D");
        help = text(new Vector2f(20, 10), 24, hud).setText("Left click : paint or erase walls    ESCAPE : menu");
        counts = text(new Vector2f(20, 42), 20, hud);

        // Corridors one cell wide: five rows, linked by two passages between each pair (shifted from pair to pair)
        for (int y = 0; y < ROWS; ++y) {
            for (int x = 0; x < COLUMNS; ++x)
                walls[y][x] = true;
        }
        for (int y = 1; y < ROWS; y += 3) {
            for (int x = 1; x < COLUMNS - 1; ++x)
                walls[y][x] = false;
            if (y + 3 < ROWS) {
                for (int passage : new int[]{3 + y * 2, 17 + y}) {
                    walls[y + 1][passage] = false;
                    walls[y + 2][passage] = false;
                }
            }
        }

        rebuild();
    }

    private static Text text(Vector2f position, float size, Camera2D hud) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(new Color4f(1f))
                .setPosition(position)
                .setText(" ");
        text.setReferenceCamera(hud);
        return text;
    }

    /** Builds the graph of the free cells, reduces it, and keeps what is drawn. */
    private void rebuild() {
        Graph graph = new Graph();
        Node[][] nodes = new Node[ROWS][COLUMNS];
        for (int y = 0; y < ROWS; ++y) {
            for (int x = 0; x < COLUMNS; ++x) {
                if (walls[y][x])
                    continue;
                nodes[y][x] = new Node(y * COLUMNS + x, x * CELL + CELL / 2f, TOP + y * CELL + CELL / 2f);
                graph.add(nodes[y][x]);
            }
        }
        for (int y = 0; y < ROWS; ++y) {
            for (int x = 0; x < COLUMNS; ++x) {
                if (nodes[y][x] == null)
                    continue;
                if (x + 1 < COLUMNS && nodes[y][x + 1] != null) {
                    nodes[y][x].add(nodes[y][x + 1]);
                    nodes[y][x + 1].add(nodes[y][x]);
                }
                if (y + 1 < ROWS && nodes[y + 1][x] != null) {
                    nodes[y][x].add(nodes[y + 1][x]);
                    nodes[y + 1][x].add(nodes[y][x]);
                }
            }
        }

        ReducedGraph reduced = ReducedGraph.constructFrom(graph);
        intersections.clear();
        links.clear();
        for (NodeIntersection intersection : reduced.getNodes()) {
            intersections.add(intersection.getPosition());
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

        counts.setText("Graph : " + graph.size() + " nodes    Reduced : " + reduced.size() + " intersections, "
                + reduced.getSubNodeGraph().size() + " sub-nodes, " + links.size() + " links\n"
                + "createCorresponding : " + reduced.createCorresponding().size() + " nodes    "
                + "createCorrespondingSubGraph : " + reduced.createCorrespondingSubGraph().size() + " nodes");
    }

    @Override
    public void update() {
        super.update();

        IInputManager input = context().getInputManager();
        if (input.inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        if (input.inputReleased(ActionId.LEFT_CLICK))
            dragging = false;

        Vector2f mouse = camera2D().transformPosition(context().getMouseManager().pos());
        int x = (int) Math.floor(mouse.x / CELL);
        int y = (int) Math.floor((mouse.y - TOP) / CELL);
        if (x < 0 || x >= COLUMNS || y < 0 || y >= ROWS)
            return;

        if (input.inputPressed(ActionId.LEFT_CLICK)) {
            painting = !walls[y][x];
            dragging = true;
        }

        if (dragging && walls[y][x] != painting) {
            walls[y][x] = painting;
            rebuild();
        }
    }

    private void drawRectangle(float x, float y, float width, float height, Color4f color) {
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(width, height);
        rectangle.display();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (int y = 0; y < ROWS; ++y) {
            for (int x = 0; x < COLUMNS; ++x)
                drawRectangle(x * CELL + 1, TOP + y * CELL + 1, CELL - 2, CELL - 2, walls[y][x] ? WALL : FLOOR);
        }

        // Each link: a bar between two consecutive cells (the links of the grid are horizontal or vertical)
        float bar = 8f;
        for (int i = 0; i < links.size(); ++i) {
            List<Vector2f> points = links.get(i);
            Color4f color = LINKS[i % LINKS.length];
            for (int j = 0; j + 1 < points.size(); ++j) {
                Vector2f a = points.get(j);
                Vector2f b = points.get(j + 1);
                drawRectangle(Math.min(a.x, b.x) - bar / 2f, Math.min(a.y, b.y) - bar / 2f,
                        Math.abs(a.x - b.x) + bar, Math.abs(a.y - b.y) + bar, color);
            }
        }

        float size = 18f;
        for (Vector2f intersection : intersections)
            drawRectangle(intersection.x - size / 2f, intersection.y - size / 2f, size, size, INTERSECTION);

        help.display();
        counts.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        rectangle.unload();
        help.unload();
        counts.unload();
    }
}
