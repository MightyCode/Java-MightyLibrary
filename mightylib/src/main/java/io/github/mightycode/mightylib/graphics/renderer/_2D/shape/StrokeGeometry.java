package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import org.apiguardian.api.API;
import org.joml.Vector2f;

import java.util.Arrays;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * The triangles of a stroked line made by Stroker, independent of its width: the vertex shader places each vertex at
 * base + extrusion * min(halfWidth + fringe, limit) + fringeExtrusion * fringe, the fringe being one pixel of
 * anti-aliasing (0 without it). A negative limit marks the inner vertex of a segment at a join: at
 * base + extrusion * (halfWidth + fringe), the meeting point of the inner edges shared by the two segments, while
 * halfWidth + fringe is at most -limit (that point within half the shorter segment), else at
 * base + fringeExtrusion * (halfWidth + fringe), the corner of the segment's own rectangle: the two rectangles and the
 * outer join then make the stroke, overlapping a little, without a notch. For the coverage, each vertex also gives:
 * - side: -1 or 1 on the edges of the line, 0 on its center line; |side| * (halfWidth + fringe) - halfWidth is the
 *   distance beyond the edge across the line, linear in each triangle;
 * - along: the distance beyond the end of a cap, along * (halfWidth, fringe) (dot product), -fringe elsewhere;
 * - distance: the distance along the line of the point the vertex is built around (from the first point of its
 *   polyline, or the distances of the given polylines), for dashes or a line drawn progressively in a shader. On a
 *   closed line, the vertices around its first point are at the distance of that point.
 * <p>
 * Several polylines go into one geometry through a {@link Builder}.
 */
@API(status = EXPERIMENTAL)
public final class StrokeGeometry {
    // Scale of an extrusion that has no limit
    public static final float NO_LIMIT = Float.MAX_VALUE;

    private final float[] bases;
    private final float[] extrusions;
    private final float[] fringes;
    private final float[] sides;
    private final float[] alongs;
    private final float[] limits;
    private final float[] distances;
    private final int[] indices;

    StrokeGeometry(float[] bases, float[] extrusions, float[] fringes, float[] sides, float[] alongs, float[] limits,
                   float[] distances, int[] indices) {
        this.bases = bases;
        this.extrusions = extrusions;
        this.fringes = fringes;
        this.sides = sides;
        this.alongs = alongs;
        this.limits = limits;
        this.distances = distances;
        this.indices = indices;
    }

    public int vertexCount() {
        return sides.length;
    }

    public int indexCount() {
        return indices.length;
    }

    public boolean isEmpty() {
        return indices.length == 0;
    }

    // Copies of the attributes: 2 floats per vertex (bases, extrusions, fringes, alongs) or 1 (sides, limits)
    public float[] bases() { return bases.clone(); }

    public float[] extrusions() { return extrusions.clone(); }

    public float[] fringeExtrusions() { return fringes.clone(); }

    public float[] sides() { return sides.clone(); }

    public float[] alongs() { return alongs.clone(); }

    public float[] limits() { return limits.clone(); }

    /** Copy of the distance along the line of each vertex (1 float per vertex). */
    public float[] distances() { return distances.clone(); }

    public int[] indices() { return indices.clone(); }

    // The attributes packed for the vertex shader: extrusion and fringe extrusion (4 floats per vertex)
    public float[] packedExtrusions() {
        float[] packed = new float[vertexCount() * 4];
        for (int i = 0; i < vertexCount(); ++i) {
            packed[i * 4] = extrusions[i * 2];
            packed[i * 4 + 1] = extrusions[i * 2 + 1];
            packed[i * 4 + 2] = fringes[i * 2];
            packed[i * 4 + 3] = fringes[i * 2 + 1];
        }

        return packed;
    }

    // The attributes packed for the vertex shader: side, along (2), limit (4 floats per vertex)
    public float[] packedCoverage() {
        float[] packed = new float[vertexCount() * 4];
        for (int i = 0; i < vertexCount(); ++i) {
            packed[i * 4] = sides[i];
            packed[i * 4 + 1] = alongs[i * 2];
            packed[i * 4 + 2] = alongs[i * 2 + 1];
            packed[i * 4 + 3] = limits[i];
        }

        return packed;
    }

    // Where the vertex shader places the vertex for this half width and fringe (the same formula)
    public Vector2f position(int vertex, float halfWidth, float fringe) {
        float extent = halfWidth + fringe;
        float limit = limits[vertex];
        if (limit < 0f) {
            float[] extrusion = extent <= -limit ? extrusions : fringes;
            return new Vector2f(bases[vertex * 2] + extrusion[vertex * 2] * extent,
                    bases[vertex * 2 + 1] + extrusion[vertex * 2 + 1] * extent);
        }
        float scale = Math.min(extent, limit);
        return new Vector2f(
                bases[vertex * 2] + extrusions[vertex * 2] * scale + fringes[vertex * 2] * fringe,
                bases[vertex * 2 + 1] + extrusions[vertex * 2 + 1] * scale + fringes[vertex * 2 + 1] * fringe);
    }

    /**
     * Gathers the strokes of several polylines into one geometry, their indices shifted by the vertices before them
     * ({@link Stroker#stroke(float[], boolean[], int, int, boolean, EStrokeJoin, EStrokeCap, EStrokeCap, float,
     * Builder)}). Reusable: {@link #clear()} keeps its arrays, so stroking again at the same size allocates nothing
     * but the geometry {@link #build()} makes. Not thread-safe.
     */
    public static final class Builder {
        final FloatList bases = new FloatList();
        final FloatList extrusions = new FloatList();
        final FloatList fringes = new FloatList();
        final FloatList sides = new FloatList();
        final FloatList alongs = new FloatList();
        final FloatList limits = new FloatList();
        final FloatList distances = new FloatList();
        private int[] indices = new int[96];
        private int indexCount;

        // Scratch of Stroker: the cleaned points of the polyline being stroked and its segments
        float[] pointX = new float[16];
        float[] pointY = new float[16];
        boolean[] pointSmooth = new boolean[16];
        float[] pointDistance = new float[16];
        float[] directionX = new float[16];
        float[] directionY = new float[16];
        float[] segmentLength = new float[16];
        int[] startLeft = new int[16];
        int[] startRight = new int[16];
        int[] endLeft = new int[16];
        int[] endRight = new int[16];
        // Distance of the vertices added now (that of the point they are built around)
        float distance;

        /** Removes every vertex and triangle; keeps the arrays. */
        public Builder clear() {
            bases.clear();
            extrusions.clear();
            fringes.clear();
            sides.clear();
            alongs.clear();
            limits.clear();
            distances.clear();
            indexCount = 0;
            return this;
        }

        public int vertexCount() {
            return sides.size();
        }

        public int indexCount() {
            return indexCount;
        }

        public boolean isEmpty() {
            return indexCount == 0;
        }

        /**
         * Copies the bases (2 floats per vertex) into {@code dest} from {@code offset}, without allocating.
         *
         * @throws IndexOutOfBoundsException when dest is too short
         */
        public void writeBases(float[] dest, int offset) {
            checkRoom(dest, offset, bases.size());
            System.arraycopy(bases.values, 0, dest, offset, bases.size());
        }

        /** Copies the extrusions packed as by {@link StrokeGeometry#packedExtrusions()} (4 floats per vertex). */
        public void writePackedExtrusions(float[] dest, int offset) {
            int count = vertexCount();
            checkRoom(dest, offset, count * 4);
            for (int i = 0; i < count; ++i) {
                dest[offset + i * 4] = extrusions.values[i * 2];
                dest[offset + i * 4 + 1] = extrusions.values[i * 2 + 1];
                dest[offset + i * 4 + 2] = fringes.values[i * 2];
                dest[offset + i * 4 + 3] = fringes.values[i * 2 + 1];
            }
        }

        /** Copies the coverage packed as by {@link StrokeGeometry#packedCoverage()} (4 floats per vertex). */
        public void writePackedCoverage(float[] dest, int offset) {
            int count = vertexCount();
            checkRoom(dest, offset, count * 4);
            for (int i = 0; i < count; ++i) {
                dest[offset + i * 4] = sides.values[i];
                dest[offset + i * 4 + 1] = alongs.values[i * 2];
                dest[offset + i * 4 + 2] = alongs.values[i * 2 + 1];
                dest[offset + i * 4 + 3] = limits.values[i];
            }
        }

        /** Copies the indices (3 per triangle, from 0 on the first vertex) into {@code dest} from {@code offset}. */
        public void writeIndices(int[] dest, int offset) {
            if (offset < 0 || offset + indexCount > dest.length)
                throw new IndexOutOfBoundsException(indexCount + " indices from " + offset + " out of " + dest.length);
            System.arraycopy(indices, 0, dest, offset, indexCount);
        }

        private static void checkRoom(float[] dest, int offset, int count) {
            if (offset < 0 || offset + count > dest.length)
                throw new IndexOutOfBoundsException(count + " values from " + offset + " out of " + dest.length);
        }

        /** The geometry of every polyline added since the last {@link #clear()}, in new arrays. */
        public StrokeGeometry build() {
            return new StrokeGeometry(bases.toArray(), extrusions.toArray(), fringes.toArray(), sides.toArray(),
                    alongs.toArray(), limits.toArray(), distances.toArray(), Arrays.copyOf(indices, indexCount));
        }

        // Room for the points of a polyline (and its segments, one more when closed)
        void ensurePoints(int count) {
            if (count <= pointX.length)
                return;
            int capacity = Math.max(count, pointX.length * 2);
            pointX = Arrays.copyOf(pointX, capacity);
            pointY = Arrays.copyOf(pointY, capacity);
            pointSmooth = Arrays.copyOf(pointSmooth, capacity);
            pointDistance = Arrays.copyOf(pointDistance, capacity);
            directionX = Arrays.copyOf(directionX, capacity);
            directionY = Arrays.copyOf(directionY, capacity);
            segmentLength = Arrays.copyOf(segmentLength, capacity);
            startLeft = Arrays.copyOf(startLeft, capacity);
            startRight = Arrays.copyOf(startRight, capacity);
            endLeft = Arrays.copyOf(endLeft, capacity);
            endRight = Arrays.copyOf(endRight, capacity);
        }

        int vertex(float baseX, float baseY, float extrusionX, float extrusionY, float fringeX, float fringeY,
                   float side, float alongWidth, float alongFringe, float limit) {
            bases.add(baseX, baseY);
            extrusions.add(extrusionX, extrusionY);
            fringes.add(fringeX, fringeY);
            sides.add(side);
            alongs.add(alongWidth, alongFringe);
            limits.add(limit);
            distances.add(distance);
            return sides.size() - 1;
        }

        void triangle(int a, int b, int c) {
            if (indexCount + 3 > indices.length)
                indices = Arrays.copyOf(indices, Math.max(indexCount + 3, indices.length * 2));
            indices[indexCount++] = a;
            indices[indexCount++] = b;
            indices[indexCount++] = c;
        }
    }

    // A growing array of floats without boxing
    static final class FloatList {
        private float[] values = new float[64];
        private int size;

        void add(float value) {
            if (size == values.length)
                values = Arrays.copyOf(values, values.length * 2);
            values[size++] = value;
        }

        void add(float first, float second) {
            add(first);
            add(second);
        }

        int size() {
            return size;
        }

        void clear() {
            size = 0;
        }

        float[] toArray() {
            return Arrays.copyOf(values, size);
        }
    }
}
