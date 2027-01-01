package io.github.mightycode.mightylib.graphics.internal;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// The ring of pairs of time stamps on a fake source: results read in order, never waited for
class GpuFrameTimerTest {
    // Queries whose result the test makes available
    private static final class FakeQueries implements GpuFrameTimer.IQueries {
        private int nextId = 1;
        final List<Integer> alive = new ArrayList<>();
        final List<Integer> stamped = new ArrayList<>();
        final Map<Integer, Long> results = new HashMap<>();

        @Override
        public int create() {
            alive.add(nextId);
            return nextId++;
        }

        @Override
        public void delete(int query) {
            assertTrue(alive.remove(Integer.valueOf(query)), "deleted once");
        }

        @Override
        public void stamp(int query) {
            stamped.add(query);
            results.remove(query);
        }

        @Override
        public boolean available(int query) {
            return results.containsKey(query);
        }

        @Override
        public long resultNanos(int query) {
            return results.get(query);
        }

        // The GPU finished the frame measured the n-th, from 0
        void finish(int frame, long start, long end) {
            results.put(stamped.get(2 * frame), start);
            results.put(stamped.get(2 * frame + 1), end);
        }
    }

    private final FakeQueries queries = new FakeQueries();
    private final GpuFrameTimer timer = new GpuFrameTimer(queries);

    private void frame() {
        timer.begin();
        timer.end();
    }

    @Test
    void theTimeIsTheDifferenceOfTheTwoStamps() {
        assertTrue(queries.alive.isEmpty(), "queries made at the first begin");
        timer.poll();
        frame();
        assertEquals(2 * GpuFrameTimer.RING, queries.alive.size());
        timer.poll();
        assertEquals(-1, timer.lastNanos(), "not finished: never waited for");

        queries.finish(0, 1_000, 3_500);
        timer.poll();
        assertEquals(2_500, timer.lastNanos());
    }

    @Test
    void theResultsAreReadInOrder() {
        frame();
        frame();
        queries.finish(1, 100, 170);
        timer.poll();
        assertEquals(-1, timer.lastNanos(), "the first frame is not finished");
        queries.finish(0, 10, 40);
        timer.poll();
        assertEquals(70, timer.lastNanos(), "the latest finished");
    }

    @Test
    void aFullRingSkipsTheFrame() {
        for (int i = 0; i < GpuFrameTimer.RING; ++i)
            frame();
        int stamps = queries.stamped.size();
        frame();
        assertEquals(stamps, queries.stamped.size(), "the GPU is a whole ring behind");

        queries.finish(0, 0, 30);
        frame();
        assertEquals(stamps + 2, queries.stamped.size());
        assertEquals(queries.stamped.get(0), queries.stamped.get(stamps), "the query of the oldest used again");
        assertEquals(30, timer.lastNanos());
    }

    @Test
    void aFrameThatThrewIsForgotten() {
        timer.begin();
        timer.begin();
        timer.end();
        assertEquals(List.of(queries.stamped.get(0), queries.stamped.get(0)), queries.stamped.subList(0, 2));
        queries.results.put(queries.stamped.get(0), 5L);
        queries.results.put(queries.stamped.get(2), 9L);
        timer.poll();
        assertEquals(4, timer.lastNanos());
    }

    @Test
    void nothingAfterTheRelease() {
        new GpuFrameTimer(queries).release();
        assertTrue(queries.alive.isEmpty());

        timer.begin();
        timer.release();
        assertTrue(queries.alive.isEmpty());
        int stamps = queries.stamped.size();
        timer.end();
        frame();
        timer.poll();
        timer.release();
        assertEquals(stamps, queries.stamped.size());
        assertTrue(queries.alive.isEmpty());
    }
}
