package io.github.mightycode.mightylib.physics.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.CutoutSet2D;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import io.github.mightycode.mightylib.physics.cutout.ECutoutSide;

import java.util.Arrays;
import java.util.List;

/**
 * Carves one square cell of a grid with the zones of a set: the matter of the cell (whole, or boxes) minus the union
 * of the zones (or within it), as boxes made of the longest runs of each row, joined downward while the runs are the
 * same. With the rule of the entering side of the arcade solver, these boxes block exactly the pixel that enters a
 * pixel of matter. Shared by the cut grids of the collisions and of the shadows. Allocation free once its arrays
 * have grown; not thread-safe.
 */
public final class CutoutCarver {
    /** No zone changes the cell: read the cell of the base. */
    public static final int INTACT = 0;
    /** No pixel of matter is left. */
    public static final int EMPTY = 1;
    /** The boxes ({@link #boxCount}, {@link #box}) are the matter left. */
    public static final int CARVED = 2;

    private final int[] span = new int[2];
    private final int[] bounds = new int[4];
    // A box of the base read by copyBaseBoxes
    private final int[] scratch = new int[4];
    private CutoutZone2D[] zones = new CutoutZone2D[4];
    private int zoneCount;
    private int cellLeft;
    private int cellTop;
    private int cellSize;

    // Boxes of the base (left, top, width, height after each other), none for the whole cell
    private int[] base = new int[16];
    private int baseCount;
    // Boxes carved, in pixels from the top left corner of the cell
    private int[] boxes = new int[64];
    private int boxCount;

    // Runs of a row (first, last after each other) and the boxes still growing downward (indices in boxes)
    private int[] material = new int[8];
    private int materialCount;
    private int[] cut = new int[8];
    private int cutCount;
    private int[] result = new int[8];
    private int resultCount;
    private int[] open = new int[8];
    private int[] nextOpen = new int[8];
    private int openCount;

    /**
     * Starts a cell: keeps the enabled zones of the set whose box meets it.
     * @param left left pixel of the cell
     * @param top  top pixel of the cell
     * @param size size of the cell in pixels
     * @return the number of zones meeting the cell (0: the cell is intact outside the zones, empty inside them)
     */
    public int begin(CutoutSet2D set, int left, int top, int size) {
        cellLeft = left;
        cellTop = top;
        cellSize = size;
        zoneCount = 0;
        baseCount = 0;
        List<CutoutZone2D> all = set.zones();
        for (int i = 0; i < all.size(); ++i) {
            CutoutZone2D zone = all.get(i);
            if (!zone.isEnabled())
                continue;
            zone.bounds(bounds);
            if ((long) bounds[0] < (long) left + size && (long) bounds[0] + bounds[2] > left
                    && (long) bounds[1] < (long) top + size && (long) bounds[1] + bounds[3] > top) {
                if (zoneCount == zones.length)
                    zones = Arrays.copyOf(zones, zoneCount * 2);
                zones[zoneCount++] = zone;
            }
        }
        return zoneCount;
    }

    /**
     * Starts the cell {@code (column, row)} of a grid of square cells, as {@link #begin} at its pixels.
     * @return the number of zones meeting the cell, 0 also for a cell out of the {@code int} pixels
     */
    public int beginCell(CutoutSet2D set, int originX, int originY, int column, int row, int size) {
        long left = originX + (long) column * size;
        long top = originY + (long) row * size;
        if (left < Integer.MIN_VALUE || left + size > Integer.MAX_VALUE || top < Integer.MIN_VALUE
                || top + size > Integer.MAX_VALUE) {
            zoneCount = 0;
            baseCount = 0;
            return 0;
        }
        return begin(set, (int) left, (int) top, size);
    }

    /** The boxes of a cell of the grid cut, in its own terms (an arcade grid, an occluder grid). */
    public interface IBaseBoxes {
        /** Writes the box {@code index} of the cell into {@code out}: left, top, width, height in the cell. */
        void box(int column, int row, int index, int[] out);
    }

    /**
     * Copies the boxes of the base cell as {@link #baseBoxes} after {@link #begin}.
     * @param count number of boxes of the cell, 0 for the whole cell
     */
    public void copyBaseBoxes(IBaseBoxes source, int column, int row, int count) {
        int[] filled = baseBoxes(count);
        for (int i = 0; i < count; ++i) {
            source.box(column, row, i, scratch);
            System.arraycopy(scratch, 0, filled, i * 4, 4);
        }
    }

    /**
     * The array to fill with the boxes of the base (left, top, width, height after each other, from the top left
     * corner of the cell), after {@link #begin}.
     * @param count number of boxes, 0 for the whole cell
     */
    public int[] baseBoxes(int count) {
        base = grow(base, count * 4);
        baseCount = count;
        return base;
    }

    /**
     * Carves the cell started by {@link #begin} with the boxes of {@link #baseBoxes} (none given: the whole cell).
     * @param kept    the side of the zones where the matter stays
     * @param topOnly carve only the top row of each box (a one-way cell blocks only by it): the boxes keep their
     *                height
     * @return {@link #INTACT}, {@link #EMPTY} or {@link #CARVED}
     */
    public int carve(ECutoutSide kept, boolean topOnly) {
        boxCount = 0;
        if (zoneCount == 0)
            return kept == ECutoutSide.OUTSIDE ? INTACT : EMPTY;
        return topOnly ? carveTops(kept) : carveRows(kept);
    }

    /**
     * Number of boxes after {@link #carve} gave {@link #CARVED}, 0 after {@link #EMPTY}; after {@link #INTACT} with a
     * zone meeting the cell, boxes of the same matter as the base.
     */
    public int boxCount() {
        return boxCount;
    }

    /** Writes a carved box into {@code out}: left, top, width, height from the top left corner of the cell. */
    public void box(int index, int[] out) {
        System.arraycopy(boxes, index * 4, out, 0, 4);
    }

    private int carveRows(ECutoutSide kept) {
        boolean intact = true;
        openCount = 0;
        for (int row = 0; row < cellSize; ++row) {
            materialRow(row);
            cutRow(cellTop + row);
            if (kept == ECutoutSide.OUTSIDE)
                subtract();
            else
                intersect();
            intact &= sameAsMaterial();
            joinDown(row);
        }

        if (intact)
            return INTACT;
        return boxCount == 0 ? EMPTY : CARVED;
    }

    private int carveTops(ECutoutSide kept) {
        boolean intact = true;
        int count = Math.max(1, baseCount);
        for (int i = 0; i < count; ++i) {
            int left = baseCount == 0 ? 0 : base[i * 4];
            int top = baseCount == 0 ? 0 : base[i * 4 + 1];
            int width = baseCount == 0 ? cellSize : base[i * 4 + 2];
            int height = baseCount == 0 ? cellSize : base[i * 4 + 3];
            material = grow(material, 2);
            material[0] = left;
            material[1] = left + width - 1;
            materialCount = 1;
            cutRow(cellTop + top);
            if (kept == ECutoutSide.OUTSIDE)
                subtract();
            else
                intersect();
            intact &= sameAsMaterial();
            for (int s = 0; s < resultCount; ++s)
                addBox(result[s * 2], top, result[s * 2 + 1] - result[s * 2] + 1, height);
        }

        if (intact)
            return INTACT;
        return boxCount == 0 ? EMPTY : CARVED;
    }

    // The runs of matter of a row of the cell: the union of the boxes of the base that cross it
    private void materialRow(int row) {
        materialCount = 0;
        if (baseCount == 0) {
            material = grow(material, 2);
            material[0] = 0;
            material[1] = cellSize - 1;
            materialCount = 1;
            return;
        }

        material = grow(material, baseCount * 2);
        for (int i = 0; i < baseCount; ++i) {
            int top = base[i * 4 + 1];
            if (row < top || row >= top + base[i * 4 + 3])
                continue;
            material[materialCount * 2] = base[i * 4];
            material[materialCount * 2 + 1] = base[i * 4] + base[i * 4 + 2] - 1;
            ++materialCount;
        }
        materialCount = sortAndJoin(material, materialCount);
    }

    // The runs of the zones of a row, from the left of the cell, within it
    private void cutRow(int pixelRow) {
        cut = grow(cut, zoneCount * 2);
        cutCount = 0;
        for (int i = 0; i < zoneCount; ++i) {
            if (!zones[i].rowSpan(pixelRow, 0, span))
                continue;
            long first = Math.max(0L, (long) span[0] - cellLeft);
            long last = Math.min(cellSize - 1L, (long) span[1] - cellLeft);
            if (first > last)
                continue;
            cut[cutCount * 2] = (int) first;
            cut[cutCount * 2 + 1] = (int) last;
            ++cutCount;
        }
        cutCount = sortAndJoin(cut, cutCount);
    }

    // Sorts the runs by their first pixel and joins those that overlap or touch; returns their number
    private static int sortAndJoin(int[] runs, int count) {
        for (int i = 1; i < count; ++i) {
            int first = runs[i * 2];
            int last = runs[i * 2 + 1];
            int j = i - 1;
            while (j >= 0 && runs[j * 2] > first) {
                runs[(j + 1) * 2] = runs[j * 2];
                runs[(j + 1) * 2 + 1] = runs[j * 2 + 1];
                --j;
            }
            runs[(j + 1) * 2] = first;
            runs[(j + 1) * 2 + 1] = last;
        }

        int kept = 0;
        for (int i = 0; i < count; ++i) {
            if (kept > 0 && runs[i * 2] <= runs[(kept - 1) * 2 + 1] + 1) {
                runs[(kept - 1) * 2 + 1] = Math.max(runs[(kept - 1) * 2 + 1], runs[i * 2 + 1]);
            } else {
                runs[kept * 2] = runs[i * 2];
                runs[kept * 2 + 1] = runs[i * 2 + 1];
                ++kept;
            }
        }
        return kept;
    }

    // result = material minus the cut runs
    private void subtract() {
        result = grow(result, (materialCount + cutCount) * 2);
        resultCount = 0;
        for (int i = 0; i < materialCount; ++i) {
            int from = material[i * 2];
            int last = material[i * 2 + 1];
            for (int j = 0; j < cutCount && from <= last; ++j) {
                int cutFirst = cut[j * 2];
                int cutLast = cut[j * 2 + 1];
                if (cutLast < from || cutFirst > last)
                    continue;
                if (cutFirst > from)
                    addResult(from, cutFirst - 1);
                from = cutLast + 1;
            }
            if (from <= last)
                addResult(from, last);
        }
    }

    // result = material within the cut runs
    private void intersect() {
        result = grow(result, (materialCount + cutCount) * 2);
        resultCount = 0;
        for (int i = 0; i < materialCount; ++i) {
            for (int j = 0; j < cutCount; ++j) {
                int first = Math.max(material[i * 2], cut[j * 2]);
                int last = Math.min(material[i * 2 + 1], cut[j * 2 + 1]);
                if (first <= last)
                    addResult(first, last);
            }
        }
    }

    private void addResult(int first, int last) {
        result[resultCount * 2] = first;
        result[resultCount * 2 + 1] = last;
        ++resultCount;
    }

    private boolean sameAsMaterial() {
        if (resultCount != materialCount)
            return false;
        for (int i = 0; i < resultCount * 2; ++i) {
            if (result[i] != material[i])
                return false;
        }
        return true;
    }

    // A run the same as one of the boxes open above it makes it one row higher; any other starts a box
    private void joinDown(int row) {
        nextOpen = grow(nextOpen, resultCount);
        int next = 0;
        int above = 0;
        for (int s = 0; s < resultCount; ++s) {
            int first = result[s * 2];
            int last = result[s * 2 + 1];
            while (above < openCount && boxes[open[above] * 4] < first)
                ++above;
            int box = above < openCount ? open[above] : -1;
            if (box >= 0 && boxes[box * 4] == first && boxes[box * 4] + boxes[box * 4 + 2] - 1 == last) {
                ++boxes[box * 4 + 3];
                ++above;
            } else {
                box = boxCount;
                addBox(first, row, last - first + 1, 1);
            }
            nextOpen[next++] = box;
        }

        int[] swap = open;
        open = nextOpen;
        nextOpen = swap;
        openCount = next;
    }

    private void addBox(int left, int top, int width, int height) {
        boxes = grow(boxes, (boxCount + 1) * 4);
        boxes[boxCount * 4] = left;
        boxes[boxCount * 4 + 1] = top;
        boxes[boxCount * 4 + 2] = width;
        boxes[boxCount * 4 + 3] = height;
        ++boxCount;
    }

    private static int[] grow(int[] array, int needed) {
        if (array.length >= needed)
            return array;
        return Arrays.copyOf(array, Math.max(needed, array.length * 2));
    }
}
