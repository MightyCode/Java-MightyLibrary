package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;

/*
 * The vertices of textured quads in the mesh of a renderer drawn alone: a place, texture coordinates and the region of
 * the texture they stay in. One per renderer, its arrays made again only when the number of quads changes.
 */
final class QuadArrays {
    static final int VERTICES = 4;
    static final int[] QUAD_INDICES = {0, 1, 2, 2, 0, 3};

    private int positionIndex, textureIndex, regionIndex;
    // Pairs for the first two, then left, right, top, bottom
    float[] positions = {}, textures = {}, regions = {};
    private int[] indices = {};
    // The indices are not those the mesh holds
    private boolean resized;

    // Corners in the order of the tiles: left top, left bottom, right bottom, right top
    static int CornerX(int corner) {
        return corner < 2 ? 0 : 1;
    }

    static int CornerY(int corner) {
        return corner == 1 || corner == 2 ? 1 : 0;
    }

    // Adds what the quads need to an empty mesh; once, before send
    void prepare(Mesh mesh) {
        mesh.setEboStorage(Mesh.DYNAMIC_STORE);
        mesh.setEbo(new int[0]);
        positionIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        textureIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        regionIndex = mesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, new float[0], 4, Mesh.DYNAMIC_STORE);
    }

    // Room for so many quads, their vertices to write again when it changes
    void resize(int quads) {
        if (positions.length == quads * VERTICES * 2)
            return;
        resized = true;
        positions = new float[quads * VERTICES * 2];
        textures = new float[quads * VERTICES * 2];
        regions = new float[quads * VERTICES * 4];
        indices = new int[quads * QUAD_INDICES.length];
        for (int quad = 0; quad < quads; ++quad) {
            for (int index = 0; index < QUAD_INDICES.length; ++index)
                indices[quad * QUAD_INDICES.length + index] = quad * VERTICES + QUAD_INDICES[index];
        }
    }

    void send(Mesh mesh) {
        if (resized)
            mesh.setEbo(indices);
        resized = false;
        mesh.updateVbo(positions, positionIndex);
        mesh.updateVbo(textures, textureIndex);
        mesh.updateVbo(regions, regionIndex);
    }
}
