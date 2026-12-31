package io.github.mightycode.mightylib.physics.arcade;

import java.util.Arrays;
import java.util.List;

// The bodies of a world by square cells of cellSize() pixels, for the searches of the solver: a body is listed in every
// cell its box overlaps, updated only when that range of cells changes. The cells are an open addressing table (keys
// never removed: an empty cell stays until the table is rebuilt, which drops the empty ones, into spare arrays when
// its size does not change) whose lists are linked nodes of a pool: allocation free once the arrays are large enough,
// also for bodies that keep entering new cells.
final class ArcadeSpatialHash {
    static final int DEFAULT_CELL_SIZE = 64;

    private static final int NONE = -1;

    // The side of a cell is 1 << cellShift pixels
    private int cellShift = Integer.numberOfTrailingZeros(DEFAULT_CELL_SIZE);

    // Table of the cells: key (column and row packed), first node of its list, NONE for an empty slot
    private long[] keys = new long[64];
    private int[] heads = new int[64];
    private boolean[] used = new boolean[64];
    private int usedCount;
    // Arrays of the table before its last rebuild, reused by the next rebuild at the same size
    private long[] spareKeys = new long[0];
    private int[] spareHeads = new int[0];
    private boolean[] spareUsed = new boolean[0];

    // Pool of the nodes: body and next node of the list, free nodes chained by next
    private ArcadeBody[] nodeBodies = new ArcadeBody[64];
    private int[] nodeNext = new int[64];
    private int freeNode = NONE;
    private int nodeCount;

    private int queryMark;
    // Nodes read by the queries since the creation, for the tests (the work of the searches)
    private long visits;
    // Bodies found by the last query, until released
    private ArcadeBody[] results = new ArcadeBody[16];
    private int resultCount;

    int cellSize() {
        return 1 << cellShift;
    }

    // Changes the side of the cells (a power of two): the bodies it holds are listed again
    void setCellSize(int cellSize, List<ArcadeBody> bodies) {
        int shift = Integer.numberOfTrailingZeros(cellSize);
        if (shift == cellShift)
            return;

        cellShift = shift;
        for (int i = 0; i < bodies.size(); ++i) {
            ArcadeBody body = bodies.get(i);
            // Out of the cells it was listed in, whose range it keeps
            if (body.inHash) {
                remove(body);
                update(body);
            }
        }
    }

    // How many cells the box overlaps (left, top included; right, bottom excluded)
    long cellsOf(int left, int top, int right, int bottom) {
        long columns = ((right - 1) >> cellShift) - (left >> cellShift) + 1L;
        long rows = ((bottom - 1) >> cellShift) - (top >> cellShift) + 1L;
        return columns * rows;
    }

    // Lists the body in the cells of its box, or moves it to them if they changed
    void update(ArcadeBody body) {
        int column0 = body.x >> cellShift;
        int row0 = body.y >> cellShift;
        int column1 = (body.x + body.width - 1) >> cellShift;
        int row1 = (body.y + body.height - 1) >> cellShift;
        if (body.inHash) {
            if (column0 == body.hashColumn0 && row0 == body.hashRow0 && column1 == body.hashColumn1
                    && row1 == body.hashRow1)
                return;
            remove(body);
        }

        body.hashColumn0 = column0;
        body.hashRow0 = row0;
        body.hashColumn1 = column1;
        body.hashRow1 = row1;
        body.inHash = true;
        for (int row = row0; row <= row1; ++row) {
            for (int column = column0; column <= column1; ++column)
                insert(slotOf(key(column, row), true), body);
        }
    }

    void remove(ArcadeBody body) {
        if (!body.inHash)
            return;

        for (int row = body.hashRow0; row <= body.hashRow1; ++row) {
            for (int column = body.hashColumn0; column <= body.hashColumn1; ++column) {
                int slot = slotOf(key(column, row), false);
                if (slot != NONE)
                    unlink(slot, body);
            }
        }
        body.inHash = false;
    }

    // The bodies whose box overlaps the box (left, top included; right, bottom excluded), each once, in the order of
    // the world: result(0) to result(count - 1), until releaseResults
    int query(int left, int top, int right, int bottom) {
        ++queryMark;
        ArcadeBody[] array = results;
        int count = 0;
        int column0 = left >> cellShift;
        int row0 = top >> cellShift;
        int column1 = (right - 1) >> cellShift;
        int row1 = (bottom - 1) >> cellShift;
        for (int row = row0; row <= row1; ++row) {
            for (int column = column0; column <= column1; ++column) {
                int slot = slotOf(key(column, row), false);
                if (slot == NONE)
                    continue;

                for (int node = heads[slot]; node != NONE; node = nodeNext[node]) {
                    ArcadeBody body = nodeBodies[node];
                    ++visits;
                    if (body.queryMark == queryMark)
                        continue;
                    body.queryMark = queryMark;
                    if (body.x < right && body.x + body.width > left && body.y < bottom && body.y + body.height > top) {
                        if (count == array.length)
                            array = Arrays.copyOf(array, array.length * 2);
                        array[count++] = body;
                    }
                }
            }
        }

        // In the order of the world, as the exhaustive search gives them
        for (int i = 1; i < count; ++i) {
            ArcadeBody body = array[i];
            int j = i - 1;
            while (j >= 0 && array[j].index > body.index) {
                array[j + 1] = array[j];
                --j;
            }
            array[j + 1] = body;
        }

        results = array;
        resultCount = count;
        return count;
    }

    // Whether a body but the excluded one, whose categories have a bit of the mask, overlaps the box (left, top
    // included; right, bottom excluded): stops at the first, no order and no results kept
    boolean any(int left, int top, int right, int bottom, int mask, ArcadeBody exclude) {
        int column0 = left >> cellShift;
        int row0 = top >> cellShift;
        int column1 = (right - 1) >> cellShift;
        int row1 = (bottom - 1) >> cellShift;
        for (int row = row0; row <= row1; ++row) {
            for (int column = column0; column <= column1; ++column) {
                int slot = slotOf(key(column, row), false);
                if (slot == NONE)
                    continue;

                for (int node = heads[slot]; node != NONE; node = nodeNext[node]) {
                    ArcadeBody body = nodeBodies[node];
                    ++visits;
                    if (body != exclude && (body.categories & mask) != 0 && body.x < right
                            && body.x + body.width > left && body.y < bottom && body.y + body.height > top)
                        return true;
                }
            }
        }
        return false;
    }

    ArcadeBody result(int i) {
        return results[i];
    }

    // Forgets the bodies of the last query (a body removed from the world is not kept alive by it)
    void releaseResults() {
        Arrays.fill(results, 0, resultCount, null);
        resultCount = 0;
    }

    // Number of cells in the table (empty ones included), for the tests
    int cells() {
        return usedCount;
    }

    long visits() {
        return visits;
    }

    private static long key(int column, int row) {
        return ((long) column << 32) | (row & 0xffffffffL);
    }

    private static int hash(long key) {
        long h = key * 0x9E3779B97F4A7C15L;
        return (int) (h ^ (h >>> 32));
    }

    // Slot of the cell, created if asked (NONE when absent and not created)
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

    // Rebuilds the table without its empty cells, twice as large if it stays more than half full; the old arrays become
    // the spare ones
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

    private void insert(int slot, ArcadeBody body) {
        int node = freeNode;
        if (node != NONE) {
            freeNode = nodeNext[node];
        } else {
            if (nodeCount == nodeBodies.length) {
                nodeBodies = Arrays.copyOf(nodeBodies, nodeCount * 2);
                nodeNext = Arrays.copyOf(nodeNext, nodeCount * 2);
            }
            node = nodeCount++;
        }

        nodeBodies[node] = body;
        nodeNext[node] = heads[slot];
        heads[slot] = node;
    }

    private void unlink(int slot, ArcadeBody body) {
        int previous = NONE;
        for (int node = heads[slot]; node != NONE; node = nodeNext[node]) {
            if (nodeBodies[node] != body) {
                previous = node;
                continue;
            }

            if (previous == NONE)
                heads[slot] = nodeNext[node];
            else
                nodeNext[previous] = nodeNext[node];
            nodeBodies[node] = null;
            nodeNext[node] = freeNode;
            freeNode = node;
            return;
        }
    }
}
