package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAtlasPacker.FRAMES_BEFORE_REUSE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGAtlasPacker.MARGIN;
import static org.junit.jupiter.api.Assertions.*;

class SVGAtlasPackerTest {

    @Test
    void placedInsideTheMarginOnARoundedShelf() {
        SVGAtlasPacker packer = new SVGAtlasPacker(256);
        SVGAtlasPacker.Region first = packer.allocate(10, 10, 0);
        assertEquals(0, first.page());
        assertEquals(MARGIN, first.x());
        assertEquals(MARGIN, first.y());
        // Same shelf height (16): next to it, a margin each
        SVGAtlasPacker.Region second = packer.allocate(12, 14, 0);
        assertEquals(10 + 3 * MARGIN, second.x());
        assertEquals(MARGIN, second.y());
        // Taller: a new shelf under the first
        SVGAtlasPacker.Region third = packer.allocate(20, 20, 0);
        assertEquals(16 + MARGIN, third.y());
        assertEquals(MARGIN, third.x());
        assertEquals(16, SVGAtlasPacker.ShelfHeight(14));
        assertEquals(32, SVGAtlasPacker.ShelfHeight(15));
        assertEquals(3, packer.regionCount());
        assertEquals(1, packer.pageCount());
        assertEquals(48L * 256, packer.usedTexels(0));
    }

    @Test
    void noOverlapOnARandomDraw() {
        Random random = new Random(42);
        SVGAtlasPacker packer = new SVGAtlasPacker(512);
        List<SVGAtlasPacker.Region> held = new ArrayList<>();
        for (long frame = 0; frame < 400; ++frame) {
            for (int i = 0; i < 6; ++i)
                held.add(packer.allocate(1 + random.nextInt(120), 1 + random.nextInt(120), frame));
            for (int i = 0; i < 4 && !held.isEmpty(); ++i)
                packer.release(held.remove(random.nextInt(held.size())), frame);
            if (frame % 50 == 0)
                assertNoOverlap(packer, held);
        }
        assertNoOverlap(packer, held);
    }

    // Regions with their margins never overlap and stay inside their page
    private static void assertNoOverlap(SVGAtlasPacker packer, List<SVGAtlasPacker.Region> held) {
        for (int i = 0; i < held.size(); ++i) {
            SVGAtlasPacker.Region a = held.get(i);
            assertTrue(packer.pageUsed(a.page()));
            assertTrue(a.x() >= MARGIN && a.y() >= MARGIN);
            assertTrue(a.x() + a.width() + MARGIN <= packer.pageSize());
            assertTrue(a.y() + a.height() + MARGIN <= packer.pageSize());
            for (int j = i + 1; j < held.size(); ++j) {
                SVGAtlasPacker.Region b = held.get(j);
                if (a.page() != b.page())
                    continue;
                boolean apart = a.x() + a.width() + MARGIN <= b.x() - MARGIN
                        || b.x() + b.width() + MARGIN <= a.x() - MARGIN
                        || a.y() + a.height() + MARGIN <= b.y() - MARGIN
                        || b.y() + b.height() + MARGIN <= a.y() - MARGIN;
                assertTrue(apart, a + " overlaps " + b);
            }
        }
    }

    @Test
    void spaceGivenBackIsReusedOnlyFramesLater() {
        SVGAtlasPacker packer = new SVGAtlasPacker(256);
        SVGAtlasPacker.Region first = packer.allocate(30, 10, 0);
        packer.allocate(30, 10, 0);
        packer.release(first, 5);
        // Not yet free: next to the second
        SVGAtlasPacker.Region early = packer.allocate(30, 10, 5 + FRAMES_BEFORE_REUSE - 1);
        assertNotEquals(first.x(), early.x());
        SVGAtlasPacker.Region later = packer.allocate(30, 10, 5 + FRAMES_BEFORE_REUSE);
        assertEquals(first.x(), later.x());
        assertEquals(first.y(), later.y());
        assertThrows(IllegalStateException.class, () -> packer.release(first, 9));
    }

    @Test
    void pendingRegionsUntilCollected() {
        SVGAtlasPacker packer = new SVGAtlasPacker(256);
        SVGAtlasPacker.Region first = packer.allocate(30, 10, 0);
        SVGAtlasPacker.Region second = packer.allocate(30, 10, 0);
        assertEquals(0, packer.pendingRegions());
        packer.release(first, 5);
        packer.release(second, 6);
        assertEquals(2, packer.pendingRegions());
        packer.collect(5 + FRAMES_BEFORE_REUSE);
        assertEquals(1, packer.pendingRegions(), "the second given back a frame later");
        packer.collect(6 + FRAMES_BEFORE_REUSE);
        assertEquals(0, packer.pendingRegions());
        assertEquals(0, packer.pageCount());
    }

    @Test
    void emptyShelfAndEmptyPageGivenBack() {
        SVGAtlasPacker packer = new SVGAtlasPacker(256);
        SVGAtlasPacker.Region small = packer.allocate(10, 10, 0);
        SVGAtlasPacker.Region tall = packer.allocate(10, 40, 0);
        assertEquals(16 + MARGIN, tall.y());
        packer.release(small, 0);
        packer.collect(FRAMES_BEFORE_REUSE);
        // The first shelf is gone: a new shelf of 16 takes its height again
        assertEquals(48L * 256, packer.usedTexels(0));
        SVGAtlasPacker.Region again = packer.allocate(10, 40, FRAMES_BEFORE_REUSE);
        assertEquals(tall.y(), again.y(), "on the shelf of its height");
        SVGAtlasPacker.Region taller = packer.allocate(10, 60, FRAMES_BEFORE_REUSE);
        assertEquals(16 + 48 + MARGIN, taller.y(), "a shelf of 64 does not go into the gap of 16");
        packer.release(taller, 10);
        SVGAtlasPacker.Region gap = packer.allocate(5, 5, FRAMES_BEFORE_REUSE);
        assertEquals(MARGIN, gap.y());
        for (SVGAtlasPacker.Region region : new SVGAtlasPacker.Region[]{tall, again, gap})
            packer.release(region, 10);
        packer.collect(10 + FRAMES_BEFORE_REUSE);
        assertEquals(0, packer.pageCount());
        assertFalse(packer.pageUsed(0));
        assertEquals(0, packer.regionCount());
        // The slot is reused by the next page
        assertEquals(0, packer.allocate(8, 8, 20).page());
    }

    @Test
    void fullPageOpensANewOne() {
        SVGAtlasPacker packer = new SVGAtlasPacker(64);
        // 32 + 2 margins: a shelf of 48, one per row; the page holds one
        assertEquals(0, packer.allocate(32, 32, 0).page());
        assertEquals(1, packer.allocate(32, 32, 0).page());
        // Small images still go into the room left in height on page 0
        SVGAtlasPacker.Region small = packer.allocate(4, 4, 0);
        assertEquals(0, small.page());
        assertEquals(48 + MARGIN, small.y());
        assertEquals(2, packer.pageCount());
        assertEquals(2, packer.pageSlots());
    }

    @Test
    void largeImageRefused() {
        SVGAtlasPacker packer = new SVGAtlasPacker(256);
        assertTrue(packer.fits(128, 128));
        assertFalse(packer.fits(129, 10));
        assertFalse(packer.fits(10, 129));
        assertFalse(packer.fits(0, 10));
        assertThrows(IllegalArgumentException.class, () -> packer.allocate(200, 10, 0));
        assertThrows(IllegalArgumentException.class, () -> new SVGAtlasPacker(16));
    }
}
