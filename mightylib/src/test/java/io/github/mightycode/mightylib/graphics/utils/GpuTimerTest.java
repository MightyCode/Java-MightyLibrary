package io.github.mightycode.mightylib.graphics.utils;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

// The ring of GL_TIME_ELAPSED queries on a fake source: results read without waiting, one measure at a time
@ExtendWith(BareEngineExtension.class)
class GpuTimerTest {
    private final List<LogEntry> logs = new CopyOnWriteArrayList<>();
    private final ILogListener listener = logs::add;

    @BeforeEach
    void setUp() {
        Engine.current().log().addListener(listener);
    }

    @AfterEach
    void tearDown() {
        Engine.current().log().removeListener(listener);
    }

    private long errors() {
        return logs.stream().filter(entry -> entry.level() == ELogLevel.ERROR).count();
    }

    // Queries whose result the test makes available
    private static final class FakeQueries implements GpuTimer.IQueries {
        private int nextId = 1;
        final List<Integer> alive = new ArrayList<>();
        final List<Integer> begun = new ArrayList<>();
        final Map<Integer, Long> results = new HashMap<>();
        int ends;
        Object active;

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
        public boolean begin(int query) {
            begun.add(query);
            return true;
        }

        @Override
        public void end() {
            ++ends;
        }

        @Override
        public boolean available(int query) {
            return results.containsKey(query);
        }

        @Override
        public long resultNanos(int query) {
            return results.get(query);
        }

        @Override
        public Object active() {
            return active;
        }

        @Override
        public void setActive(Object timer) {
            active = timer;
        }

        int last() {
            return begun.get(begun.size() - 1);
        }
    }

    @Test
    void noResultBeforeTheGpuFinished() {
        FakeQueries queries = new FakeQueries();
        GpuTimer timer = new GpuTimer("test", queries);
        assertTrue(queries.alive.isEmpty(), "queries made at the first begin");
        assertEquals(-1, timer.lastMillis());

        timer.begin();
        assertEquals(GpuTimer.RING, queries.alive.size());
        assertTrue(timer.isMeasuring());
        assertSame(timer, queries.active);
        timer.end();
        assertNull(queries.active);
        timer.poll();
        assertEquals(-1, timer.lastMillis(), "not available yet: never waited for");

        queries.results.put(queries.last(), 2_500_000L);
        timer.poll();
        assertEquals(2.5, timer.lastMillis(), 1e-9);
        assertEquals(2_500_000L, timer.lastNanos());
    }

    @Test
    void theLatestFinishedResultIsKept() {
        FakeQueries queries = new FakeQueries();
        GpuTimer timer = new GpuTimer("test", queries);
        timer.begin();
        timer.end();
        int first = queries.last();
        timer.begin();
        timer.end();
        int second = queries.last();
        assertNotEquals(first, second, "a new query each measure");

        // The second is not read before the first
        queries.results.put(second, 7_000_000L);
        timer.poll();
        assertEquals(-1, timer.lastMillis());
        queries.results.put(first, 3_000_000L);
        timer.poll();
        assertEquals(7.0, timer.lastMillis(), 1e-9);
    }

    @Test
    void aFullRingSkipsTheMeasure() {
        FakeQueries queries = new FakeQueries();
        GpuTimer timer = new GpuTimer("test", queries);
        for (int i = 0; i < GpuTimer.RING; ++i) {
            timer.begin();
            timer.end();
        }
        int begun = queries.begun.size();
        timer.begin();
        assertFalse(timer.isMeasuring(), "the GPU is a whole ring behind");
        timer.end();
        assertEquals(begun, queries.begun.size());
        assertEquals(GpuTimer.RING, queries.ends);
        assertEquals(1, timer.skipped());

        // The oldest finished: its query is used again
        queries.results.put(queries.begun.get(0), 1_000_000L);
        timer.begin();
        assertTrue(timer.isMeasuring());
        assertEquals(queries.begun.get(0), queries.last());
        timer.end();
        assertEquals(1.0, timer.lastMillis(), 1e-9);
    }

    @Test
    void oneMeasureAtATime() {
        FakeQueries queries = new FakeQueries();
        GpuTimer outer = new GpuTimer("outer", queries);
        GpuTimer inner = new GpuTimer("inner", queries);
        outer.begin();
        inner.begin();
        assertFalse(inner.isMeasuring(), "nested GL_TIME_ELAPSED refused");
        assertEquals(1, errors());
        inner.end();
        assertSame(outer, queries.active, "the outer measure goes on");
        assertEquals(0, queries.ends);

        outer.begin();
        assertEquals(2, errors(), "began again before its end");
        outer.end();
        assertEquals(1, queries.ends);
        inner.begin();
        assertTrue(inner.isMeasuring());
        inner.end();
    }

    @Test
    void releaseDeletesTheQueries() {
        FakeQueries queries = new FakeQueries();
        GpuTimer timer = new GpuTimer("test", queries);
        timer.release();
        assertTrue(queries.alive.isEmpty());

        GpuTimer used = new GpuTimer("used", queries);
        used.begin();
        used.release();
        assertEquals(1, queries.ends, "the measure running is ended");
        assertNull(queries.active);
        assertTrue(queries.alive.isEmpty());
        used.release();
        assertThrows(IllegalStateException.class, used::begin);
        used.end();
        used.poll();
    }
}
