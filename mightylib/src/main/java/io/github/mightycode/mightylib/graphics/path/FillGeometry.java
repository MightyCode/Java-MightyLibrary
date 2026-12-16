package io.github.mightycode.mightylib.graphics.path;

import java.util.Arrays;

/**
 * Triangles of a filled path made by {@link PathTessellator}: positions (x, y), indices (3 per triangle, each turning
 * positively: counter-clockwise with y up, clockwise on a screen with y down) and the outline of the filled area,
 * closed polylines on its real edges (crossings and overlaps resolved), for an anti-aliasing fringe or a stroke of
 * the area. On an outline, the filled area is on the side of the normal (-dy, dx) of each direction (dx, dy): outer
 * edges turn positively, holes negatively.
 * <p>
 * Reusable, refilled by each fill; mutable and not thread-safe.
 */
public final class FillGeometry {
    private float[] positions = new float[64];
    private int vertexCount;
    private int[] indices = new int[96];
    private int indexCount;
    private final Polylines outline = new Polylines();

    /** Removes every vertex, triangle and outline; keeps the arrays. */
    public void clear() {
        vertexCount = 0;
        indexCount = 0;
        outline.clear();
    }

    public int vertexCount() {
        return vertexCount;
    }

    /** Number of indices: 3 per triangle. */
    public int indexCount() {
        return indexCount;
    }

    public boolean isEmpty() {
        return indexCount == 0;
    }

    public float x(int vertex) {
        return positions[vertex * 2];
    }

    public float y(int vertex) {
        return positions[vertex * 2 + 1];
    }

    public int index(int i) {
        return indices[i];
    }

    /** Copy of the positions: x then y of each vertex. */
    public float[] positions() {
        return Arrays.copyOf(positions, vertexCount * 2);
    }

    /** Copy of the indices. */
    public int[] indices() {
        return Arrays.copyOf(indices, indexCount);
    }

    /** The edges of the filled area, as closed subpaths; owned by this geometry. */
    public Polylines outline() {
        return outline;
    }

    /** Sum of the areas of the triangles. */
    public double area() {
        double area = 0;
        for (int i = 0; i < indexCount; i += 3) {
            int a = indices[i], b = indices[i + 1], c = indices[i + 2];
            double abx = x(b) - x(a), aby = y(b) - y(a);
            double acx = x(c) - x(a), acy = y(c) - y(a);
            area += (abx * acy - aby * acx) / 2;
        }
        return area;
    }

    int addVertex(float x, float y) {
        if ((vertexCount + 1) * 2 > positions.length)
            positions = Arrays.copyOf(positions, Math.max((vertexCount + 1) * 2, positions.length * 2));
        positions[vertexCount * 2] = x;
        positions[vertexCount * 2 + 1] = y;
        return vertexCount++;
    }

    void addTriangle(int a, int b, int c) {
        if (indexCount + 3 > indices.length)
            indices = Arrays.copyOf(indices, Math.max(indexCount + 3, indices.length * 2));
        indices[indexCount++] = a;
        indices[indexCount++] = b;
        indices[indexCount++] = c;
    }

    @Override
    public String toString() {
        return "FillGeometry[" + vertexCount + " vertices, " + indexCount / 3 + " triangles, outline " + outline + "]";
    }
}
