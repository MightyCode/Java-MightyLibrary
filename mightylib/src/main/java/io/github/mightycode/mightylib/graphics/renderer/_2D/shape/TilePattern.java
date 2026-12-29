package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.resources.animation.AnimationClip;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import org.joml.Vector4i;

import java.util.Objects;

/**
 * Tiles of a sheet put side by side in columns and rows, to fill a rectangle of any size ({@link TilePatternRenderer}):
 * borders that stay whole at its edges, and a middle repeated between them. Without borders, the whole pattern is
 * repeated from the left top corner.
 * <pre>
 * // A bridge of any length: its left end, its deck repeated, its right end
 * TilePattern bridge = TilePattern.of(set, 3, 40, 41, 42).withBorders(1, 0, 1, 0);
 * </pre>
 * The tiles are the clips of a set of animations by their index: for a tile set of Tiled, the ids of its tiles. Not
 * modifiable: a set loaded again needs a new pattern.
 */
public final class TilePattern {
    /** The index of an empty cell of the pattern: nothing is drawn there. */
    public static final int EMPTY = -1;

    private final int columns, rows;
    private final int tileWidth, tileHeight;
    // The left top corner of each tile in the texture, pixels, row after row; x -1 for an empty cell
    private final int[] places;
    private final int left, top, right, bottom;

    private TilePattern(int columns, int rows, int tileWidth, int tileHeight, int[] places, int left, int top,
                        int right, int bottom) {
        this.columns = columns;
        this.rows = rows;
        this.tileWidth = tileWidth;
        this.tileHeight = tileHeight;
        this.places = places;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    /**
     * The pattern of these clips, row after row, without borders. A clip of several frames gives its first one.
     *
     * @param set     a loaded set
     * @param columns the number of tiles in a row
     * @param clips   the index of each clip in the set from 0 (the id of a tile of Tiled), {@link #EMPTY} for a cell
     *                that stays empty
     * @throws IllegalArgumentException without any tile, for a number of tiles that is not a multiple of the columns,
     *                                  an index the set does not have, or tiles of different sizes
     */
    public static TilePattern of(AnimationSetData set, int columns, int... clips) {
        Objects.requireNonNull(set, "set");
        if (columns < 1)
            throw new IllegalArgumentException("a pattern has at least 1 column, got " + columns);
        if (clips.length % columns != 0)
            throw new IllegalArgumentException(clips.length + " tiles do not fill rows of " + columns + " columns");

        int[] places = new int[clips.length * 2];
        int width = 0, height = 0;
        for (int i = 0; i < clips.length; ++i) {
            if (clips[i] == EMPTY) {
                places[2 * i] = -1;
                continue;
            }
            if (clips[i] < 0 || clips[i] >= set.clipCount())
                throw new IllegalArgumentException("no tile " + clips[i] + " in the set " + set.getDataName() + ", of "
                        + set.clipCount() + " tiles");
            AnimationClip clip = set.clip(clips[i]);
            Vector4i frame = clip.frame(0).getFramePositionReference();
            if (width == 0) {
                width = frame.z;
                height = frame.w;
            } else if (width != frame.z || height != frame.w) {
                throw new IllegalArgumentException("the tiles of a pattern have the same size: " + clip.name() + " is "
                        + frame.z + " x " + frame.w + ", the first one " + width + " x " + height);
            }
            places[2 * i] = frame.x;
            places[2 * i + 1] = frame.y;
        }
        if (width <= 0 || height <= 0)
            throw new IllegalArgumentException("a pattern has at least one tile");
        return new TilePattern(columns, clips.length / columns, width, height, places, 0, 0, 0, 0);
    }

    /**
     * The same tiles with these borders: the numbers of columns (left, right) and of rows (top, bottom) that stay at
     * the edges of the rectangle, each drawn once; the tiles between them are repeated.
     *
     * @throws IllegalArgumentException for a border below 0, or borders that leave no tile between them
     */
    public TilePattern withBorders(int left, int top, int right, int bottom) {
        if (left < 0 || top < 0 || right < 0 || bottom < 0)
            throw new IllegalArgumentException("borders of at least 0 tiles expected, got " + left + ", " + top + ", "
                    + right + ", " + bottom);
        if ((long) left + right >= columns)
            throw new IllegalArgumentException("borders of " + left + " and " + right + " columns leave no tile to "
                    + "repeat between them, of " + columns + " columns");
        if ((long) top + bottom >= rows)
            throw new IllegalArgumentException("borders of " + top + " and " + bottom + " rows leave no tile to repeat "
                    + "between them, of " + rows + " rows");
        return new TilePattern(columns, rows, tileWidth, tileHeight, places, left, top, right, bottom);
    }

    public int columns() {
        return columns;
    }

    public int rows() {
        return rows;
    }

    /** The width of a tile, in pixels of the texture. */
    public int tileWidth() {
        return tileWidth;
    }

    /** The height of a tile, in pixels of the texture. */
    public int tileHeight() {
        return tileHeight;
    }

    /** Whether nothing is drawn in this cell of the pattern. */
    public boolean isEmpty(int column, int row) {
        return tileX(column, row) < 0;
    }

    /** The left side of the tile of this cell in the texture, pixels; -1 for an empty cell. */
    public int tileX(int column, int row) {
        return places[2 * (Objects.checkIndex(row, rows) * columns + Objects.checkIndex(column, columns))];
    }

    /** The top side of the tile of this cell in the texture, pixels; 0 for an empty cell. */
    public int tileY(int column, int row) {
        return places[2 * (Objects.checkIndex(row, rows) * columns + Objects.checkIndex(column, columns)) + 1];
    }

    /** The columns that stay at the left edge. */
    public int leftBorder() {
        return left;
    }

    /** The rows that stay at the top edge. */
    public int topBorder() {
        return top;
    }

    /** The columns that stay at the right edge. */
    public int rightBorder() {
        return right;
    }

    /** The rows that stay at the bottom edge. */
    public int bottomBorder() {
        return bottom;
    }
}
