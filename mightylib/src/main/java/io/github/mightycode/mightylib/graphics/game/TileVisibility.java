package io.github.mightycode.mightylib.graphics.game;

/**
 * Which tiles of a map the view shows, without OpenGL: the range of columns or rows a box covers, and the tiles of a
 * row of the compact arrays in a range of columns.
 */
final class TileVisibility {
    private TileVisibility() {}

    /**
     * The cells (columns or rows) of [0, count) that overlap a segment [min, max]: cell i spans [i * size + start,
     * i * size + end]; a cell that only touches it (no pixel in common) is not. Written as first, last at out[at],
     * out[at + 1]; last < first when none.
     */
    static void Range(float min, float max, float size, float start, float end, int count, int[] out, int at) {
        float low = Math.min(start, end), high = Math.max(start, end);
        // i * size + low < max and i * size + high > min
        double first = Math.floor((min - high) / (double) size) + 1;
        double last = Math.ceil((max - low) / (double) size) - 1;
        out[at] = (int) Math.max(0, Math.min(count, first));
        out[at + 1] = (int) Math.max(-1, Math.min(count - 1, last));
    }

    /** The first tile of [from, to) whose column is at least column (to when none): columns ascending in a row. */
    static int FirstInRow(int[] columns, int from, int to, int column) {
        int low = from, high = to;
        while (low < high) {
            int middle = (low + high) >>> 1;
            if (columns[middle] < column)
                low = middle + 1;
            else
                high = middle;
        }
        return low;
    }
}
