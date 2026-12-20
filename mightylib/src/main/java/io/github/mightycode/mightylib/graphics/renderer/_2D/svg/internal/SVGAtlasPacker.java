package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/*
 * Places the images of the SVG textures in square pages, by shelves: a shelf is a row of the page whose height is the
 * height of an image with its margin rounded up to SHELF_ROUNDING texels; an image goes into the first shelf of its
 * height with room on its row, else into a new shelf where the page has room in height, else into a new page. Each
 * region keeps a transparent margin of MARGIN texel around its image (with the half texel of the texture coordinates,
 * no neighbour is read by the linear filter). An image of more than half a page on an axis is refused (its own
 * texture). A region given back is free FRAMES_BEFORE_REUSE frames later (as SharedGeometryRanges), collected by
 * collect; a shelf left without region gives its height back to its page then, a page left without shelf is no longer
 * used (its slot reused by the next new page). Never compacted. Without GL; main thread.
 */
public final class SVGAtlasPacker {
    public static final int SHELF_ROUNDING = 16;
    public static final int MARGIN = 1;
    // FramesInFlight.MAX_FRAMES (2) frames the GPU may not have drawn yet, and the current one
    public static final int FRAMES_BEFORE_REUSE = 3;

    private final int pageSize;
    // Null slots: pages no longer used
    private final List<Page> pages = new ArrayList<>();
    private int pageCount;
    private int regionCount;
    // The regions given back and the frame of each, in that order (frames never go down)
    private final List<Region> pending = new ArrayList<>();
    private long[] pendingFrames = new long[16];

    // pageSize: the side of a page in texels, at least 2 × SHELF_ROUNDING
    public SVGAtlasPacker(int pageSize) {
        if (pageSize < 2 * SHELF_ROUNDING)
            throw new IllegalArgumentException("A page of the SVG atlas needs at least " + 2 * SHELF_ROUNDING
                    + " texels: " + pageSize);
        this.pageSize = pageSize;
    }

    public int pageSize() {
        return pageSize;
    }

    // True when an image of this size goes into a page (at most half a page on each axis)
    public boolean fits(int width, int height) {
        return width >= 1 && height >= 1 && width <= pageSize / 2 && height <= pageSize / 2;
    }

    /*
     * A region for an image of width × height texels (fits must be true) during the frame frame; the regions given back
     * FRAMES_BEFORE_REUSE frames before are collected first. May use a new page: page() then names a slot not used
     * before the call.
     */
    public Region allocate(int width, int height, long frame) {
        if (!fits(width, height))
            throw new IllegalArgumentException("An image of " + width + " x " + height + " texels does not go into a"
                    + " page of " + pageSize + " texels: its own texture");
        collect(frame);
        int spanWidth = width + 2 * MARGIN;
        int shelfHeight = ShelfHeight(height);
        for (Page page : pages) {
            if (page == null)
                continue;
            for (Shelf shelf : page.shelves) {
                if (shelf.height != shelfHeight)
                    continue;
                int x = shelf.take(spanWidth);
                if (x >= 0)
                    return add(new Region(page.slot, shelf, x + MARGIN, shelf.y + MARGIN, width, height));
            }
        }
        for (Page page : pages) {
            if (page == null)
                continue;
            Shelf shelf = page.newShelf(shelfHeight);
            if (shelf != null)
                return add(new Region(page.slot, shelf, shelf.take(spanWidth) + MARGIN, shelf.y + MARGIN, width,
                        height));
        }
        Page page = newPage();
        Shelf shelf = page.newShelf(shelfHeight);
        return add(new Region(page.slot, shelf, shelf.take(spanWidth) + MARGIN, shelf.y + MARGIN, width, height));
    }

    private Region add(Region region) {
        region.shelf.regions++;
        ++regionCount;
        return region;
    }

    // The region is no longer drawn after the frame frame: free FRAMES_BEFORE_REUSE frames later
    public void release(Region region, long frame) {
        if (region.released)
            throw new IllegalStateException("The region " + region + " of the SVG atlas was already given back");
        region.released = true;
        if (pending.size() == pendingFrames.length)
            pendingFrames = Arrays.copyOf(pendingFrames, pendingFrames.length * 2);
        pendingFrames[pending.size()] = frame;
        pending.add(region);
    }

    // The regions given back FRAMES_BEFORE_REUSE frames before frame (or earlier) are free; their empty shelves and
    // pages too
    public void collect(long frame) {
        int count = 0;
        while (count < pending.size() && pendingFrames[count] + FRAMES_BEFORE_REUSE <= frame) {
            Region region = pending.get(count);
            Shelf shelf = region.shelf;
            shelf.give(region.x - MARGIN, region.width + 2 * MARGIN);
            --shelf.regions;
            --regionCount;
            if (shelf.regions == 0) {
                Page page = pages.get(region.page);
                page.removeShelf(shelf);
                if (page.shelves.isEmpty()) {
                    pages.set(page.slot, null);
                    --pageCount;
                }
            }
            ++count;
        }
        if (count > 0) {
            System.arraycopy(pendingFrames, count, pendingFrames, 0, pending.size() - count);
            pending.subList(0, count).clear();
        }
    }

    private Page newPage() {
        int slot = pages.indexOf(null);
        if (slot < 0) {
            slot = pages.size();
            pages.add(null);
        }
        Page page = new Page(slot);
        pages.set(slot, page);
        ++pageCount;
        return page;
    }

    // The height of the shelf of an image: its height with its margins, rounded up
    public static int ShelfHeight(int height) {
        int withMargins = height + 2 * MARGIN;
        return (withMargins + SHELF_ROUNDING - 1) / SHELF_ROUNDING * SHELF_ROUNDING;
    }

    // The slots of pages, used or not (a page is pageUsed(slot))
    public int pageSlots() {
        return pages.size();
    }

    public boolean pageUsed(int slot) {
        return slot >= 0 && slot < pages.size() && pages.get(slot) != null;
    }

    public int pageCount() {
        return pageCount;
    }

    // The regions held or given back but not yet free
    public int regionCount() {
        return regionCount;
    }

    // The regions given back and not free yet (collect, FRAMES_BEFORE_REUSE frames later)
    public int pendingRegions() {
        return pending.size();
    }

    // The texels of the shelves of a page (0 for a slot not used)
    public long usedTexels(int slot) {
        if (!pageUsed(slot))
            return 0L;
        long texels = 0L;
        for (Shelf shelf : pages.get(slot).shelves)
            texels += (long) shelf.height * pageSize;
        return texels;
    }

    /* The place of an image in a page: its first texel (inside the margin) and its size, in texels */
    public static final class Region {
        private final int page;
        private final Shelf shelf;
        private final int x, y, width, height;
        private boolean released;

        Region(int page, Shelf shelf, int x, int y, int width, int height) {
            this.page = page;
            this.shelf = shelf;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
        }

        public int page() {
            return page;
        }

        public int x() {
            return x;
        }

        public int y() {
            return y;
        }

        public int width() {
            return width;
        }

        public int height() {
            return height;
        }

        // The texels of the region with its margin, its width rounded to nothing more (the shelf may be taller)
        public long texels() {
            return (long) (width + 2 * MARGIN) * (height + 2 * MARGIN);
        }

        @Override
        public String toString() {
            return "(page " + page + ", " + x + ", " + y + ", " + width + " x " + height + ")";
        }
    }

    private final class Page {
        final int slot;
        // By y
        final List<Shelf> shelves = new ArrayList<>();

        Page(int slot) {
            this.slot = slot;
        }

        // A new shelf in the first gap of the page tall enough, null when none
        Shelf newShelf(int height) {
            int y = 0;
            for (int i = 0; i <= shelves.size(); ++i) {
                int end = i < shelves.size() ? shelves.get(i).y : pageSize;
                if (end - y >= height) {
                    Shelf shelf = new Shelf(y, height, pageSize);
                    shelves.add(i, shelf);
                    return shelf;
                }
                if (i < shelves.size())
                    y = shelves.get(i).y + shelves.get(i).height;
            }
            return null;
        }

        void removeShelf(Shelf shelf) {
            shelves.remove(shelf);
        }
    }

    /* A row of a page: its free spans along x, sorted and merged ([start, end[ pairs) */
    static final class Shelf {
        final int y, height;
        int regions;
        private int[] spans = new int[8];
        private int spanCount;

        Shelf(int y, int height, int width) {
            this.y = y;
            this.height = height;
            spans[0] = 0;
            spans[1] = width;
            spanCount = 1;
        }

        // The first x of a free span of the width, taken; -1 when none
        int take(int width) {
            for (int i = 0; i < spanCount; ++i) {
                int start = spans[i * 2], end = spans[i * 2 + 1];
                if (end - start < width)
                    continue;
                if (end - start == width) {
                    System.arraycopy(spans, (i + 1) * 2, spans, i * 2, (spanCount - i - 1) * 2);
                    --spanCount;
                } else {
                    spans[i * 2] = start + width;
                }
                return start;
            }
            return -1;
        }

        // Gives a span back, merged with its free neighbours
        void give(int start, int width) {
            int end = start + width;
            int at = 0;
            while (at < spanCount && spans[at * 2] < start)
                ++at;
            boolean mergeLeft = at > 0 && spans[(at - 1) * 2 + 1] == start;
            boolean mergeRight = at < spanCount && spans[at * 2] == end;
            if (mergeLeft && mergeRight) {
                spans[(at - 1) * 2 + 1] = spans[at * 2 + 1];
                System.arraycopy(spans, (at + 1) * 2, spans, at * 2, (spanCount - at - 1) * 2);
                --spanCount;
            } else if (mergeLeft) {
                spans[(at - 1) * 2 + 1] = end;
            } else if (mergeRight) {
                spans[at * 2] = start;
            } else {
                if ((spanCount + 1) * 2 > spans.length)
                    spans = Arrays.copyOf(spans, spans.length * 2);
                System.arraycopy(spans, at * 2, spans, (at + 1) * 2, (spanCount - at) * 2);
                spans[at * 2] = start;
                spans[at * 2 + 1] = end;
                ++spanCount;
            }
        }
    }
}
