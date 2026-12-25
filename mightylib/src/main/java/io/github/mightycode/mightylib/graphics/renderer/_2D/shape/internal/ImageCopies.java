package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import java.util.Arrays;

/**
 * The copies of a repeated image, a quad for each one in view: found (find), limited (limit), then written in a batch
 * or in the mesh of a renderer drawn alone. Not GL_REPEAT: the parameters of a texture are shared with its other
 * renderers, and a region of a texture cannot be repeated by the card. In the local space of the renderer; the copies
 * may be cut to a rectangle (their texture coordinates cut alike). One per renderer, nothing allocated by a draw in a
 * batch.
 */
public final class ImageCopies {
    /** More copies than this are not drawn (a tiny image zoomed out). */
    public static final int MAX_COPIES = 1 << 16;

    private static final int VERTICES = 4;
    private static final int[] QUAD_INDICES = {0, 1, 2, 2, 0, 3};

    // The size of a copy, and the part of the texture it shows
    private float width, height;
    private float left, right = 1, top, bottom = 1;
    // The rectangle the copies are cut to
    private boolean cut;
    private float cutLeft, cutTop, cutRight, cutBottom;

    // The copies found: the first one, their count, the left top corner of the first one
    private int firstColumn, firstRow;
    private long columns, rows;
    private float startX, startY;

    // Reused by each find
    private final Matrix4f clip = new Matrix4f();
    private final Vector4f viewBox = new Vector4f();
    private final int[] visible = new int[4];
    // The x and u of the two sides of a column, the y and v of those of a row
    private final float[] column = new float[4], row = new float[4];

    // The mesh of a renderer drawn alone, and what it was built for
    private int positionIndex, textureIndex, regionIndex;
    private final float[] wanted = new float[14], built = new float[14];
    private float[] positions = {}, textures = {}, regions = {};
    private int[] indices = {};

    /** The size of a copy, in the local space of the renderer. */
    public void setSize(float width, float height) {
        this.width = width;
        this.height = height;
    }

    /** The part of the texture a copy shows, in texture coordinates (left after right: flipped); all of it at first. */
    public void setRegion(float left, float right, float top, float bottom) {
        this.left = left;
        this.right = right;
        this.top = top;
        this.bottom = bottom;
    }

    /** Cuts the copies to this rectangle of the local space; not cut at first. */
    public void setCut(float left, float top, float right, float bottom) {
        cut = true;
        cutLeft = left;
        cutTop = top;
        cutRight = right;
        cutBottom = bottom;
    }

    /**
     * Finds the copies the camera of these matrices shows, false when none. Without 2D view: those of the rectangle
     * they are cut to, else the image alone.
     * @param originX left side of the copy 0 (the image itself), in the local space of the model
     * @param originY its top side
     */
    public boolean find(ShaderValue projection, ShaderValue view, Matrix4fc model, double originX, double originY,
                        boolean repeatsX, boolean repeatsY) {
        boolean known = projection != null && view != null && projection.getObject() instanceof Matrix4f
                && view.getObject() instanceof Matrix4f;
        if (known) {
            clip.set((Matrix4f) projection.getObject()).mul((Matrix4f) view.getObject()).mul(model);
            known = BatchGeometry2D.LocalBox(clip, viewBox);
        }
        if (cut) {
            if (!known)
                viewBox.set(cutLeft, cutTop, cutRight, cutBottom);
            viewBox.set(Math.max(viewBox.x, cutLeft), Math.max(viewBox.y, cutTop), Math.min(viewBox.z, cutRight),
                    Math.min(viewBox.w, cutBottom));
        }

        if (!known && !cut) {
            visible[0] = visible[1] = visible[2] = visible[3] = 0;
        } else if (cut && !(viewBox.x < viewBox.z && viewBox.y < viewBox.w)) {
            // The view is out of the rectangle
            columns = rows = 0;
            return false;
        } else {
            Copies(viewBox.x - originX, viewBox.z - originX, width, repeatsX, visible, 0);
            Copies(viewBox.y - originY, viewBox.w - originY, height, repeatsY, visible, 2);
        }

        firstColumn = visible[0];
        firstRow = visible[2];
        columns = Math.max(0, (long) visible[1] - visible[0] + 1);
        rows = Math.max(0, (long) visible[3] - visible[2] + 1);
        startX = (float) (originX + (double) firstColumn * width);
        startY = (float) (originY + (double) firstRow * height);
        return columns > 0 && rows > 0;
    }

    /**
     * The copies of an image that overlap a segment [min, max]: the copy i spans [i * size, (i + 1) * size], the image
     * itself being the copy 0, the only one without repetition; a copy that only touches it is not. Written as first,
     * last at out[at], out[at + 1]; last &lt; first when none.
     */
    static void Copies(double min, double max, double size, boolean repeated, int[] out, int at) {
        double first = Math.floor(min / size), last = Math.ceil(max / size) - 1;
        if (!repeated) {
            boolean seen = first <= 0 && last >= 0;
            out[at] = 0;
            out[at + 1] = seen ? 0 : -1;
            return;
        }
        out[at] = (int) first;
        out[at + 1] = (int) last;
    }

    /** The copies found by the last find, before their limit. */
    public long count() {
        return columns * rows;
    }

    /** Keeps MAX_COPIES of the copies found, false when they were not more. */
    public boolean limit() {
        if (count() <= MAX_COPIES)
            return false;
        columns = Math.min(columns, MAX_COPIES);
        rows = Math.min(rows, MAX_COPIES / columns);
        return true;
    }

    public int firstColumn() {
        return firstColumn;
    }

    public int firstRow() {
        return firstRow;
    }

    /**
     * The local space is moved by the renderer to the first copy found: its coordinates stay small however far it is,
     * and the mesh changes only with the number of copies. For copies that are not cut.
     */
    public void startAtFirst() {
        startX = 0;
        startY = 0;
    }

    /** Writes the copies found in the batch, as one draw begun in this state. */
    public void write(DrawBatch2D batch, Matrix4fc model, int color) {
        batch.textureRegion(Math.min(left, right), Math.max(left, right), Math.min(top, bottom),
                Math.max(top, bottom));
        int written = 0;
        for (int y = 0; y < rows; ++y) {
            readRow(y);
            for (int x = 0; x < columns; ++x) {
                readColumn(x);
                for (int corner = 0; corner < VERTICES; ++corner) {
                    int sideX = CornerX(corner), sideY = CornerY(corner);
                    batch.vertex(BatchGeometry2D.TransformX(model, column[sideX], row[sideY]),
                            BatchGeometry2D.TransformY(model, column[sideX], row[sideY]), column[2 + sideX],
                            row[2 + sideY], color);
                }
                for (int index : QUAD_INDICES)
                    batch.index(written + index);
                written += VERTICES;
            }
        }
    }

    // Corners in the order of the tiles: left top, left bottom, right bottom, right top
    private static int CornerX(int corner) {
        return corner < 2 ? 0 : 1;
    }

    private static int CornerY(int corner) {
        return corner == 1 || corner == 2 ? 1 : 0;
    }

    private void readColumn(int index) {
        Side(startX, index, width, cut, cutLeft, cutRight, left, right, column);
    }

    private void readRow(int index) {
        Side(startY, index, height, cut, cutTop, cutBottom, top, bottom, row);
    }

    /**
     * The two sides of a copy along one axis, written as places (out 0, 1) and texture coordinates (2, 3). Two copies
     * that touch give the same place to their common side; a side that is not cut has exactly the texture coordinate
     * of the region.
     */
    private static void Side(float start, int index, float size, boolean cut, float cutLow, float cutHigh,
                             float textureLow, float textureHigh, float[] out) {
        float low = start + index * size, high = start + (index + 1) * size;
        out[0] = low;
        out[1] = high;
        out[2] = textureLow;
        out[3] = textureHigh;
        if (!cut)
            return;

        if (low < cutLow) {
            out[0] = cutLow;
            out[2] = textureLow + (cutLow - low) / size * (textureHigh - textureLow);
        }
        if (high > cutHigh) {
            out[1] = cutHigh;
            out[3] = textureLow + (cutHigh - low) / size * (textureHigh - textureLow);
        }
    }

    // ---- Drawn alone ----

    /** Adds what the copies need to an empty mesh; once, before sendTo. */
    public void prepare(Mesh mesh) {
        mesh.setEboStorage(Mesh.DYNAMIC_STORE);
        mesh.setEbo(new int[0]);
        positionIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        textureIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        regionIndex = mesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, new float[0], 4, Mesh.DYNAMIC_STORE);
    }

    /** Sends the copies found to the mesh, when they are not those it holds. */
    public void sendTo(Mesh mesh) {
        boolean resized = positions.length != count() * VERTICES * 2;
        if (!build())
            return;
        if (resized)
            mesh.setEbo(indices);
        mesh.updateVbo(positions, positionIndex);
        mesh.updateVbo(textures, textureIndex);
        mesh.updateVbo(regions, regionIndex);
    }

    // Computes the vertices of the copies found, false when they are those computed last
    boolean build() {
        wanted[0] = columns;
        wanted[1] = rows;
        wanted[2] = width;
        wanted[3] = height;
        wanted[4] = startX;
        wanted[5] = startY;
        wanted[6] = left;
        wanted[7] = right;
        wanted[8] = top;
        wanted[9] = bottom;
        wanted[10] = cutLeft;
        wanted[11] = cutTop;
        wanted[12] = cutRight;
        wanted[13] = cutBottom;
        if (Arrays.equals(wanted, built))
            return false;
        System.arraycopy(wanted, 0, built, 0, wanted.length);

        int copies = (int) count();
        if (positions.length != copies * VERTICES * 2)
            resize(copies);
        for (int copy = 0; copy < copies; ++copy) {
            readColumn(copy % (int) columns);
            readRow(copy / (int) columns);
            for (int corner = 0; corner < VERTICES; ++corner) {
                int vertex = copy * VERTICES + corner;
                positions[2 * vertex] = column[CornerX(corner)];
                positions[2 * vertex + 1] = row[CornerY(corner)];
                textures[2 * vertex] = column[2 + CornerX(corner)];
                textures[2 * vertex + 1] = row[2 + CornerY(corner)];
                regions[4 * vertex] = Math.min(left, right);
                regions[4 * vertex + 1] = Math.max(left, right);
                regions[4 * vertex + 2] = Math.min(top, bottom);
                regions[4 * vertex + 3] = Math.max(top, bottom);
            }
        }
        return true;
    }

    private void resize(int copies) {
        positions = new float[copies * VERTICES * 2];
        textures = new float[copies * VERTICES * 2];
        regions = new float[copies * VERTICES * 4];
        indices = new int[copies * QUAD_INDICES.length];
        for (int copy = 0; copy < copies; ++copy) {
            for (int index = 0; index < QUAD_INDICES.length; ++index)
                indices[copy * QUAD_INDICES.length + index] = copy * VERTICES + QUAD_INDICES[index];
        }
    }

    // The vertices of the last build, a pair for each corner of each copy
    float[] positions() {
        return positions;
    }

    float[] textures() {
        return textures;
    }

    float[] regions() {
        return regions;
    }
}
