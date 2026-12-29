package io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal;

/** What the shape of a pattern of tiles refuses, before its tiles are read. */
public final class PatternShape {
    private PatternShape() {}

    /**
     * Checks the rows of a pattern.
     * @param tiles the index of each tile, the value empty for an empty cell
     * @throws IllegalArgumentException without any tile, for a number of tiles that is not a multiple of the columns,
     *                                  or an index below 0
     */
    public static void Check(int columns, int[] tiles, int empty) {
        if (columns < 1)
            throw new IllegalArgumentException("a pattern has at least 1 column, got " + columns);
        if (tiles.length % columns != 0)
            throw new IllegalArgumentException(tiles.length + " tiles do not fill rows of " + columns + " columns");
        boolean any = false;
        for (int tile : tiles) {
            if (tile == empty)
                continue;
            if (tile < 0)
                throw new IllegalArgumentException("no tile " + tile + ": from 0, or " + empty
                        + " for an empty cell");
            any = true;
        }
        if (!any)
            throw new IllegalArgumentException("a pattern has at least one tile");
    }

    /**
     * Checks the borders of a pattern of these columns and rows.
     * @throws IllegalArgumentException for a border below 0, or borders that leave no tile between them
     */
    public static void CheckBorders(int columns, int rows, int left, int top, int right, int bottom) {
        if (left < 0 || top < 0 || right < 0 || bottom < 0)
            throw new IllegalArgumentException("borders of at least 0 tiles expected, got " + left + ", " + top + ", "
                    + right + ", " + bottom);
        if ((long) left + right >= columns)
            throw new IllegalArgumentException("borders of " + left + " and " + right + " columns leave no tile to "
                    + "repeat between them, of " + columns + " columns");
        if ((long) top + bottom >= rows)
            throw new IllegalArgumentException("borders of " + top + " and " + bottom + " rows leave no tile to repeat "
                    + "between them, of " + rows + " rows");
    }
}
