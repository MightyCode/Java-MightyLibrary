package io.github.mightycode.mightylib.graphics.renderer._2D.light;

/*
 * The opaque parts of an occluder grid inside a box of the world, without GL, as rectangles in pixels of the camera of
 * the lighting at zoom 1 (world units x its pixels per unit, called occlusion pixels here): the opaque cells that follow each other in a row merged into one rectangle, each box of a BOXES cell apart. A grid at
 * other pixels per unit than the image is scaled to it, each side rounded to the nearest pixel (a side of 0 pixels
 * once rounded is left out).
 */
final class OcclusionRuns {
    @FunctionalInterface
    interface IRectSink {
        // A rectangle in occlusion pixels: left, top, width, height (more than 0)
        void rect(int x, int y, int width, int height);
    }

    private final int[] box = new int[4];
    private int cells;

    // The rectangles of the grid inside [rectX, rectX + rectWidth) x [rectY, rectY + rectHeight): their number
    int emit(IOccluderGrid2D grid, int rectX, int rectY, int rectWidth, int rectHeight, float pixelsPerUnit,
             IRectSink sink) {
        cells = 0;
        int columns = grid.columns();
        int rows = grid.rows();
        int cellSize = grid.cellSize();
        float gridPixels = grid.pixelsPerUnit();
        if (columns <= 0 || rows <= 0 || cellSize <= 0 || !(gridPixels > 0f))
            return 0;

        // Occlusion pixels per pixel of the grid
        double scale = pixelsPerUnit / (double) gridPixels;
        int originX = grid.originX();
        int originY = grid.originY();
        int firstColumn = Math.max(0, FirstCell(rectX / scale - originX, cellSize));
        int lastColumn = Math.min(columns - 1, FirstCell((rectX + rectWidth) / scale - originX, cellSize));
        int firstRow = Math.max(0, FirstCell(rectY / scale - originY, cellSize));
        int lastRow = Math.min(rows - 1, FirstCell((rectY + rectHeight) / scale - originY, cellSize));

        int emitted = 0;
        for (int row = firstRow; row <= lastRow; ++row) {
            long top = originY + (long) row * cellSize;
            int runStart = -1;
            for (int column = firstColumn; column <= lastColumn; ++column) {
                EOccluderCell kind = grid.cell(column, row);
                if (kind == EOccluderCell.OPAQUE) {
                    ++cells;
                    if (runStart < 0)
                        runStart = column;
                    continue;
                }
                if (runStart >= 0) {
                    emitted += Emit(sink, scale, originX + (long) runStart * cellSize, top,
                            (long) (column - runStart) * cellSize, cellSize);
                    runStart = -1;
                }
                if (kind != EOccluderCell.BOXES)
                    continue;

                int count = grid.boxCount(column, row);
                if (count > 0)
                    ++cells;
                long left = originX + (long) column * cellSize;
                for (int i = 0; i < count; ++i) {
                    grid.box(column, row, i, box);
                    emitted += Emit(sink, scale, left + box[0], top + box[1], box[2], box[3]);
                }
            }
            if (runStart >= 0)
                emitted += Emit(sink, scale, originX + (long) runStart * cellSize, top,
                        (long) (lastColumn + 1 - runStart) * cellSize, cellSize);
        }
        return emitted;
    }

    // The opaque cells read at the last emit (a BOXES cell with boxes counted once)
    int cells() {
        return cells;
    }

    // The cell of a pixel of the grid relative to its origin, clamped to the int range
    private static int FirstCell(double pixel, int cellSize) {
        double cell = Math.floor(pixel / cellSize);
        return (int) Math.max(Integer.MIN_VALUE / 2.0, Math.min(Integer.MAX_VALUE / 2.0, cell));
    }

    // A rectangle in pixels of the grid scaled to the occlusion pixels: 1 when emitted
    private static int Emit(IRectSink sink, double scale, long left, long top, long width, long height) {
        long x0 = Math.round(left * scale);
        long y0 = Math.round(top * scale);
        long x1 = Math.round((left + width) * scale);
        long y1 = Math.round((top + height) * scale);
        if (x1 <= x0 || y1 <= y0)
            return 0;
        sink.rect((int) x0, (int) y0, (int) (x1 - x0), (int) (y1 - y0));
        return 1;
    }
}
