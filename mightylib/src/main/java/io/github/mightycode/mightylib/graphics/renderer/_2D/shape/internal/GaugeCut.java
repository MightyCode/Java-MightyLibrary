package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EGaugeFill;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector4fc;

import java.util.Arrays;

/**
 * A rectangle cut in two parts by a value, the filled one and the rest, in its own coordinates (0..1 from its left top
 * corner): each part is a convex polygon drawn as a fan from its first point, turning the way of the quads of the
 * engine. The two parts have the same points along the cut: neither a hole nor an overlap. Written in a batch, or in
 * the mesh of a renderer drawn alone. One per renderer, nothing allocated by a draw.
 */
public final class GaugeCut {
    public static final int FILLED = 0;
    public static final int REST = 1;

    // A radial part at most: the center, its two ends and the four corners
    static final int MAX_POINTS = 7;
    private static final int MAX_TRIANGLES = MAX_POINTS - 2;

    // The corners around the rectangle, clockwise from the middle of the top side, and the value each one is at
    private static final float[] CORNER_X = {1, 1, 0, 0};
    private static final float[] CORNER_Y = {0, 1, 1, 0};
    private static final float[] CORNER_VALUES = {0.125f, 0.375f, 0.625f, 0.875f};

    // Of each part: its points by pairs, their count (0: nothing to draw)
    private final float[][] points = new float[2][MAX_POINTS * 2];
    private final int[] counts = new int[2];
    // What they were computed for
    private EGaugeFill fill;
    private float value;

    // The mesh of a renderer drawn alone, and what it holds: a point that a part does not have repeats the last one
    private int positionIndex, textureIndex, regionIndex;
    private final float[] positions = new float[MAX_POINTS * 2];
    private final float[] textures = new float[MAX_POINTS * 2];
    private final float[] regions = new float[MAX_POINTS * 4];
    private final float[] wantedPositions = new float[MAX_POINTS * 2];
    private final float[] wantedTextures = new float[MAX_POINTS * 2];
    private final float[] wantedRegions = new float[MAX_POINTS * 4];

    /**
     * The value rounded to the pixels of its axis (a whole number of them, or not); strictly between 0 and 1, it keeps
     * one pixel at least in each part. Unchanged when the axis has less than two pixels.
     */
    public static float Snapped(float value, double pixels) {
        if (!(pixels >= 2) || value <= 0f || value >= 1f)
            return value;
        double filled = Math.floor(value * pixels + 0.5);
        return (float) (Math.max(1, Math.min(Math.floor(pixels - 1), filled)) / pixels);
    }

    /** Around the center, not along a side. */
    public static boolean IsRadial(EGaugeFill fill) {
        return fill == EGaugeFill.CLOCKWISE || fill == EGaugeFill.COUNTER_CLOCKWISE;
    }

    /** Along the height; false along the width and around the center. */
    public static boolean IsVertical(EGaugeFill fill) {
        return fill == EGaugeFill.BOTTOM_TO_TOP || fill == EGaugeFill.TOP_TO_BOTTOM;
    }

    /** Cuts the rectangle at this value, from 0 (all in the rest) to 1 (all filled). */
    public void cut(EGaugeFill fill, float value) {
        if (fill == this.fill && value == this.value)
            return;

        this.fill = fill;
        this.value = value;
        counts[FILLED] = counts[REST] = 0;
        if (value <= 0f)
            addBox(REST, 0, 0, 1, 1);
        else if (value >= 1f)
            addBox(FILLED, 0, 0, 1, 1);
        else if (IsRadial(fill))
            cutAround(fill == EGaugeFill.CLOCKWISE);
        else
            cutAlong();
    }

    private void cutAlong() {
        switch (fill) {
            case RIGHT_TO_LEFT:
                addBox(FILLED, 1 - value, 0, 1, 1);
                addBox(REST, 0, 0, 1 - value, 1);
                break;
            case BOTTOM_TO_TOP:
                addBox(FILLED, 0, 1 - value, 1, 1);
                addBox(REST, 0, 0, 1, 1 - value);
                break;
            case TOP_TO_BOTTOM:
                addBox(FILLED, 0, 0, 1, value);
                addBox(REST, 0, value, 1, 1);
                break;
            default:
                addBox(FILLED, 0, 0, value, 1);
                addBox(REST, value, 0, 1, 1);
                break;
        }
    }

    // Computed clockwise, then mirrored for the other way
    private void cutAround(boolean clockwise) {
        float cutX = 0, cutY = 0;
        // The side the cut is on: from the corner before it to this one, 4 = the last half of the top side
        int side = 0;
        while (side < CORNER_X.length && value > CORNER_VALUES[side])
            ++side;
        if (side < CORNER_X.length && value == CORNER_VALUES[side]) {
            // Not left to the rounding of the tangent
            cutX = CORNER_X[side];
            cutY = CORNER_Y[side];
        } else {
            // From the middle of the side, in half sides
            float along = 0.5f + 0.5f * (float) Math.tan(2 * Math.PI * (value - side * 0.25));
            switch (side) {
                case 1:
                    cutX = 1;
                    cutY = along;
                    break;
                case 2:
                    cutX = 1 - along;
                    cutY = 1;
                    break;
                case 3:
                    cutY = 1 - along;
                    break;
                default:
                    cutX = along;
                    break;
            }
        }

        // From the last point to the first one when clockwise: the way the quads turn
        add(FILLED, 0.5f, 0.5f);
        add(REST, 0.5f, 0.5f);
        if (clockwise) {
            add(FILLED, cutX, cutY);
            for (int corner = CORNER_X.length - 1; corner >= 0; --corner) {
                if (CORNER_VALUES[corner] < value)
                    add(FILLED, CORNER_X[corner], CORNER_Y[corner]);
            }
            add(FILLED, 0.5f, 0);
            add(REST, 0.5f, 0);
            for (int corner = CORNER_X.length - 1; corner >= 0; --corner) {
                if (CORNER_VALUES[corner] > value)
                    add(REST, CORNER_X[corner], CORNER_Y[corner]);
            }
            add(REST, cutX, cutY);
        } else {
            add(FILLED, 0.5f, 0);
            for (int corner = 0; corner < CORNER_X.length; ++corner) {
                if (CORNER_VALUES[corner] < value)
                    add(FILLED, 1 - CORNER_X[corner], CORNER_Y[corner]);
            }
            add(FILLED, 1 - cutX, cutY);
            add(REST, 1 - cutX, cutY);
            for (int corner = 0; corner < CORNER_X.length; ++corner) {
                if (CORNER_VALUES[corner] > value)
                    add(REST, 1 - CORNER_X[corner], CORNER_Y[corner]);
            }
            add(REST, 0.5f, 0);
        }
    }

    // Left top, left bottom, right bottom, right top
    private void addBox(int part, float left, float top, float right, float bottom) {
        add(part, left, top);
        add(part, left, bottom);
        add(part, right, bottom);
        add(part, right, top);
    }

    private void add(int part, float x, float y) {
        int point = counts[part]++;
        points[part][2 * point] = x;
        points[part][2 * point + 1] = y;
    }

    /** The points of a part, 0 when it is empty. */
    public int count(int part) {
        return counts[part];
    }

    float x(int part, int point) {
        return points[part][2 * point];
    }

    float y(int part, int point) {
        return points[part][2 * point + 1];
    }

    // The texture coordinate at this place of an axis: exactly that of the region at its two sides
    private static float Texture(float place, float low, float high) {
        return place >= 1f ? high : low + place * (high - low);
    }

    /**
     * Writes a part in the batch, in the draw already begun.
     * @param corner left top corner of the rectangle in the local space of the model, where it is 1 x 1
     * @param region part of the texture shown by the whole rectangle (left, right, top, bottom)
     */
    public void write(int part, DrawBatch2D batch, Matrix4fc model, Vector2fc corner, Vector4fc region, int color) {
        batch.textureRegion(Math.min(region.x(), region.y()), Math.max(region.x(), region.y()),
                Math.min(region.z(), region.w()), Math.max(region.z(), region.w()));
        for (int point = 0; point < counts[part]; ++point) {
            float x = x(part, point), y = y(part, point);
            float localX = corner.x() + x, localY = corner.y() + y;
            batch.vertex(BatchGeometry2D.TransformX(model, localX, localY),
                    BatchGeometry2D.TransformY(model, localX, localY), Texture(x, region.x(), region.y()),
                    Texture(y, region.z(), region.w()), color);
        }
        for (int point = 2; point < counts[part]; ++point) {
            batch.index(0);
            batch.index(point - 1);
            batch.index(point);
        }
    }

    // ---- Drawn alone ----

    /** Adds what a part needs to an empty mesh; once, before sendTo. */
    public void prepare(Mesh mesh) {
        int[] indices = new int[MAX_TRIANGLES * 3];
        for (int triangle = 0; triangle < MAX_TRIANGLES; ++triangle) {
            indices[3 * triangle + 1] = triangle + 1;
            indices[3 * triangle + 2] = triangle + 2;
        }
        mesh.setEbo(indices);
        positionIndex = mesh.addVboFloat(positions, 2, Mesh.DYNAMIC_STORE);
        textureIndex = mesh.addVboFloat(textures, 2, Mesh.DYNAMIC_STORE);
        regionIndex = mesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, regions, 4, Mesh.DYNAMIC_STORE);
    }

    /** Sends a part (not empty) to the mesh, when it is not what it holds; corner and region as for write. */
    public void sendTo(Mesh mesh, int part, Vector2fc corner, Vector4fc region) {
        build(part, corner, region);
        if (Changed(wantedPositions, positions))
            mesh.updateVbo(positions, positionIndex);
        if (Changed(wantedTextures, textures))
            mesh.updateVbo(textures, textureIndex);
        if (Changed(wantedRegions, regions))
            mesh.updateVbo(regions, regionIndex);
    }

    // Computes the values of a part for the mesh
    void build(int part, Vector2fc corner, Vector4fc region) {
        for (int i = 0; i < MAX_POINTS; ++i) {
            int point = Math.min(i, counts[part] - 1);
            float x = x(part, point), y = y(part, point);
            wantedPositions[2 * i] = corner.x() + x;
            wantedPositions[2 * i + 1] = corner.y() + y;
            wantedTextures[2 * i] = Texture(x, region.x(), region.y());
            wantedTextures[2 * i + 1] = Texture(y, region.z(), region.w());
            wantedRegions[4 * i] = Math.min(region.x(), region.y());
            wantedRegions[4 * i + 1] = Math.max(region.x(), region.y());
            wantedRegions[4 * i + 2] = Math.min(region.z(), region.w());
            wantedRegions[4 * i + 3] = Math.max(region.z(), region.w());
        }
    }

    // The values of the last build, those of each point one after the other
    float[] wantedPositions() {
        return wantedPositions;
    }

    float[] wantedTextures() {
        return wantedTextures;
    }

    float[] wantedRegions() {
        return wantedRegions;
    }

    // Copies the wanted values in the ones held, false when they were the same
    private static boolean Changed(float[] wanted, float[] held) {
        if (Arrays.equals(wanted, held))
            return false;
        System.arraycopy(wanted, 0, held, 0, wanted.length);
        return true;
    }
}
