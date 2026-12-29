package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

import io.github.mightycode.mightylib.graphics.renderer.Mesh;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TilePattern;
import org.joml.Matrix4fc;

import java.util.Arrays;

/**
 * The tiles of a TilePattern that fill a rectangle: found (find), limited (limit), then written in a batch or in the
 * mesh of a renderer drawn alone. Everything is computed along each axis in pixels of the texture from the left top
 * corner of the rectangle, then written in the local space of the renderer, where the rectangle is 1 x 1. One per
 * renderer, nothing allocated by a draw in a batch once its arrays have grown.
 */
public final class PatternCells {
    private static final int VERTICES = 4;
    private static final int[] QUAD_INDICES = {0, 1, 2, 2, 0, 3};

    /**
     * The tiles seen along one axis, in order: first those from the start (its border then the middle repeated, cut at
     * the end border), then the end border, cut at the start of the rectangle when it is larger than it.
     */
    static final class Axis {
        // The rectangle, a tile, and where the end border starts (under 0: larger than the rectangle)
        private double length, tile, end;
        private int startTiles, middleTiles, endTiles;
        private double cutLow, cutHigh;
        // The tiles seen: firstMain + i below mainCount, then firstEnd + i of the end border
        private long firstMain, mainCount, firstEnd, endCount;

        /**
         * @param length  the size of the rectangle, pixels
         * @param tile    the size of a tile, pixels
         * @param tiles   the tiles of the pattern along the axis, its borders included
         * @param cutLow  nothing is drawn before this place (pixels from the start of the rectangle, or infinite)
         * @param cutHigh nothing is drawn after it
         * @param viewLow what the view shows: the tiles out of it are not found, those it cuts are whole
         */
        void find(double length, double tile, int tiles, int startBorder, int endBorder, double cutLow, double cutHigh,
                  double viewLow, double viewHigh) {
            this.length = length;
            this.tile = tile;
            startTiles = startBorder;
            endTiles = endBorder;
            middleTiles = tiles - startBorder - endBorder;
            end = length - endBorder * tile;
            this.cutLow = Math.max(0, cutLow);
            this.cutHigh = Math.min(length, cutHigh);

            firstMain = mainCount = firstEnd = endCount = 0;
            double low = Math.max(this.cutLow, viewLow), high = Math.min(this.cutHigh, viewHigh);
            if (!(low < high))
                return;
            double mainHigh = Math.min(high, end);
            if (low < mainHigh) {
                firstMain = (long) Math.floor(low / tile);
                mainCount = (long) Math.ceil(mainHigh / tile) - firstMain;
            }
            double endLow = Math.max(low, end);
            if (endTiles > 0 && endLow < high) {
                firstEnd = (long) Math.floor((endLow - end) / tile);
                endCount = Math.min(endTiles, (long) Math.ceil((high - end) / tile)) - firstEnd;
            }
        }

        long count() {
            return mainCount + endCount;
        }

        void limit(long count) {
            mainCount = Math.min(mainCount, count);
            endCount = Math.min(endCount, count - mainCount);
        }

        // The index in the pattern of the tile i of those found
        int tileOf(int i) {
            if (i >= mainCount)
                return startTiles + middleTiles + (int) (firstEnd + i - mainCount);
            long at = firstMain + i;
            return (int) (at < startTiles ? at : startTiles + (at - startTiles) % middleTiles);
        }

        // Its two sides, pixels: two tiles that touch give the same value to their common side
        double low(int i) {
            return Math.max(cutLow, start(i));
        }

        double high(int i) {
            double high = i < mainCount ? Math.min(end, (firstMain + i + 1) * tile)
                    : end + (firstEnd + i - mainCount + 1) * tile;
            return Math.min(cutHigh, high);
        }

        // Where the whole tile starts, its cut part included
        double start(int i) {
            return i < mainCount ? (firstMain + i) * tile : end + (firstEnd + i - mainCount) * tile;
        }

        // Written in out: the two sides in the local space (0, 1), then the parts of the tile at these sides (2, 3)
        void sides(int i, double[] out) {
            double start = start(i), low = low(i), high = high(i);
            out[0] = low / length;
            out[1] = high / length;
            out[2] = low - start;
            out[3] = high - start;
        }

        void copyTo(double[] out, int at) {
            out[at] = length;
            out[at + 1] = tile;
            out[at + 2] = end;
            out[at + 3] = cutLow;
            out[at + 4] = cutHigh;
            out[at + 5] = firstMain;
            out[at + 6] = mainCount;
            out[at + 7] = firstEnd;
            out[at + 8] = endCount;
        }
    }

    private static final int AXIS_VALUES = 9;

    private final Axis horizontal = new Axis(), vertical = new Axis();
    private TilePattern pattern;
    private int textureWidth = 1, textureHeight = 1;
    // The left top corner of the rectangle in the local space
    private float cornerX, cornerY;

    // Reused: the sides of a column and of a row, then their places and texture coordinates
    private final double[] sides = new double[4];
    private final float[] column = new float[4], row = new float[4];
    private final float[] region = new float[4];
    // The tile read last, pixels in the texture
    private int tileX, tileY;

    // The mesh of a renderer drawn alone, and what it was built for
    private int positionIndex, textureIndex, regionIndex;
    private TilePattern builtPattern;
    private final double[] wanted = new double[2 * AXIS_VALUES + 4], built = new double[2 * AXIS_VALUES + 4];
    private float[] positions = {}, textures = {}, regions = {};
    private int[] indices = {};

    /** The texture of the tiles, its size in pixels, and the left top corner of the rectangle in the local space. */
    public void set(TilePattern pattern, int textureWidth, int textureHeight, float cornerX, float cornerY) {
        this.pattern = pattern;
        this.textureWidth = textureWidth;
        this.textureHeight = textureHeight;
        this.cornerX = cornerX;
        this.cornerY = cornerY;
    }

    /** Finds the columns of tiles; every value in pixels from the left side of the rectangle. See findRows. */
    public void findColumns(double width, double cutLeft, double cutRight, double viewLeft, double viewRight) {
        horizontal.find(width, pattern.tileWidth(), pattern.columns(), pattern.leftBorder(), pattern.rightBorder(),
                cutLeft, cutRight, viewLeft, viewRight);
    }

    /** Finds the rows of tiles; every value in pixels from the top side of the rectangle. See findColumns. */
    public void findRows(double height, double cutTop, double cutBottom, double viewTop, double viewBottom) {
        vertical.find(height, pattern.tileHeight(), pattern.rows(), pattern.topBorder(), pattern.bottomBorder(),
                cutTop, cutBottom, viewTop, viewBottom);
    }

    /** The cells found, the empty ones included, before their limit. */
    public long count() {
        return horizontal.count() * vertical.count();
    }

    /** Keeps ImageCopies.MAX_COPIES of the cells found, false when they were not more. */
    public boolean limit() {
        // Each axis first: the product of two long counts could overflow
        boolean limited = horizontal.count() > ImageCopies.MAX_COPIES || vertical.count() > ImageCopies.MAX_COPIES;
        horizontal.limit(ImageCopies.MAX_COPIES);
        vertical.limit(ImageCopies.MAX_COPIES);
        if (count() <= ImageCopies.MAX_COPIES)
            return limited;
        vertical.limit(ImageCopies.MAX_COPIES / horizontal.count());
        return true;
    }

    /** Writes the tiles found in the batch, in the draw begun: each one reads only its part of the texture. */
    public void write(DrawBatch2D batch, Matrix4fc model, int color) {
        int columns = (int) horizontal.count(), rows = (int) vertical.count();
        int written = 0;
        for (int y = 0; y < rows; ++y) {
            readRow(y);
            int patternRow = vertical.tileOf(y);
            for (int x = 0; x < columns; ++x) {
                int patternColumn = horizontal.tileOf(x);
                if (pattern.isEmpty(patternColumn, patternRow))
                    continue;
                readColumn(x);
                readTile(patternColumn, patternRow);
                batch.textureRegion(region[0], region[1], region[2], region[3]);
                for (int corner = 0; corner < VERTICES; ++corner) {
                    float localX = column[CornerX(corner)], localY = row[CornerY(corner)];
                    batch.vertex(BatchGeometry2D.TransformX(model, localX, localY),
                            BatchGeometry2D.TransformY(model, localX, localY), u(corner), v(corner), color);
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

    // The place of a side of a column (0, 1) and its part of the tile, pixels (2, 3)
    private void readColumn(int index) {
        horizontal.sides(index, sides);
        Read(sides, cornerX, column);
    }

    private void readRow(int index) {
        vertical.sides(index, sides);
        Read(sides, cornerY, row);
    }

    private static void Read(double[] sides, float corner, float[] out) {
        out[0] = (float) (corner + sides[0]);
        out[1] = (float) (corner + sides[1]);
        out[2] = (float) sides[2];
        out[3] = (float) sides[3];
    }

    // The region of the texture of a tile: left, right, top, bottom, whatever is cut
    private void readTile(int patternColumn, int patternRow) {
        int x = pattern.tileX(patternColumn, patternRow), y = pattern.tileY(patternColumn, patternRow);
        region[0] = x / (float) textureWidth;
        region[1] = (x + pattern.tileWidth()) / (float) textureWidth;
        region[2] = y / (float) textureHeight;
        region[3] = (y + pattern.tileHeight()) / (float) textureHeight;
        tileX = x;
        tileY = y;
    }

    private float u(int corner) {
        return (tileX + column[2 + CornerX(corner)]) / textureWidth;
    }

    private float v(int corner) {
        return (tileY + row[2 + CornerY(corner)]) / textureHeight;
    }

    // ---- Drawn alone ----

    /** Adds what the tiles need to an empty mesh; once, before sendTo. */
    public void prepare(Mesh mesh) {
        mesh.setEboStorage(Mesh.DYNAMIC_STORE);
        mesh.setEbo(new int[0]);
        positionIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        textureIndex = mesh.addVboFloat(new float[0], 2, Mesh.DYNAMIC_STORE);
        regionIndex = mesh.addVboFloat(Mesh.COMMON_TEXTURE_REGION_CHANNEL, new float[0], 4, Mesh.DYNAMIC_STORE);
    }

    /** Sends the tiles found to the mesh, when they are not those it holds. */
    public void sendTo(Mesh mesh) {
        int before = positions.length;
        if (!build())
            return;
        if (positions.length != before)
            mesh.setEbo(indices);
        mesh.updateVbo(positions, positionIndex);
        mesh.updateVbo(textures, textureIndex);
        mesh.updateVbo(regions, regionIndex);
    }

    // Computes the vertices of the tiles found, false when they are those computed last
    boolean build() {
        horizontal.copyTo(wanted, 0);
        vertical.copyTo(wanted, AXIS_VALUES);
        int at = 2 * AXIS_VALUES;
        wanted[at] = textureWidth;
        wanted[at + 1] = textureHeight;
        wanted[at + 2] = cornerX;
        wanted[at + 3] = cornerY;
        if (builtPattern == pattern && Arrays.equals(wanted, built))
            return false;
        builtPattern = pattern;
        System.arraycopy(wanted, 0, built, 0, wanted.length);

        int columns = (int) horizontal.count(), rows = (int) vertical.count();
        int tiles = 0;
        for (int y = 0; y < rows; ++y) {
            for (int x = 0; x < columns; ++x) {
                if (!pattern.isEmpty(horizontal.tileOf(x), vertical.tileOf(y)))
                    ++tiles;
            }
        }
        if (positions.length != tiles * VERTICES * 2)
            resize(tiles);

        int vertex = 0;
        for (int y = 0; y < rows; ++y) {
            readRow(y);
            int patternRow = vertical.tileOf(y);
            for (int x = 0; x < columns; ++x) {
                int patternColumn = horizontal.tileOf(x);
                if (pattern.isEmpty(patternColumn, patternRow))
                    continue;
                readColumn(x);
                readTile(patternColumn, patternRow);
                for (int corner = 0; corner < VERTICES; ++corner, ++vertex) {
                    positions[2 * vertex] = column[CornerX(corner)];
                    positions[2 * vertex + 1] = row[CornerY(corner)];
                    textures[2 * vertex] = u(corner);
                    textures[2 * vertex + 1] = v(corner);
                    System.arraycopy(region, 0, regions, 4 * vertex, 4);
                }
            }
        }
        return true;
    }

    private void resize(int tiles) {
        positions = new float[tiles * VERTICES * 2];
        textures = new float[tiles * VERTICES * 2];
        regions = new float[tiles * VERTICES * 4];
        indices = new int[tiles * QUAD_INDICES.length];
        for (int tile = 0; tile < tiles; ++tile) {
            for (int index = 0; index < QUAD_INDICES.length; ++index)
                indices[tile * QUAD_INDICES.length + index] = tile * VERTICES + QUAD_INDICES[index];
        }
    }

    // The vertices of the last build, a pair for each corner of each tile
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
