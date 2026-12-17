package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import java.util.Arrays;

/*
 * The ranges of the shared geometry of one batch format, without GL: which vertices and which indices of its two shared
 * buffers (SharedGeometryBuffers) each range holds. A range is a handle (an int, reused once free): its first vertex
 * and vertex count, its first index and index count. Each space keeps its free runs sorted, neighbors merged, and
 * gives the first one that fits; when none fits its capacity doubles (version() changes: the buffers on the GPU are
 * made again at the new capacity, their content copied). A range given back is free only FRAMES_BEFORE_REUSE frames
 * later (the frames the GPU may still draw with it), collected at the next allocation. Never compacted. Once the arrays
 * are large enough, allocate and release allocate nothing. Main thread only.
 */
public final class SharedGeometryRanges {
    // FramesInFlight.MAX_FRAMES (2) frames the GPU may not have drawn yet, and the current one
    public static final int FRAMES_BEFORE_REUSE = 3;
    // The most vertices or indices of a space: its bytes stay far below what a long holds, its offsets in an int
    public static final int MAX_CAPACITY = 1 << 28;
    static final int FIRST_VERTICES = 4096;
    static final int FIRST_INDICES = 8192;

    private final Space vertices;
    private final Space indices;

    // The handles: their range, and whether each is held (else free or waiting to be reused)
    private int[] firstVertices = new int[16];
    private int[] vertexCounts = new int[16];
    private int[] firstIndices = new int[16];
    private int[] indexCounts = new int[16];
    private boolean[] held = new boolean[16];
    private int handleCount;
    private int[] freeHandles = new int[16];
    private int freeHandleCount;

    // The ranges given back and the frame of each, in that order (frames never go down)
    private int[] pending = new int[16];
    private long[] pendingFrames = new long[16];
    private int pendingStart;
    private int pendingEnd;

    private int heldRanges;
    private int version;

    public SharedGeometryRanges() {
        this(FIRST_VERTICES, FIRST_INDICES);
    }

    // Small capacities for the tests
    SharedGeometryRanges(int vertexCapacity, int indexCapacity) {
        vertices = new Space(vertexCapacity);
        indices = new Space(indexCapacity);
    }

    /*
     * A range of vertexCount vertices and indexCount indices (both at least 1) during the frame frame: its handle. The
     * capacity grows when needed (version changes).
     * IllegalArgumentException beyond MAX_CAPACITY
     */
    public int allocate(int vertexCount, int indexCount, long frame) {
        if (vertexCount < 1 || indexCount < 1)
            throw new IllegalArgumentException("A shared range of " + vertexCount + " vertices and " + indexCount
                    + " indices (at least one each)");
        if (vertexCount > MAX_CAPACITY || indexCount > MAX_CAPACITY)
            throw new IllegalArgumentException("A shared range of " + vertexCount + " vertices and " + indexCount
                    + " indices: at most " + MAX_CAPACITY + " each");
        collect(frame);

        int vertexCapacity = vertices.capacity;
        int indexCapacity = indices.capacity;
        int firstVertex = vertices.take(vertexCount);
        int firstIndex;
        try {
            firstIndex = indices.take(indexCount);
        } catch (IllegalArgumentException e) {
            // The indices are full: the vertices taken are given back
            vertices.give(firstVertex, vertexCount);
            throw e;
        }
        if (vertices.capacity != vertexCapacity || indices.capacity != indexCapacity)
            ++version;

        int handle;
        if (freeHandleCount > 0) {
            handle = freeHandles[--freeHandleCount];
        } else {
            if (handleCount == held.length)
                growHandles();
            handle = handleCount++;
        }
        firstVertices[handle] = firstVertex;
        vertexCounts[handle] = vertexCount;
        firstIndices[handle] = firstIndex;
        indexCounts[handle] = indexCount;
        held[handle] = true;
        ++heldRanges;
        return handle;
    }

    // The range is no longer drawn after the frame frame: free FRAMES_BEFORE_REUSE frames later
    public void release(int handle, long frame) {
        checkHeld(handle);
        held[handle] = false;
        --heldRanges;
        if (pendingEnd == pending.length) {
            if (pendingStart > 0) {
                System.arraycopy(pending, pendingStart, pending, 0, pendingEnd - pendingStart);
                System.arraycopy(pendingFrames, pendingStart, pendingFrames, 0, pendingEnd - pendingStart);
                pendingEnd -= pendingStart;
                pendingStart = 0;
            } else {
                pending = Arrays.copyOf(pending, pending.length * 2);
                pendingFrames = Arrays.copyOf(pendingFrames, pendingFrames.length * 2);
            }
        }
        pending[pendingEnd] = handle;
        pendingFrames[pendingEnd++] = frame;
    }

    // The ranges given back FRAMES_BEFORE_REUSE frames before frame (or earlier) are free
    public void collect(long frame) {
        while (pendingStart < pendingEnd && pendingFrames[pendingStart] + FRAMES_BEFORE_REUSE <= frame) {
            int handle = pending[pendingStart++];
            vertices.give(firstVertices[handle], vertexCounts[handle]);
            indices.give(firstIndices[handle], indexCounts[handle]);
            if (freeHandleCount == freeHandles.length)
                freeHandles = Arrays.copyOf(freeHandles, freeHandles.length * 2);
            freeHandles[freeHandleCount++] = handle;
        }
        if (pendingStart == pendingEnd)
            pendingStart = pendingEnd = 0;
    }

    public int firstVertex(int handle) {
        checkHeld(handle);
        return firstVertices[handle];
    }

    public int vertexCount(int handle) {
        checkHeld(handle);
        return vertexCounts[handle];
    }

    public int firstIndex(int handle) {
        checkHeld(handle);
        return firstIndices[handle];
    }

    public int indexCount(int handle) {
        checkHeld(handle);
        return indexCounts[handle];
    }

    public boolean isHeld(int handle) {
        return handle >= 0 && handle < handleCount && held[handle];
    }

    // Ranges held (those waiting to be reused excluded)
    public int rangeCount() {
        return heldRanges;
    }

    public int vertexCapacity() {
        return vertices.capacity;
    }

    public int indexCapacity() {
        return indices.capacity;
    }

    // Vertices and indices not free: held, or waiting to be reused
    public int usedVertices() {
        return vertices.capacity - vertices.free;
    }

    public int usedIndices() {
        return indices.capacity - indices.free;
    }

    // Changes when a capacity changes
    public int version() {
        return version;
    }

    private void checkHeld(int handle) {
        if (!isHeld(handle))
            throw new IllegalArgumentException("Shared range " + handle + " is not held (given back, or never)");
    }

    private void growHandles() {
        int size = held.length * 2;
        firstVertices = Arrays.copyOf(firstVertices, size);
        vertexCounts = Arrays.copyOf(vertexCounts, size);
        firstIndices = Arrays.copyOf(firstIndices, size);
        indexCounts = Arrays.copyOf(indexCounts, size);
        held = Arrays.copyOf(held, size);
    }

    // The free runs of one space (vertices or indices), sorted by start, never touching each other
    private static final class Space {
        private int capacity;
        private int free;
        private int[] starts = new int[16];
        private int[] lengths = new int[16];
        private int runs;

        Space(int capacity) {
            this.capacity = capacity;
            free = capacity;
            starts[0] = 0;
            lengths[0] = capacity;
            runs = 1;
        }

        // The first free run that fits: its start, the capacity doubled until one fits
        int take(int count) {
            for (int run = 0; run < runs; ++run) {
                if (lengths[run] >= count) {
                    int start = starts[run];
                    if (lengths[run] == count) {
                        remove(run);
                    } else {
                        starts[run] += count;
                        lengths[run] -= count;
                    }
                    free -= count;
                    return start;
                }
            }

            // The run that ends the space grows with it, or a new run starts at the old end
            int tail = runs > 0 && starts[runs - 1] + lengths[runs - 1] == capacity ? lengths[runs - 1] : 0;
            long grown = capacity;
            while (grown - capacity + tail < count)
                grown *= 2;
            if (grown > MAX_CAPACITY)
                throw new IllegalArgumentException("The shared geometry is full: " + count + " more beyond "
                        + MAX_CAPACITY);
            int added = (int) grown - capacity;
            give(capacity, added);
            capacity = (int) grown;
            return take(count);
        }

        // A run given back: merged with its neighbors
        void give(int start, int count) {
            int at = insertionPoint(start);
            boolean mergesBefore = at > 0 && starts[at - 1] + lengths[at - 1] == start;
            boolean mergesAfter = at < runs && start + count == starts[at];
            if (mergesBefore && mergesAfter) {
                lengths[at - 1] += count + lengths[at];
                remove(at);
            } else if (mergesBefore) {
                lengths[at - 1] += count;
            } else if (mergesAfter) {
                starts[at] = start;
                lengths[at] += count;
            } else {
                if (runs == starts.length) {
                    starts = Arrays.copyOf(starts, runs * 2);
                    lengths = Arrays.copyOf(lengths, runs * 2);
                }
                System.arraycopy(starts, at, starts, at + 1, runs - at);
                System.arraycopy(lengths, at, lengths, at + 1, runs - at);
                starts[at] = start;
                lengths[at] = count;
                ++runs;
            }
            free += count;
        }

        // The first run that starts after start
        private int insertionPoint(int start) {
            int low = 0, high = runs;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (starts[middle] < start)
                    low = middle + 1;
                else
                    high = middle;
            }
            return low;
        }

        private void remove(int run) {
            System.arraycopy(starts, run + 1, starts, run, runs - run - 1);
            System.arraycopy(lengths, run + 1, lengths, run, runs - run - 1);
            --runs;
        }
    }
}
