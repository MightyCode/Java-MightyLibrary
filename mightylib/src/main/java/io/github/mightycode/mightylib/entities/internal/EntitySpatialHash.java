package io.github.mightycode.mightylib.entities.internal;

import java.util.Arrays;
import java.util.List;

/**
 * Items (the entities of a world) by square cells, for the queries by area: an item is listed in every cell its box
 * overlaps, moved only when that range of cells changes. Built like the spatial hash of the arcade physics (open
 * addressing table of cells, keys kept until a rebuild drops the empty ones; lists of linked nodes of a pool), with
 * boxes in float units and an item known by a handle: allocation free once its arrays are large enough, also for
 * items that keep entering new cells. One thread.
 */
public final class EntitySpatialHash<T> {
    private static final int NONE = -1;
    // Handles packed with their order in a long to sort the results (order in the high bits)
    private static final int HANDLE_BITS = 24;
    private static final int MAX_HANDLES = 1 << HANDLE_BITS;

    private float cellSize;

    // Table of the cells: key (column and row packed), first node of its list
    private long[] keys = new long[64];
    private int[] heads = new int[64];
    private boolean[] used = new boolean[64];
    private int usedCount;
    private long[] spareKeys = new long[0];
    private int[] spareHeads = new int[0];
    private boolean[] spareUsed = new boolean[0];

    // Pool of the nodes: handle and next node of the list, free nodes chained by next
    private int[] nodeHandles = new int[64];
    private int[] nodeNext = new int[64];
    private int freeNode = NONE;
    private int nodeCount;

    // The items by handle: item, order, box, cells, mark of the last query; free handles chained by itemNext
    private Object[] items = new Object[16];
    private long[] orders = new long[16];
    private float[] boxes = new float[16 * 4];
    private int[] cells = new int[16 * 4];
    private int[] marks = new int[16];
    private int[] freeHandles = new int[16];
    private int freeCount;
    private int handleCount;

    private int queryMark;
    private long visits;
    private long[] results = new long[16];
    private int resultCount;

    /** @param cellSize side of a cell, units, more than 0 */
    public EntitySpatialHash(float cellSize) {
        this.cellSize = checkedCellSize(cellSize);
    }

    private static float checkedCellSize(float cellSize) {
        if (!(cellSize > 0) || Float.isInfinite(cellSize))
            throw new IllegalArgumentException("The side of a cell is more than 0: " + cellSize);
        return cellSize;
    }

    /** The side of a cell, units. */
    public float cellSize() {
        return cellSize;
    }

    /** Changes the side of the cells: every item is listed again. */
    public void setCellSize(float cellSize) {
        float size = checkedCellSize(cellSize);
        if (size == this.cellSize)
            return;
        for (int handle = 0; handle < handleCount; ++handle) {
            if (items[handle] != null)
                unlist(handle);
        }
        this.cellSize = size;
        for (int handle = 0; handle < handleCount; ++handle) {
            if (items[handle] != null)
                list(handle);
        }
    }

    /**
     * Lists an item.
     *
     * @param order its rank in the results (unique, the order of addition to the world)
     * @return its handle, until {@link #remove}
     */
    public int add(T item, long order, float x, float y, float width, float height) {
        int handle;
        if (freeCount > 0) {
            handle = freeHandles[--freeCount];
        } else {
            if (handleCount == MAX_HANDLES)
                throw new IllegalStateException("More than " + MAX_HANDLES + " items in a spatial index");
            if (handleCount == items.length)
                growItems();
            handle = handleCount++;
        }
        items[handle] = item;
        orders[handle] = order;
        setBox(handle, x, y, width, height);
        list(handle);
        return handle;
    }

    /** Changes the box of an item: listed again only when its range of cells changes. */
    public void move(int handle, float x, float y, float width, float height) {
        setBox(handle, x, y, width, height);
        int base = handle * 4;
        if (column(x) == cells[base] && row(y) == cells[base + 1] && column(x + width) == cells[base + 2]
                && row(y + height) == cells[base + 3])
            return;
        unlist(handle);
        list(handle);
    }

    /** Takes an item out; its handle may be given to another one. */
    public void remove(int handle) {
        unlist(handle);
        items[handle] = null;
        if (freeCount == freeHandles.length)
            freeHandles = Arrays.copyOf(freeHandles, freeHandles.length * 2);
        freeHandles[freeCount++] = handle;
    }

    /**
     * Adds to {@code out} the items whose box overlaps the area (see {@link #Overlaps}), each once, in their order.
     *
     * @return the number of items added
     */
    @SuppressWarnings("unchecked")
    public int query(float left, float top, float right, float bottom, List<? super T> out) {
        ++queryMark;
        long[] found = results;
        resultCount = 0;
        int column0 = column(left);
        int row0 = row(top);
        int column1 = column(right);
        int row1 = row(bottom);
        // An area of more cells than the table holds: through the table instead of the area
        boolean throughTable = (double) (column1 - column0 + 1) * (row1 - row0 + 1) > usedCount;
        if (throughTable) {
            for (int slot = 0; slot < keys.length; ++slot) {
                if (!used[slot])
                    continue;
                int column = (int) (keys[slot] >> 32);
                int row = (int) keys[slot];
                if (column >= column0 && column <= column1 && row >= row0 && row <= row1)
                    found = collect(slot, found, left, top, right, bottom);
            }
        } else {
            for (int row = row0; row <= row1; ++row) {
                for (int column = column0; column <= column1; ++column) {
                    int slot = slotOf(key(column, row), false);
                    if (slot != NONE)
                        found = collect(slot, found, left, top, right, bottom);
                }
            }
        }
        int count = resultCount;
        resultCount = 0;
        results = found;
        Arrays.sort(found, 0, count);
        for (int i = 0; i < count; ++i)
            out.add((T) items[(int) (found[i] & (MAX_HANDLES - 1))]);
        return count;
    }

    // Adds the items of the cell that overlap the area and were not seen by this query
    private long[] collect(int slot, long[] found, float left, float top, float right, float bottom) {
        long[] array = found;
        for (int node = heads[slot]; node != NONE; node = nodeNext[node]) {
            int handle = nodeHandles[node];
            ++visits;
            if (marks[handle] == queryMark)
                continue;
            marks[handle] = queryMark;
            int base = handle * 4;
            if (Overlaps(boxes[base], boxes[base + 1], boxes[base + 2], boxes[base + 3], left, top, right, bottom)) {
                if (resultCount == array.length)
                    array = Arrays.copyOf(array, array.length * 2);
                array[resultCount++] = (orders[handle] << HANDLE_BITS) | handle;
            }
        }
        return array;
    }

    /**
     * True when the box (x, y, width, height) overlaps the area (left, top, right, bottom), units: sides of positive
     * length overlap when they share more than a point; a side of length 0 (a point, a line) overlaps when it is in
     * the area, its left (top) side included, its right (bottom) side excluded.
     */
    public static boolean Overlaps(float x, float y, float width, float height,
                                   float left, float top, float right, float bottom) {
        return Overlaps1D(x, width, left, right) && Overlaps1D(y, height, top, bottom);
    }

    private static boolean Overlaps1D(float start, float length, float min, float max) {
        return length > 0 ? start < max && start + length > min : start >= min && start < max;
    }

    /** Number of cells in the table (empty ones included), for the tests. */
    public int cells() {
        return usedCount;
    }

    /** Nodes read by the queries since the creation, for the tests (the work of the queries). */
    public long visits() {
        return visits;
    }

    private int column(float x) {
        return Cell(x / cellSize);
    }

    private int row(float y) {
        return Cell(y / cellSize);
    }

    private static int Cell(float value) {
        double floor = Math.floor(value);
        if (floor <= Integer.MIN_VALUE / 2.0)
            return Integer.MIN_VALUE / 2;
        if (floor >= Integer.MAX_VALUE / 2.0)
            return Integer.MAX_VALUE / 2;
        return (int) floor;
    }

    private void setBox(int handle, float x, float y, float width, float height) {
        int base = handle * 4;
        boxes[base] = x;
        boxes[base + 1] = y;
        boxes[base + 2] = width;
        boxes[base + 3] = height;
    }

    private void list(int handle) {
        int base = handle * 4;
        float x = boxes[base];
        float y = boxes[base + 1];
        int column0 = column(x);
        int row0 = row(y);
        int column1 = column(x + boxes[base + 2]);
        int row1 = row(y + boxes[base + 3]);
        cells[base] = column0;
        cells[base + 1] = row0;
        cells[base + 2] = column1;
        cells[base + 3] = row1;
        for (int row = row0; row <= row1; ++row) {
            for (int column = column0; column <= column1; ++column)
                insert(slotOf(key(column, row), true), handle);
        }
    }

    private void unlist(int handle) {
        int base = handle * 4;
        for (int row = cells[base + 1]; row <= cells[base + 3]; ++row) {
            for (int column = cells[base]; column <= cells[base + 2]; ++column) {
                int slot = slotOf(key(column, row), false);
                if (slot != NONE)
                    unlink(slot, handle);
            }
        }
    }

    private void growItems() {
        int capacity = items.length * 2;
        items = Arrays.copyOf(items, capacity);
        orders = Arrays.copyOf(orders, capacity);
        boxes = Arrays.copyOf(boxes, capacity * 4);
        cells = Arrays.copyOf(cells, capacity * 4);
        marks = Arrays.copyOf(marks, capacity);
    }

    private static long key(int column, int row) {
        return ((long) column << 32) | (row & 0xffffffffL);
    }

    private static int hash(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        return (int) (h ^ (h >>> 32));
    }

    private int slotOf(long key, boolean create) {
        int mask = keys.length - 1;
        int slot = hash(key) & mask;
        while (used[slot]) {
            if (keys[slot] == key)
                return slot;
            slot = (slot + 1) & mask;
        }
        if (!create)
            return NONE;

        if ((usedCount + 1) * 4 > keys.length * 3) {
            grow();
            return slotOf(key, true);
        }

        used[slot] = true;
        keys[slot] = key;
        heads[slot] = NONE;
        ++usedCount;
        return slot;
    }

    private void grow() {
        long[] oldKeys = keys;
        int[] oldHeads = heads;
        boolean[] oldUsed = used;
        int kept = 0;
        for (int i = 0; i < oldKeys.length; ++i) {
            if (oldUsed[i] && oldHeads[i] != NONE)
                ++kept;
        }

        int capacity = oldKeys.length;
        while ((kept + 1) * 2 > capacity)
            capacity *= 2;
        if (spareKeys.length == capacity) {
            keys = spareKeys;
            heads = spareHeads;
            used = spareUsed;
            Arrays.fill(used, false);
        } else {
            keys = new long[capacity];
            heads = new int[capacity];
            used = new boolean[capacity];
        }
        usedCount = 0;
        int mask = capacity - 1;
        for (int i = 0; i < oldKeys.length; ++i) {
            if (!oldUsed[i] || oldHeads[i] == NONE)
                continue;
            int slot = hash(oldKeys[i]) & mask;
            while (used[slot])
                slot = (slot + 1) & mask;
            used[slot] = true;
            keys[slot] = oldKeys[i];
            heads[slot] = oldHeads[i];
            ++usedCount;
        }

        spareKeys = oldKeys;
        spareHeads = oldHeads;
        spareUsed = oldUsed;
    }

    private void insert(int slot, int handle) {
        int node = freeNode;
        if (node != NONE) {
            freeNode = nodeNext[node];
        } else {
            if (nodeCount == nodeHandles.length) {
                nodeHandles = Arrays.copyOf(nodeHandles, nodeCount * 2);
                nodeNext = Arrays.copyOf(nodeNext, nodeCount * 2);
            }
            node = nodeCount++;
        }
        nodeHandles[node] = handle;
        nodeNext[node] = heads[slot];
        heads[slot] = node;
    }

    private void unlink(int slot, int handle) {
        int previous = NONE;
        for (int node = heads[slot]; node != NONE; node = nodeNext[node]) {
            if (nodeHandles[node] != handle) {
                previous = node;
                continue;
            }
            if (previous == NONE)
                heads[slot] = nodeNext[node];
            else
                nodeNext[previous] = nodeNext[node];
            nodeNext[node] = freeNode;
            freeNode = node;
            return;
        }
    }
}
