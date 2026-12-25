package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer.utils.EDrawMode;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * The geometry of the renderers written in the 2D batch: which can be, and their vertices transformed on the CPU by
 * their model like their vertex shader does (model * (x, y, 0, 1), affine). Shared by the 2D renderers.
 */
public final class BatchGeometry2D {
    private BatchGeometry2D() {}

    // The batch keeps no depth, and draws its indices as a list of triangles (not lines, strips or fans)
    public static boolean CanBatch(boolean depthTest, EDrawMode drawMode) {
        return !depthTest && drawMode == EDrawMode.Triangles;
    }

    // The batch program of this place (Renderer.batchPlace) takes the vertices of WriteTriangles and
    // DrawBatch2D.vertex (the values of BatchFormats.SPRITE): a renderer that writes them draws alone otherwise
    public static boolean TakesTriangles(DrawBatch2D batch, int place) {
        return BatchAccess.drawBatch().takesTriangles(batch, place);
    }

    /**
     * The model keeps the plane z = 0 (a translation, rotation and scale in it, any z translation): what the batch
     * programs of instances rebuild from its two rows (WriteModelRows).
     */
    public static boolean IsAffine2D(Matrix4fc model) {
        return model.m02() == 0f && model.m12() == 0f && model.m03() == 0f && model.m13() == 0f
                && model.m23() == 0f && model.m33() == 1f;
    }

    // The two rows of the 2D affine model: m00 m10 m30, then m01 m11 m31 (instance attributes of 3 floats each)
    public static void WriteModelRows(DrawBatch2D batch, Matrix4fc model) {
        batch.put(model.m00(), model.m10(), model.m30());
        batch.put(model.m01(), model.m11(), model.m31());
    }

    // The x of the 2D position (x, y) by the model, like the vertex shaders of the 2D renderers
    public static float TransformX(Matrix4fc model, float x, float y) {
        return model.m00() * x + model.m10() * y + model.m30();
    }

    // The y of the 2D position (x, y) by the model
    public static float TransformY(Matrix4fc model, float x, float y) {
        return model.m01() * x + model.m11() * y + model.m31();
    }

    /**
     * One draw of triangles: vertexCount vertices (positions by pairs, transformed by the model; texture coordinates
     * by pairs, or null for (0, 0): the white texture), then indexCount indices. A color per vertex when colors is not
     * null (RGBA, 4 floats in 0..1 each, multiplied by the batch shader like a texture of white), the color given
     * otherwise. The texture is read only inside region (left, right, top, bottom in x, y, z, w:
     * DrawBatch2D.textureRegion; null for no limit); flash is RGBA in an int, its amount in the alpha
     * (DrawBatch2D.flash; 0 for none).
     */
    public static void WriteTriangles(DrawBatch2D batch, int state, int layer, float depth, Matrix4fc model,
                                      float[] positions, float[] textures, float[] colors, int vertexCount,
                                      int color, int[] indices, int indexCount, Vector4fc region,
                                      int flash) {
        // Checked once for the draw, written at once (DrawBatch2D.triangles)
        BatchAccess.drawBatch().triangles(batch, state, layer, depth, model, positions, textures, colors, vertexCount,
                color, indices, indexCount, region, flash);
    }

    /**
     * The box of the first vertexCount positions (pairs x, y) written at box[0..3] (minX, minY, maxX, maxY): false
     * without vertex or with a position that is not finite (no box: never culled).
     */
    public static boolean Box(float[] positions, int vertexCount, float[] box) {
        if (positions == null || vertexCount <= 0 || positions.length < vertexCount * 2)
            return false;

        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < vertexCount; ++i) {
            float x = positions[2 * i], y = positions[2 * i + 1];
            minX = Math.min(minX, x);
            minY = Math.min(minY, y);
            maxX = Math.max(maxX, x);
            maxY = Math.max(maxY, y);
        }

        if (!Float.isFinite(minX) || !Float.isFinite(minY) || !Float.isFinite(maxX) || !Float.isFinite(maxY))
            return false;

        box[0] = minX;
        box[1] = minY;
        box[2] = maxX;
        box[3] = maxY;
        return true;
    }

    /**
     * The box of the viewport (-1..1 in clip space) in a local space (minX, minY, maxX, maxY), clip =
     * projection * view * model. False when that is not an invertible 2D affine transform (a perspective,
     * a flat scale): the caller draws without culling.
     */
    public static boolean LocalBox(Matrix4fc clip, Vector4f box) {
        if (clip.m03() != 0f || clip.m13() != 0f || clip.m33() != 1f)
            return false;

        // ndc = A * local + t, A = [a c; b d] (columns: local x, local y)
        float a = clip.m00(), b = clip.m01(), c = clip.m10(), d = clip.m11();
        float tx = clip.m30(), ty = clip.m31();
        float determinant = a * d - b * c;
        if (determinant == 0f || !Float.isFinite(determinant))
            return false;

        box.set(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NEGATIVE_INFINITY);
        for (int corner = 0; corner < 4; ++corner) {
            float nx = (corner & 1) == 0 ? -1f : 1f;
            float ny = (corner & 2) == 0 ? -1f : 1f;
            float px = nx - tx, py = ny - ty;
            // local = A^-1 * (ndc - t)
            float x = (d * px - c * py) / determinant;
            float y = (-b * px + a * py) / determinant;
            box.x = Math.min(box.x, x);
            box.y = Math.min(box.y, y);
            box.z = Math.max(box.z, x);
            box.w = Math.max(box.w, y);
        }
        return true;
    }

    // RGBA floats in 0..1 (clamped, rounded like the GPU converts a float to a normalized byte) to RGBA8 in an int
    public static int PackRGBA(float[] colors, int at) {
        return Channel(colors[at]) << 24 | Channel(colors[at + 1]) << 16 | Channel(colors[at + 2]) << 8
                | Channel(colors[at + 3]);
    }

    private static int Channel(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }
}
