package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.*;

class SVGGradientRowsTest {
    private final SVGGeometryBuilder builder = new SVGGeometryBuilder();

    // A geometry of count rectangles, each filled with its own gradient row
    private SVGGeometry geometry(int count) {
        StringBuilder body = new StringBuilder("<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>");
        for (int i = 0; i < count; ++i)
            body.append("<rect x='").append(i * 20).append("' width='").append(10 + i).append("' height='10' ")
                    .append("fill='url(#g)'/>");
        SVGGeometry geometry = builder.build(SVGTestAccess.readBody(body.toString()), 0, "test");
        assertEquals(count, geometry.gradientCount());
        return geometry;
    }

    @Test
    void allocatesAndCopiesTheRows() {
        SVGGradientRows rows = new SVGGradientRows();
        assertNull(rows.allocate(geometry(0), "none"));
        assertEquals(0, rows.capacity());

        SVGGeometry geometry = geometry(3);
        int[] allocated = rows.allocate(geometry, "test");
        assertArrayEquals(new int[]{0, 1, 2}, allocated);
        assertEquals(3, rows.rowCount());
        assertEquals(16, rows.capacity());
        assertEquals(16 * SVGGradientRows.ROW_BYTES, rows.bytes());
        assertEquals(0, rows.dirtyRunStart(0));
        assertEquals(3, rows.dirtyRunEnd(0));
        assertEquals(-1, rows.dirtyRunStart(3));
        for (int i = 0; i < SVGGradientMath.PARAM_FLOATS; ++i)
            assertEquals(geometry.gradientParams()[2 * SVGGradientMath.PARAM_FLOATS + i],
                    rows.params()[2 * SVGGradientMath.PARAM_FLOATS + i]);
        assertEquals(geometry.gradientRamps()[SVGGradientMath.RAMP_BYTES + 5],
                rows.ramps()[SVGGradientMath.RAMP_BYTES + 5]);

        rows.clearDirty();
        assertEquals(-1, rows.dirtyRunStart(0));
        assertArrayEquals(new int[]{3, 4}, rows.allocate(geometry(2), "test"));
        assertEquals(3, rows.dirtyRunStart(0));
        assertEquals(5, rows.dirtyRunEnd(3));
    }

    // Two rows far apart changed in one frame: two runs of one row, never the rows between them
    @Test
    void rowsFarApartAreSentAsSeparateRuns() {
        SVGGradientRows rows = new SVGGradientRows();
        int[] low = rows.allocate(geometry(1), "test");
        rows.allocate(geometry(40), "test");
        int[] high = rows.allocate(geometry(1), "test");
        rows.release(low);
        rows.release(high);
        rows.beginFrame();
        rows.clearDirty();

        rows.allocate(geometry(1), "test");
        rows.allocate(geometry(1), "test");
        assertEquals(0, rows.dirtyRunStart(0));
        assertEquals(1, rows.dirtyRunEnd(0));
        assertEquals(41, rows.dirtyRunStart(1));
        assertEquals(42, rows.dirtyRunEnd(41));
        assertEquals(-1, rows.dirtyRunStart(42));
    }

    @Test
    void rowsGivenBackAreFreeOnlyFromTheNextFrame() {
        SVGGradientRows rows = new SVGGradientRows();
        int[] first = rows.allocate(geometry(2), "test");
        rows.release(first);
        assertEquals(0, rows.rowCount());
        // The same frame: new rows, never the ones just given back
        assertArrayEquals(new int[]{2, 3}, rows.allocate(geometry(2), "test"));
        rows.beginFrame();
        int[] reused = rows.allocate(geometry(3), "test");
        assertEquals(3, reused.length);
        assertTrue(reused[0] <= 1 && reused[1] <= 1 && reused[0] != reused[1]);
        assertEquals(4, reused[2]);
        assertEquals(5, rows.rowCount());
        rows.release(null);
        assertEquals(5, rows.rowCount());
    }

    @Test
    void growsByDoublingAndKeepsTheContent() {
        SVGGradientRows rows = new SVGGradientRows();
        SVGGeometry first = geometry(10);
        rows.allocate(first, "test");
        int version = rows.version();
        byte kept = rows.ramps()[9 * SVGGradientMath.RAMP_BYTES + 1];
        rows.allocate(geometry(10), "test");
        assertEquals(32, rows.capacity());
        assertTrue(rows.version() > version);
        assertEquals(kept, rows.ramps()[9 * SVGGradientMath.RAMP_BYTES + 1]);
        assertEquals(32 * SVGGradientMath.RAMP_BYTES, rows.ramps().length);

        rows.allocate(geometry(40), "test");
        assertEquals(64, rows.capacity());
    }

    @Test
    void fullTableGivesNullWithOneWarning() {
        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            SVGGradientRows rows = new SVGGradientRows();
            rows.setMaxRows(20);
            assertEquals(20, rows.maxRows());
            assertNotNull(rows.allocate(geometry(15), "a.svg"));
            assertEquals(16, rows.capacity());
            // All or nothing: 6 more rows don't fit in 20
            assertNull(rows.allocate(geometry(6), "b.svg"));
            assertEquals(15, rows.rowCount());
            assertNull(rows.allocate(geometry(6), "c.svg"));
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).message().contains("b.svg"));
            // What still fits is given, up to the limit
            assertNotNull(rows.allocate(geometry(5), "d.svg"));
            assertEquals(20, rows.capacity());
        } finally {
            Logger.RemoveListener(listener);
        }
        assertThrows(IllegalArgumentException.class, () -> new SVGGradientRows().setMaxRows(0));
        SVGGradientRows capped = new SVGGradientRows();
        capped.setMaxRows(1 << 20);
        assertEquals(SVGGradientRows.MAX_ROWS, capped.maxRows());
    }

    // ---- Rows of its own of a renderer (animated gradients) ----

    @Test
    void rowsOfItsOwnAreCountedWrittenByTheirOwnerAndGivenBack() {
        SVGGradientRows rows = new SVGGradientRows();
        assertNotNull(rows.allocate(geometry(2), "a.svg"));
        Object owner = new Object();
        assertNull(rows.allocateOwn(owner, 0, "a.svg"));
        SVGGradientRows.Owned own = rows.allocateOwn(owner, 3, "a.svg");
        assertEquals(3, own.count());
        assertEquals(2, own.row(0));
        assertEquals(4, own.row(2));
        assertEquals(5, rows.rowCount());
        assertEquals(3, rows.ownedRowCount());
        // Their content is written by their owner: sent once marked
        rows.clearDirty();
        assertEquals(-1, rows.dirtyRunStart(0));
        rows.markDirty(own.row(1));
        assertEquals(3, rows.dirtyRunStart(0));
        assertEquals(4, rows.dirtyRunEnd(3));

        // Given back once, free from the next frame only
        rows.releaseOwn(own);
        rows.releaseOwn(own);
        rows.releaseOwn(null);
        assertEquals(2, rows.rowCount());
        assertEquals(0, rows.ownedRowCount());
        assertEquals(5, rows.allocateOwn(owner, 1, "a.svg").row(0));
        rows.beginFrame();
        int reused = rows.allocateOwn(owner, 1, "a.svg").row(0);
        assertTrue(reused >= 2 && reused <= 4, "row " + reused);
    }

    // A renderer forgotten without being unloaded: its rows come back once it is collected
    @Test
    void rowsOfACollectedOwnerAreGivenBack() throws InterruptedException {
        SVGGradientRows rows = new SVGGradientRows();
        Object kept = new Object();
        rows.allocateOwn(kept, 2, "kept.svg");
        rows.allocateOwn(new Object(), 3, "forgotten.svg");
        assertEquals(5, rows.rowCount());
        for (int attempt = 0; attempt < 100 && rows.rowCount() != 2; ++attempt) {
            System.gc();
            Thread.sleep(20);
            rows.beginFrame();
        }
        assertEquals(2, rows.rowCount());
        assertEquals(2, rows.ownedRowCount());
        // The owner still there keeps its rows
        assertNotNull(kept);
    }

    @Test
    void aFullTableGivesNoRowOfItsOwn() {
        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            SVGGradientRows rows = new SVGGradientRows();
            rows.setMaxRows(16);
            assertNotNull(rows.allocate(geometry(15), "a.svg"));
            Object owner = new Object();
            // All or nothing
            assertNull(rows.allocateOwn(owner, 2, "b.svg"));
            assertNull(rows.allocateOwn(owner, 2, "b.svg"));
            assertEquals(15, rows.rowCount());
            assertEquals(1, warnings.size());
            assertTrue(warnings.get(0).message().contains("b.svg"));
            assertNotNull(rows.allocateOwn(owner, 1, "b.svg"));
            assertEquals(16, rows.rowCount());
        } finally {
            Logger.RemoveListener(listener);
        }
    }

    @Test
    void rowsBecomingFreeChangeTheFreedVersionSoThatARefusedOwnerAsksAgain() {
        List<LogEntry> warnings = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.WARNING)
                warnings.add(entry);
        };
        Logger.AddListener(listener);
        try {
            SVGGradientRows rows = new SVGGradientRows();
            rows.setMaxRows(16);
            int[] level = rows.allocate(geometry(15), "a.svg");
            Object owner = new Object();
            assertNull(rows.allocateOwn(owner, 2, "b.svg"));
            int refusedAt = rows.freedVersion();
            // A frame with nothing given back: no reason to ask again
            rows.beginFrame();
            assertEquals(refusedAt, rows.freedVersion());
            // The level dropped: its rows free from the next frame, then the owner gets its own
            rows.release(level);
            assertEquals(refusedAt, rows.freedVersion());
            rows.beginFrame();
            assertNotEquals(refusedAt, rows.freedVersion());
            assertNotNull(rows.allocateOwn(owner, 2, "b.svg"));
            assertEquals(1, warnings.size());
        } finally {
            Logger.RemoveListener(listener);
        }
    }
}
