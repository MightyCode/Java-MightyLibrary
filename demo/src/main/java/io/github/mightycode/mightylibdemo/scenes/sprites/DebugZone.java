package io.github.mightycode.mightylibdemo.scenes.sprites;

import io.github.mightycode.mightylib.graphics.debug.GraphRenderer;
import io.github.mightycode.mightylib.graphics.debug.MatrixRenderer;
import io.github.mightycode.mightylib.graphics.debug.NodesRenderer;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * The debug renderers of the 2D batch, on the camera of the world: nodes (NodesRenderer), the edges of a graph between
 * them (GraphRenderer) and a matrix of values as colored cells (MatrixRenderer).
 */
public final class DebugZone {
    private static final int NODES = 12;

    private final DemoZoneArea area;

    private NodesRenderer nodes;
    private GraphRenderer graph;
    private MatrixRenderer matrix;

    // rect = {left, top, width, height} in units of the world
    public DebugZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    /** camera = the camera of the world, which the debug renderers draw under. */
    public void launch(Camera2D camera) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Debug renderers");
        area.text(DemoZoneArea.MARGIN, 70, 20).setText("Nodes and the edges of a graph between them");
        area.text(DemoZoneArea.MARGIN, 230, 20).setText("A matrix of values, a color per cell");

        float x = area.x();
        float y = area.y();
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < NODES; ++i)
            points.add(new Vector2f(x + 40 + i * 60, y + 130 + (i % 3) * 30));

        nodes = new NodesRenderer(camera);
        nodes.setNodeSize(10);
        nodes.init(points);
        nodes.updateNodes(points, new Vector4f(), new Vector4f(), 1f);

        SortedMap<Vector2f, Long> ordered = new TreeMap<>((a, b) -> Float.compare(a.x, b.x));
        Map<Vector2f, List<Vector2f>> connections = new HashMap<>();
        for (int i = 0; i < points.size(); ++i) {
            ordered.put(points.get(i), (long) i);
            List<Vector2f> neighbours = new ArrayList<>();
            if (i > 0)
                neighbours.add(points.get(i - 1));
            if (i > 1)
                neighbours.add(points.get(i - 2));
            connections.put(points.get(i), neighbours);
        }
        graph = new GraphRenderer(camera);
        graph.setEdgeSize(4);
        graph.init(ordered, connections);
        graph.updateRoads(ordered, connections, new Vector4f(), new Vector4f(), 1f);

        int[][] values = new int[6][8];
        for (int row = 0; row < values.length; ++row) {
            for (int column = 0; column < values[row].length; ++column)
                values[row][column] = column * 7 + row * 3;
        }
        matrix = new MatrixRenderer(camera, 48);
        matrix.updateRenderer(values, 0, 64, new Vector4f(x + 16, y + 270, x + 336, y + 410));
    }

    public void display() {
        area.display();
        matrix.display();
        graph.display();
        nodes.display();
    }

    public void unload() {
        area.unload();
        if (nodes != null)
            nodes.unload();
        if (graph != null)
            graph.unload();
        if (matrix != null)
            matrix.unload();
    }
}
