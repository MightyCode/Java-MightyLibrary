package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.CutoutShapes;
import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

// The pixels a zone draws into the cutout image: the zone itself, its edge dithered inward
class CutoutRunsTest {
    // Pixel (x, y) -> times drawn
    private static Map<Long, Integer> emit(CutoutZone2D zone, int left, int top, int width, int height, int edge) {
        Map<Long, Integer> pixels = new HashMap<>();
        new CutoutRuns().emit(zone, left, top, width, height, edge, (x, y, w, h) -> {
            assertTrue(w > 0 && h > 0);
            for (int py = y; py < y + h; ++py) {
                for (int px = x; px < x + w; ++px)
                    pixels.merge(key(px, py), 1, Integer::sum);
            }
        });
        for (int count : pixels.values())
            assertEquals(1, count, "each pixel drawn once");
        return pixels;
    }

    private static long key(int x, int y) {
        return ((long) x << 32) ^ (y & 0xFFFFFFFFL);
    }

    @Test
    void withoutEdgeThePixelsOfTheZone() {
        for (int radius = 1; radius < 30; radius += 3) {
            CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(radius)).setPosition(-7, 13);
            Map<Long, Integer> pixels = emit(zone, -200, -200, 400, 400, 0);
            int expected = 0;
            for (int y = -60; y < 60; ++y) {
                for (int x = -60; x < 60; ++x) {
                    assertEquals(zone.contains(x, y), pixels.containsKey(key(x, y)), "pixel " + x + ", " + y);
                    if (zone.contains(x, y))
                        ++expected;
                }
            }
            assertEquals(expected, pixels.size());
        }
    }

    @Test
    void rectangleOfTheViewCutsTheZone() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(20)).setPosition(0, 0);
        Map<Long, Integer> pixels = emit(zone, -5, -30, 40, 22, 3);
        for (int y = -40; y < 40; ++y) {
            for (int x = -40; x < 40; ++x) {
                boolean inView = x >= -5 && x < 35 && y >= -30 && y < -8;
                assertEquals(inView && CutoutRuns.cuts(zone, x, y, 3), pixels.containsKey(key(x, y)),
                        "pixel " + x + ", " + y);
            }
        }
    }

    @Test
    void edgeKeepsTheCoreAndStaysInTheZone() {
        int edge = 4;
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(24)).setPosition(3, 5);
        Map<Long, Integer> pixels = emit(zone, -100, -100, 200, 200, edge);
        int[] span = new int[2];
        int[] cut = new int[edge];
        int[] all = new int[edge];
        for (int y = -40; y < 40; ++y) {
            for (int x = -40; x < 40; ++x) {
                boolean drawn = pixels.containsKey(key(x, y));
                assertEquals(CutoutRuns.cuts(zone, x, y, edge), drawn, "the rule at " + x + ", " + y);
                if (!zone.contains(x, y)) {
                    assertFalse(drawn, "nothing out of the zone");
                    continue;
                }
                boolean core = zone.rowSpan(y, edge, span) && x >= span[0] && x <= span[1];
                if (core) {
                    assertTrue(drawn, "the core whole");
                    continue;
                }
                int ring = 0;
                while (ring + 1 < edge && zone.rowSpan(y, ring + 1, span) && x >= span[0] && x <= span[1])
                    ++ring;
                ++all[ring];
                if (drawn)
                    ++cut[ring];
            }
        }
        for (int ring = 1; ring < edge; ++ring)
            assertTrue((double) cut[ring] / all[ring] > (double) cut[ring - 1] / all[ring - 1],
                    "more cut toward the inside: ring " + ring);
        assertTrue(cut[0] > 0, "the outer ring is dithered");
        assertTrue(cut[0] < all[0], "the outer ring keeps matter");
    }

    @Test
    void ditherAnchoredToTheWorld() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.circle(16)).setPosition(0, 0);
        Map<Long, Integer> before = emit(zone, -100, -100, 200, 200, 3);
        zone.setPosition(4, -8);
        Map<Long, Integer> after = emit(zone, -100, -100, 200, 200, 3);
        assertEquals(before.size(), after.size());
        for (long k : before.keySet()) {
            int x = (int) (k >> 32);
            int y = (int) k;
            assertTrue(after.containsKey(key(x + 4, y - 8)), "the same pattern moved by 4 pixels");
        }
    }

    @Test
    void disabledZoneDrawsNothing() {
        CutoutZone2D zone = new CutoutZone2D(CutoutShapes.rectangle(8, 8)).setEnabled(false);
        assertEquals(0, new CutoutRuns().emit(zone, -10, -10, 20, 20, 0, (x, y, w, h) -> fail()));
    }

    @Test
    void modes() {
        assertEquals(CutoutModes.NONE, CutoutModes.Of(null));
        assertEquals(CutoutModes.OUTSIDE,
                CutoutModes.Of(io.github.mightycode.mightylib.physics.cutout.ECutoutSide.OUTSIDE));
        assertEquals(CutoutModes.INSIDE,
                CutoutModes.Of(io.github.mightycode.mightylib.physics.cutout.ECutoutSide.INSIDE));
        assertEquals(CutoutModes.NONE, CutoutModes.Resolve(CutoutModes.OUTSIDE, false), "no image, or another "
                + "target");
        assertEquals(CutoutModes.INSIDE, CutoutModes.Resolve(CutoutModes.INSIDE, true));
    }
}
