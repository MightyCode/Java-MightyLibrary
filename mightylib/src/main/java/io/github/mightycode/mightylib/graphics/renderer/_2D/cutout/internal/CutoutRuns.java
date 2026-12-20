package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.physics.cutout.CutoutZone2D;

/**
 * The pixels of a zone in the cutout image, as rectangles of pixels: its core (the zone shrunk by the width of its
 * edge, one run per row, joined downward while the runs are the same), then the pixels of its edge kept by a 4 x 4
 * ordered dither anchored to the pixels of the world: the ring i of w from the outside is cut at (i + 1) / (w + 1),
 * the outer ring the fullest of matter. Without edge: exactly the pixels of the zone. Without GL, allocation free
 * once its arrays have grown.
 */
public final class CutoutRuns {
    /** Receives the rectangles of pixels (left, top, width, height). */
    public interface IRectSink {
        void rect(int left, int top, int width, int height);
    }

    // Ordered (Bayer) 4 x 4 thresholds, the same as utils/light2D.glsl
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};

    private final int[] bounds = new int[4];
    // Runs of the row at each inset 0 to edge (first, last), and whether each one exists
    private int[] spans = new int[8];
    private boolean[] present = new boolean[4];
    private final int[] span = new int[2];

    // The core run open above (to grow downward)
    private int openFirst;
    private int openLast;
    private int openTop;
    private int openHeight;

    private int emitted;

    /**
     * Emits the pixels of a zone within a rectangle of pixels.
     * @param edge width of the dithered edge in pixels, 0 for none
     * @return the number of rectangles emitted
     */
    public int emit(CutoutZone2D zone, int left, int top, int width, int height, int edge, IRectSink sink) {
        emitted = 0;
        if (!zone.isEnabled() || width <= 0 || height <= 0)
            return 0;

        int band = Math.max(0, edge);
        if (spans.length < (band + 1) * 2) {
            spans = new int[(band + 1) * 2];
            present = new boolean[band + 1];
        }

        zone.bounds(bounds);
        long first = Math.max(top, bounds[1]);
        long last = Math.min((long) top + height - 1, (long) bounds[1] + bounds[3] - 1);
        long right = (long) left + width - 1;
        openHeight = 0;
        for (long r = first; r <= last; ++r) {
            int row = (int) r;
            for (int inset = 0; inset <= band; ++inset) {
                present[inset] = zone.rowSpan(row, inset, span);
                spans[inset * 2] = span[0];
                spans[inset * 2 + 1] = span[1];
            }
            if (!present[0]) {
                closeCore(sink);
                continue;
            }

            // The core, clipped to the rectangle
            if (present[band]) {
                long coreFirst = Math.max(left, spans[band * 2]);
                long coreLast = Math.min(right, spans[band * 2 + 1]);
                if (coreFirst <= coreLast)
                    growCore((int) coreFirst, (int) coreLast, row, sink);
                else
                    closeCore(sink);
            } else {
                closeCore(sink);
            }

            if (band > 0)
                emitEdge(row, left, right, band, sink);
        }
        closeCore(sink);
        return emitted;
    }

    private void growCore(int first, int last, int row, IRectSink sink) {
        if (openHeight > 0 && first == openFirst && last == openLast && openTop + openHeight == row) {
            ++openHeight;
            return;
        }
        closeCore(sink);
        openFirst = first;
        openLast = last;
        openTop = row;
        openHeight = 1;
    }

    private void closeCore(IRectSink sink) {
        if (openHeight == 0)
            return;
        sink.rect(openFirst, openTop, openLast - openFirst + 1, openHeight);
        ++emitted;
        openHeight = 0;
    }

    // The pixels of the edge of a row (out of the core), runs of the kept ones
    private void emitEdge(int row, int left, long right, int band, IRectSink sink) {
        long from = Math.max(left, spans[0]);
        long to = Math.min(right, spans[1]);
        int runStart = 0;
        boolean inRun = false;
        for (long p = from; p <= to; ++p) {
            int px = (int) p;
            boolean kept = isCut(px, row, band);
            if (kept && !inRun) {
                runStart = px;
                inRun = true;
            } else if (!kept && inRun) {
                sink.rect(runStart, row, px - runStart, 1);
                ++emitted;
                inRun = false;
            }
        }
        if (inRun) {
            sink.rect(runStart, row, (int) (to - runStart + 1), 1);
            ++emitted;
        }
    }

    // Whether an edge pixel is cut: false in the core (emitted already); its ring i from the outside, cut when the
    // threshold of the pixel is below (i + 1) / (w + 1)
    private boolean isCut(int px, int row, int band) {
        if (present[band] && px >= spans[band * 2] && px <= spans[band * 2 + 1])
            return false;

        int ring = 0;
        while (ring + 1 < band && present[ring + 1] && px >= spans[(ring + 1) * 2] && px <= spans[(ring + 1) * 2 + 1])
            ++ring;
        int threshold = BAYER[(px & 3) + (row & 3) * 4];
        // (threshold + 0.5) / 16 < (ring + 1) / (band + 1), in integers
        return (2 * threshold + 1) * (band + 1) < 32 * (ring + 1);
    }

    /** Whether a pixel of a zone is cut in the image, by the same rule as {@link #emit} (for the tests). */
    public static boolean cuts(CutoutZone2D zone, int px, int py, int edge) {
        int band = Math.max(0, edge);
        if (!zone.contains(px, py))
            return false;
        int[] run = new int[2];
        if (zone.rowSpan(py, band, run) && px >= run[0] && px <= run[1])
            return true;
        int ring = 0;
        while (ring + 1 < band && zone.rowSpan(py, ring + 1, run) && px >= run[0] && px <= run[1])
            ++ring;
        int threshold = BAYER[(px & 3) + (py & 3) * 4];
        return (2 * threshold + 1) * (band + 1) < 32 * (ring + 1);
    }
}
