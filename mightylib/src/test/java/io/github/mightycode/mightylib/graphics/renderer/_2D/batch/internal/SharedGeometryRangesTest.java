package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

class SharedGeometryRangesTest {
    private static final int REUSE = SharedGeometryRanges.FRAMES_BEFORE_REUSE;

    @Test
    void rangesFollowEachOther() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(100, 200);
        int a = ranges.allocate(10, 30, 0);
        int b = ranges.allocate(20, 60, 0);
        assertEquals(0, ranges.firstVertex(a));
        assertEquals(10, ranges.vertexCount(a));
        assertEquals(0, ranges.firstIndex(a));
        assertEquals(30, ranges.indexCount(a));
        assertEquals(10, ranges.firstVertex(b));
        assertEquals(30, ranges.firstIndex(b));
        assertEquals(2, ranges.rangeCount());
        assertEquals(30, ranges.usedVertices());
        assertEquals(90, ranges.usedIndices());
        assertEquals(100, ranges.vertexCapacity());
        assertEquals(200, ranges.indexCapacity());
    }

    @Test
    void releasedRangeReusedOnlyAfterTheFramesInFlight() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(100, 100);
        int a = ranges.allocate(10, 10, 0);
        ranges.allocate(10, 10, 0);
        ranges.release(a, 5);
        assertFalse(ranges.isHeld(a));
        assertEquals(1, ranges.rangeCount());
        // Still read by the frames in flight: the space after the second range
        int c = ranges.allocate(10, 10, 5 + REUSE - 1);
        assertEquals(20, ranges.firstVertex(c));
        assertEquals(30, ranges.usedVertices());
        int d = ranges.allocate(10, 10, 5 + REUSE);
        assertEquals(0, ranges.firstVertex(d));
        assertEquals(0, ranges.firstIndex(d));
    }

    @Test
    void neighborsMerged() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(30, 30);
        int a = ranges.allocate(10, 10, 0);
        int b = ranges.allocate(10, 10, 0);
        int c = ranges.allocate(10, 10, 0);
        ranges.release(a, 0);
        ranges.release(c, 0);
        ranges.release(b, 0);
        ranges.collect(REUSE);
        assertEquals(0, ranges.usedVertices());
        // The three runs merged: one range of the whole capacity fits without growing
        int whole = ranges.allocate(30, 30, REUSE);
        assertEquals(0, ranges.firstVertex(whole));
        assertEquals(30, ranges.vertexCapacity());
        assertEquals(30, ranges.indexCapacity());
    }

    @Test
    void capacityDoublesWhenNothingFits() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(16, 16);
        ranges.allocate(10, 4, 0);
        int big = ranges.allocate(30, 4, 0);
        // 16 -> 32 leaves 22 free at the end, too few: 64
        assertEquals(64, ranges.vertexCapacity());
        assertEquals(16, ranges.indexCapacity());
        assertEquals(10, ranges.firstVertex(big));
        // The free run at the end grows with the space
        int next = ranges.allocate(24, 4, 0);
        assertEquals(40, ranges.firstVertex(next));
        assertEquals(64, ranges.vertexCapacity());
        assertThrows(IllegalArgumentException.class,
                () -> ranges.allocate(SharedGeometryRanges.MAX_CAPACITY + 1, 1, 0));
    }

    @Test
    void misusesRefused() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(16, 16);
        assertThrows(IllegalArgumentException.class, () -> ranges.allocate(0, 3, 0));
        assertThrows(IllegalArgumentException.class, () -> ranges.allocate(3, 0, 0));
        int a = ranges.allocate(3, 3, 0);
        ranges.release(a, 0);
        assertThrows(IllegalArgumentException.class, () -> ranges.release(a, 0));
        assertThrows(IllegalArgumentException.class, () -> ranges.firstVertex(a));
        assertThrows(IllegalArgumentException.class, () -> ranges.release(42, 0));
    }

    @Test
    void stableCyclesAllocateNothing() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(1024, 1024);
        int[] held = new int[8];
        long[] frame = {0};
        double bytes = Allocations.bytesPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                int slot = i % held.length;
                if (i >= held.length)
                    ranges.release(held[slot], frame[0]);
                held[slot] = ranges.allocate(16 + slot, 32 + slot, frame[0]);
                ++frame[0];
            }
            for (int slot = 0; slot < Math.min(count, held.length); ++slot)
                ranges.release(held[slot], frame[0]);
            frame[0] += REUSE;
            ranges.collect(frame[0]);
        }, 2000);
        assertTrue(bytes < 1, bytes + " bytes per allocation");
        assertEquals(0, ranges.usedVertices());
    }

    @Test
    void randomRangesNeverOverlap() {
        Random random = new Random(7);
        SharedGeometryRanges ranges = new SharedGeometryRanges(64, 64);
        List<Integer> held = new ArrayList<>();
        // Vertices and indices of the ranges that may still be drawn (held, or released less than REUSE frames ago)
        List<int[]> live = new ArrayList<>();
        for (int frame = 0; frame < 3000; ++frame) {
            final int now = frame;
            live.removeIf(range -> range[4] >= 0 && range[4] + REUSE <= now);
            if (held.isEmpty() || random.nextInt(3) > 0) {
                int handle = ranges.allocate(1 + random.nextInt(40), 1 + random.nextInt(90), frame);
                int[] range = {ranges.firstVertex(handle), ranges.vertexCount(handle), ranges.firstIndex(handle),
                        ranges.indexCount(handle), -1, handle};
                for (int[] other : live) {
                    assertFalse(range[0] < other[0] + other[1] && other[0] < range[0] + range[1],
                            "vertices overlap at frame " + frame);
                    assertFalse(range[2] < other[2] + other[3] && other[2] < range[2] + range[3],
                            "indices overlap at frame " + frame);
                }
                assertTrue(range[0] + range[1] <= ranges.vertexCapacity());
                assertTrue(range[2] + range[3] <= ranges.indexCapacity());
                live.add(range);
                held.add(handle);
            } else {
                int handle = held.remove(random.nextInt(held.size()));
                ranges.release(handle, frame);
                for (int[] range : live) {
                    if (range[5] == handle && range[4] < 0)
                        range[4] = frame;
                }
            }
        }
        // Not all released: what is used is at least what is held
        int heldVertices = 0;
        for (int handle : held)
            heldVertices += ranges.vertexCount(handle);
        assertTrue(ranges.usedVertices() >= heldVertices);
    }

    // Indices full: the vertices taken for the range are given back
    @Test
    void indicesFullGiveTheVerticesBack() {
        SharedGeometryRanges ranges = new SharedGeometryRanges(16, 16);
        ranges.allocate(1, SharedGeometryRanges.MAX_CAPACITY, 0);
        assertThrows(IllegalArgumentException.class, () -> ranges.allocate(8, 1, 0));
        assertEquals(1, ranges.usedVertices());
        assertEquals(1, ranges.rangeCount());
    }
}
