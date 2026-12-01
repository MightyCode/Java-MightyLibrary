package io.github.mightycode.mightylib.graphics.renderer.utils;

/**
 * The OpenGL primitive a mesh is drawn with: points, lines, triangles and their strips, fans and adjacency forms, or
 * patches.
 */
public enum EDrawMode {
    Point,
    Lines, LineStrip, LineLoop, LineAdjacency, LineStripAdjacency,
    Triangles, TriangleStrip, TriangleFan, TrianglesAdjacency, TriangleStripAdjacency,
    Patches
}
