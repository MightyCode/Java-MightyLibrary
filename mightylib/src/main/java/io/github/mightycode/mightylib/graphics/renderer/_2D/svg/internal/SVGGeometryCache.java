package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.resources.svg.ESVGAnimatedAttribute;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGGroup;
import io.github.mightycode.mightylib.resources.svg.SVGNode;
import io.github.mightycode.mightylib.resources.svg.SVGStyle;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;

/*
 * The SVG geometries of an engine (one cache per engine), shared by its renderers: an entry per SVG data and its
 * current document (by identity), holding the levels of detail built for it. Main thread only, but for the builds: a
 * level asked for the first time is built on the workers (one build at a time per level and document), its result
 * published on the main thread; until then, the nearest level already built is drawn, or nothing.
 *
 * Bounded by a budget in bytes: beyond it, the levels drawn the longest ago are dropped (never one drawn during the
 * current frame). The entry of a document replaced by a reload, or of a data unloaded, is dropped as soon as a read
 * or a trim sees it. A build that fails gives one WARNING naming the file and the level, and its level stays failed
 * (never built again in a loop). Once closed (the engine stops), the builds that end are ignored.
 *
 * The gradients of a level get their rows of the gradient table when it is published, given back when it is dropped
 * (free from the next frame on). Then, with a sender (an engine with OpenGL), its static vertices are put in a range
 * of the shared geometry of the 2D batch and its arrays of vertices dropped: its bytes are those of the GPU and what
 * stays on the CPU. The range is released when the level is dropped (reload, budget, close).
 *
 * A renderer zoomed deep into a document asks a region instead of a level: the level cropped to 3 x 3 cells of a
 * grid of the root (SVGGeometryBuilder.build with a crop), keyed by its level, the exponent of its cells and its cell;
 * an entry of the cache as a level is (built on the workers, held by the budget, dropped with the document). Its
 * reference is a level of the whole document already built (its box and its table of the nodes); while none is, the
 * fallback level asked is built first. Until the region is built, the previous region of the renderer is drawn, else
 * the nearest level built.
 *
 * A level or a region is made for a number of pixels per virtual pixel (the scale of the surface it is drawn on), part
 * of its key: the width of a non-scaling stroke (vector-effect) is in virtual pixels. A file without such a stroke is
 * the same for every scale: always asked at 1 (Entry.pixelScale), so shared. When the scale changes, what is built for
 * the former one is drawn until the new one is built.
 *
 * It also builds the instance geometries of the renderers (SVGInstanceGeometry: the elements their handles change), on
 * the main thread with one builder of its own, and sends each one in a range of its own that the renderer gives back
 * (buildInstance, releaseInstance); counted apart from the budget: ranges, bytes, builds and their time by frame.
 */
public final class SVGGeometryCache {
    public static final long DEFAULT_BUDGET = 64L << 20;

    private static final byte BUILDING = 0;
    private static final byte BUILT = 1;
    private static final byte FAILED = 2;
    // The exponent of the cells of a slot that holds a level of the whole document
    private static final int WHOLE = Integer.MIN_VALUE;
    // Any scale of a slot (nearestBuilt)
    private static final int ANY_SCALE = 0;

    private final Executor workers;
    private final Executor mainThread;
    private final IBuild build;
    // By identity: an entry per data object, whatever its equals
    private final IdentityHashMap<SVGData, Entry> entries = new IdentityHashMap<>();
    private final ConcurrentLinkedQueue<SVGGeometryBuilder> builders = new ConcurrentLinkedQueue<>();
    private final SVGGradientRows gradientRows = new SVGGradientRows();
    private final SVGAnimationRegistry animations = new SVGAnimationRegistry();
    // Null without OpenGL: the levels are not sent
    private ISVGRangeSender sender;
    private long budget = DEFAULT_BUDGET;
    private long bytes;
    private long frame;
    private int pendingBuilds;
    // Read by the builds on the workers
    private volatile boolean closed;

    // Counters: of the frame being drawn, of the last complete frame, since the start
    private int buildsThisFrame, nearestThisFrame, regionBuildsThisFrame;
    private int lastFrameBuilds, lastFrameNearest, lastFrameRegionBuilds;
    private long totalBuilds, totalFailures, totalDropped;

    // The instance geometries of the renderers: built on the main thread, their ranges held and bytes, the builds and
    // their time in nanoseconds of the frame being drawn and of the last complete one
    private SVGGeometryBuilder instanceBuilder;
    private int instanceRanges;
    private long instanceBytes;
    private int instanceBuildsThisFrame, lastFrameInstanceBuilds;
    private long instanceNanosThisFrame, lastFrameInstanceNanos;

    /*
     * workers: where the geometries are built (the workers of the engine); mainThread: where they are published (the
     * queue of the main thread of the engine)
     */
    public SVGGeometryCache(Executor workers, Executor mainThread) {
        this(workers, mainThread, SVGGeometryBuilder::build);
    }

    // The build replaced (tests: a build that fails)
    SVGGeometryCache(Executor workers, Executor mainThread, IBuild build) {
        if (workers == null || mainThread == null || build == null)
            throw new IllegalArgumentException("The executors and the build of an SVG geometry cache can't be null");
        this.workers = workers;
        this.mainThread = mainThread;
        this.build = build;
    }

    // How a level (crop null) or a region (cropped, its reference a level built) is built, on a worker
    interface IBuild {
        SVGGeometry build(SVGGeometryBuilder builder, SVGDocument document, int level, int pixelScale, PathCrop crop,
                          SVGGeometry reference, String name);
    }

    /*
     * The entry of the current document of the data, created when missing; the entry of a document the data no longer
     * has is dropped first. Null when the data has no document (not loaded, or unloaded).
     */
    public Entry entry(SVGData data) {
        SVGDocument document = data.document();
        Entry entry = entries.get(data);
        if (entry != null && entry.document == document)
            return entry;
        if (entry != null)
            drop(entry);
        if (document == null)
            return null;
        entry = new Entry(data, document);
        entries.put(data, entry);
        return entry;
    }

    // A new frame: the levels drawn from now on are protected from the trim until the next one
    public void beginFrame() {
        ++frame;
        animations.beginFrame();
        lastFrameBuilds = buildsThisFrame;
        lastFrameNearest = nearestThisFrame;
        lastFrameRegionBuilds = regionBuildsThisFrame;
        buildsThisFrame = nearestThisFrame = regionBuildsThisFrame = 0;
        lastFrameInstanceBuilds = instanceBuildsThisFrame;
        lastFrameInstanceNanos = instanceNanosThisFrame;
        instanceBuildsThisFrame = 0;
        instanceNanosThisFrame = 0;
        gradientRows.beginFrame();
    }

    // The players of animations of the engine (stats, svg-time)
    public SVGAnimationRegistry animations() {
        return animations;
    }

    // Where the levels published from now on send their static vertices (the engine once it has OpenGL)
    public void setSender(ISVGRangeSender sender) {
        this.sender = sender;
    }

    // The rows of the gradient table of the engine, which SVGGradientTable sends to the GPU
    public SVGGradientRows gradientRows() {
        return gradientRows;
    }

    // The engine stops: every entry dropped, the builds still running ignored when they end
    public void close() {
        closed = true;
        for (Entry entry : new ArrayList<>(entries.values()))
            drop(entry);
        builders.clear();
    }

    public boolean isClosed() {
        return closed;
    }

    // The levels being built (asked, not yet published): the test kit waits for them
    public int pendingBuilds() {
        return pendingBuilds;
    }

    public long bytes() {
        return bytes;
    }

    public long budget() {
        return budget;
    }

    // In bytes (0 or more): the levels beyond it are dropped now, from the one drawn the longest ago
    public void setBudget(long budget) {
        if (budget < 0)
            throw new IllegalArgumentException("The budget of the SVG geometries can't be negative: " + budget);
        this.budget = budget;
        trim();
    }

    public int entryCount() {
        return entries.size();
    }

    // Levels and regions built, building or failed, of every entry
    public int levelCount() {
        int count = 0;
        for (Entry entry : entries.values())
            count += entry.count;
        return count;
    }

    // Regions built, building or failed, of every entry
    public int regionCount() {
        int count = 0;
        for (Entry entry : entries.values()) {
            for (int slot = 0; slot < entry.count; ++slot) {
                if (entry.exponents[slot] != WHOLE)
                    ++count;
            }
        }
        return count;
    }

    // Regions published during the last complete frame
    public int lastFrameRegionBuilds() {
        return lastFrameRegionBuilds;
    }

    // Geometries published during the last complete frame
    public int lastFrameBuilds() {
        return lastFrameBuilds;
    }

    // Draws of a level other than the one asked (the nearest built, the asked one still building), last frame
    public int lastFrameNearest() {
        return lastFrameNearest;
    }

    public long totalBuilds() {
        return totalBuilds;
    }

    public long totalFailures() {
        return totalFailures;
    }

    // Levels dropped by the budget, a reload or an unload
    public long totalDropped() {
        return totalDropped;
    }

    /*
     * The instance geometry of a renderer built into out (SVGGeometryBuilder.buildInstance, its gradient rows put) and
     * sent in a range of its own: the previous range of the renderer given the new content in place, or given back
     * when it is empty, without sender (no OpenGL) or once closed (null then). Main thread.
     */
    public SharedRange buildInstance(SVGGeometry geometry, SVGInstanceOverrides overrides, float[] elementMatrices,
                                     String name, int[] rows, SVGInstanceGeometry out, SharedRange previous) {
        long start = System.nanoTime();
        if (instanceBuilder == null)
            instanceBuilder = new SVGGeometryBuilder();
        instanceBuilder.buildInstance(geometry, overrides, elementMatrices, name, out);
        out.putGradientRows(rows);
        SharedRange range = null;
        if (!out.isEmpty() && sender != null && !closed) {
            boolean held = previous != null && !previous.isReleased();
            if (!held)
                releaseInstance(previous);
            long previousBytes = held ? bytes(previous) : 0;
            try {
                range = sender.sendInstance(out, held ? previous : null);
            } catch (IllegalStateException e) {
                // No memory for the shared geometry (expected): nothing of its own held, its renderer warned
                if (held)
                    releaseInstance(previous);
                out.failSending(e.getMessage());
                held = false;
            }
            if (range != null) {
                if (!held)
                    ++instanceRanges;
                instanceBytes += out.bytes() - previousBytes;
            } else if (held) {
                --instanceRanges;
                instanceBytes -= previousBytes;
            }
        } else {
            releaseInstance(previous);
        }
        ++instanceBuildsThisFrame;
        instanceNanosThisFrame += System.nanoTime() - start;
        return range;
    }

    // The range of an instance geometry given back (null: nothing)
    public void releaseInstance(SharedRange range) {
        if (range == null || sender == null)
            return;
        --instanceRanges;
        instanceBytes -= bytes(range);
        if (!range.isReleased())
            sender.releaseInstance(range);
    }

    private static long bytes(SharedRange range) {
        return (long) range.vertexCount() * SVGGeometry.STATIC_VERTEX_BYTES + 4L * range.indexCount();
    }

    // The ranges of instance geometries held by renderers, and their bytes (as many on the CPU and on the GPU)
    public int instanceRanges() {
        return instanceRanges;
    }

    public long instanceBytes() {
        return instanceBytes;
    }

    // Instance geometries built during the last complete frame, and their time in milliseconds
    public int lastFrameInstanceBuilds() {
        return lastFrameInstanceBuilds;
    }

    public double lastFrameInstanceMillis() {
        return lastFrameInstanceNanos / 1e6;
    }

    // The entries, for the command svg cache (a copy)
    public List<Entry> entries() {
        return new ArrayList<>(entries.values());
    }

    private void request(Entry entry, int level, int scale) {
        request(entry, level, scale, WHOLE, 0L, null, null);
    }

    // A level (exponent WHOLE) or a region (its crop, its own copy, and its reference) built on a worker
    private void request(Entry entry, int level, int scale, int exponent, long cell, PathCrop crop,
                         SVGGeometry reference) {
        entry.add(level, scale, exponent, cell, crop);
        ++pendingBuilds;
        SVGDocument document = entry.document;
        String name = entry.name();
        workers.execute(() -> {
            SVGGeometryBuilder builder = builders.poll();
            if (builder == null)
                builder = new SVGGeometryBuilder();
            SVGGeometry geometry = null;
            Throwable failure = null;
            try {
                geometry = build.build(builder, document, level, scale, crop, reference, name);
            } catch (RuntimeException | Error e) {
                failure = e;
            }
            // A builder stopped by an Error (out of memory...) is not used again
            if (!closed && !(failure instanceof Error))
                builders.offer(builder);
            // Always published, a failure included: the level never stays building (the test kit waits for it)
            SVGGeometry built = geometry;
            Throwable failed = failure;
            mainThread.execute(() -> publish(entry, level, scale, exponent, cell, built, failed));
            // The Error goes on to the workers, which report it
            if (failure instanceof Error)
                throw (Error) failure;
        });
    }

    private void publish(Entry entry, int level, int scale, int exponent, long cell, SVGGeometry geometry,
                         Throwable failure) {
        --pendingBuilds;
        if (closed || entry.dropped)
            return;
        int slot = entry.find(level, scale, exponent, cell);
        if (slot < 0)
            return;

        String what = (exponent == WHOLE ? "geometry at the level of detail "
                : "region " + entry.crops[slot] + " at the level of detail ") + level
                + (scale == 1 ? "" : " for " + scale + " pixels per virtual pixel");
        if (failure != null) {
            entry.states[slot] = FAILED;
            ++totalFailures;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + entry.name() + ": " + what + " not built, not drawn"
                    + (exponent == WHOLE ? " at that level: " : ": ") + failure);
            return;
        }
        entry.states[slot] = BUILT;
        entry.geometries[slot] = geometry;
        if (exponent == WHOLE)
            entry.widenExtent(geometry);
        entry.rows[slot] = gradientRows.allocate(geometry, entry.name());
        // The table holds the only copy of the ramps (kept by the geometry when the table is full)
        if (entry.rows[slot] != null)
            geometry.releaseGradientRamps();
        if (sender != null && !geometry.isEmpty()) {
            geometry.putGradientRows(entry.rows[slot]);
            try {
                geometry.sent(sender.send(geometry));
            } catch (RuntimeException e) {
                // Not on the GPU: a failed level, never drawn nor built again. Expected (IllegalStateException): no
                // memory for the shared geometry, a table larger than this GL allows; anything else is a bug
                if (e instanceof IllegalStateException)
                    Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + entry.name() + ": " + what + " not sent to"
                            + " the GPU, not drawn" + (exponent == WHOLE ? " at that level: " : ": ") + e.getMessage());
                else
                    Logger.LogException(Logger.CATEGORY_RESOURCES, e);
                gradientRows.release(entry.rows[slot]);
                entry.rows[slot] = null;
                entry.geometries[slot] = null;
                entry.states[slot] = FAILED;
                ++totalFailures;
                return;
            }
        }
        entry.lastFrames[slot] = frame;
        bytes += geometry.bytes();
        ++buildsThisFrame;
        if (exponent != WHOLE)
            ++regionBuildsThisFrame;
        ++totalBuilds;
        trim();
    }

    // Drops the entries of an old document, then the levels drawn the longest ago while beyond the budget
    private void trim() {
        Iterator<Entry> iterator = entries.values().iterator();
        while (iterator.hasNext()) {
            Entry entry = iterator.next();
            if (entry.data.document() != entry.document) {
                iterator.remove();
                release(entry);
            }
        }

        while (bytes > budget) {
            Entry oldest = null;
            int oldestSlot = -1;
            long oldestFrame = frame;
            for (Entry entry : entries.values()) {
                for (int slot = 0; slot < entry.count; ++slot) {
                    if (entry.states[slot] == BUILT && entry.lastFrames[slot] < oldestFrame) {
                        oldest = entry;
                        oldestSlot = slot;
                        oldestFrame = entry.lastFrames[slot];
                    }
                }
            }
            if (oldest == null)
                return;
            bytes -= oldest.geometries[oldestSlot].bytes();
            gradientRows.release(oldest.rows[oldestSlot]);
            releaseRange(oldest.geometries[oldestSlot]);
            ++totalDropped;
            oldest.remove(oldestSlot);
            if (oldest.count == 0) {
                entries.remove(oldest.data);
                oldest.dropped = true;
            }
        }
    }

    // The range of a level dropped given back (drawn until the end of this frame, reused once the GPU is done)
    private void releaseRange(SVGGeometry geometry) {
        if (geometry.isSent() && sender != null)
            sender.release(geometry);
    }

    private void drop(Entry entry) {
        entries.remove(entry.data);
        release(entry);
    }

    // Its levels no longer counted; a build still running for it is ignored when it ends
    private void release(Entry entry) {
        for (int slot = 0; slot < entry.count; ++slot) {
            if (entry.states[slot] == BUILT) {
                bytes -= entry.geometries[slot].bytes();
                gradientRows.release(entry.rows[slot]);
                releaseRange(entry.geometries[slot]);
                ++totalDropped;
            }
        }
        entry.clear();
        entry.dropped = true;
    }

    // True when a shape under the node has a stroke whose width does not follow its scale
    private static boolean HasNonScalingStroke(SVGNode node) {
        if (node instanceof SVGGroup) {
            for (SVGNode child : ((SVGGroup) node).children()) {
                if (HasNonScalingStroke(child))
                    return true;
            }
            return false;
        }
        SVGStyle style = node.style();
        // Painted and wide, by the file or by its animations
        return style.nonScalingStroke()
                && (style.strokeWidth() > 0f
                        || SVGTimeline.AnimatedSource(node, ESVGAnimatedAttribute.STROKE_WIDTH) != null)
                && (!style.stroke().isNone()
                        || SVGTimeline.AnimatedSource(node, ESVGAnimatedAttribute.STROKE) != null);
    }

    // True when the region holds the whole view (both in user units of the root)
    private static boolean Covers(PathCrop region, PathCrop view) {
        return region != null && region.minX() <= view.minX() && region.minY() <= view.minY()
                && region.maxX() >= view.maxX() && region.maxY() >= view.maxY();
    }

    /*
     * The levels of one document of a data. A renderer keeps its entry while isCurrent(), so that a draw needs no
     * look-up in the map.
     */
    public final class Entry {
        private final SVGData data;
        private final SVGDocument document;
        private int[] levels = new int[4];
        // By slot: the pixels per virtual pixel it is made for (pixelScale)
        private int[] scales = new int[4];
        // By slot: WHOLE for a level of the whole document, else the exponent of the cells of the region, its cell
        // (x in the high 32 bits, y in the low ones) and its crop in user units of the root
        private int[] exponents = new int[4];
        private long[] cells = new long[4];
        private PathCrop[] crops = new PathCrop[4];
        private SVGGeometry[] geometries = new SVGGeometry[4];
        // The rows of the gradient table of each level built, null without gradients or when the table is full
        private int[][] rows = new int[4][];
        private long[] lastFrames = new long[4];
        private byte[] states = new byte[4];
        private int count;
        private boolean dropped;
        // The document has a stroke whose width is in virtual pixels
        private final boolean scaled;
        // Built at its first use, shared by the renderers of the document
        private SVGTimeline timeline;
        // The largest absolute coordinate of the document in user units of the root: its viewBox, then the box of
        // every level built (nearly the same at every level: SVGImageAim)
        private float extent;

        Entry(SVGData data, SVGDocument document) {
            this.data = data;
            this.document = document;
            scaled = HasNonScalingStroke(document.root());
            extent = Math.max(Math.max(Math.abs(document.viewBoxX()),
                            Math.abs(document.viewBoxX() + document.viewBoxWidth())),
                    Math.max(Math.abs(document.viewBoxY()), Math.abs(document.viewBoxY() + document.viewBoxHeight())));
            if (!Float.isFinite(extent))
                extent = 0f;
        }

        public SVGData data() {
            return data;
        }

        public SVGDocument document() {
            return document;
        }

        // The timeline of the animations of the document (empty when it has none), built once on the main thread
        public SVGTimeline timeline() {
            if (timeline == null)
                timeline = SVGTimeline.of(document);
            return timeline;
        }

        // Its file, for the messages
        public String name() {
            String path = data.path();
            return path != null ? path : data.getDataName();
        }

        // Still in the cache and still the document of its data
        public boolean isCurrent() {
            return !dropped && data.document() == document;
        }

        /*
         * The scale its geometries are made for on a surface of these pixels per virtual pixel: 1 for a document
         * without non-scaling stroke, the same for every surface. Applied by every method below that takes one.
         */
        public int pixelScale(int pixelsPerVirtualPixel) {
            return scaled ? pixelsPerVirtualPixel : 1;
        }

        /*
         * The geometry to draw now for the level on a surface of pixelsPerVirtualPixel: the level itself once built,
         * else the nearest level built (the finer one between two as near), else null; the level is asked when
         * missing. While it builds, a level at most the ceiling is drawn first (a renderer whose instance geometry
         * failed at a finer level), then any; the levels built for another scale after those of its own. Marks what it
         * returns as drawn during this frame.
         */
        public SVGGeometry draw(int level, int ceiling, int pixelsPerVirtualPixel) {
            if (dropped)
                return null;
            int scale = pixelScale(pixelsPerVirtualPixel);
            int exact = find(level, scale, WHOLE, 0L);
            if (exact < 0 && !closed)
                request(this, level, scale);
            else if (exact >= 0 && states[exact] == BUILT) {
                lastFrames[exact] = frame;
                return geometries[exact];
            }

            int nearest = nearestBuilt(level, ceiling, scale);
            if (nearest < 0)
                nearest = nearestBuilt(level, PathDetail.MAX_LEVEL, scale);
            if (nearest < 0)
                nearest = nearestBuilt(level, ceiling, ANY_SCALE);
            if (nearest < 0)
                nearest = nearestBuilt(level, PathDetail.MAX_LEVEL, ANY_SCALE);
            if (nearest < 0)
                return null;
            lastFrames[nearest] = frame;
            ++nearestThisFrame;
            return geometries[nearest];
        }

        /*
         * The level built nearest to the level (at most the ceiling, else any), without asking it: for a renderer that
         * sees nothing of the document (culled); the level is asked only when none is built for the scale of the
         * surface (the strokes in virtual pixels give the reach by which it is culled)
         */
        public SVGGeometry drawBuilt(int level, int ceiling, int pixelsPerVirtualPixel) {
            if (dropped)
                return null;
            int scale = pixelScale(pixelsPerVirtualPixel);
            int nearest = nearestBuilt(level, ceiling, scale);
            if (nearest < 0)
                nearest = nearestBuilt(level, PathDetail.MAX_LEVEL, scale);
            if (nearest < 0)
                return draw(level, ceiling, pixelsPerVirtualPixel);
            lastFrames[nearest] = frame;
            return geometries[nearest];
        }

        // Asks the level without drawing it (a renderer prepared before its first draw)
        public void prepare(int level, int pixelsPerVirtualPixel) {
            int scale = pixelScale(pixelsPerVirtualPixel);
            if (!dropped && !closed && find(level, scale, WHOLE, 0L) < 0)
                request(this, level, scale);
        }

        /*
         * The geometry to draw now for a region: the level cropped to crop (user units of the root), the 3 x 3 cells of
         * 2^exponent units around the cell (cellX, cellY). Once built, the region itself; else, asked when missing
         * (once a level of the whole document is built for the same scale to be its reference, the fallback level asked
         * first while none is), the previous region of the renderer while the cache holds it and it covers view (the
         * box of the view, user units of the root), else draw(fallback, ceiling). Marks what it returns as drawn during
         * this frame.
         */
        public SVGGeometry drawRegion(int level, int exponent, int cellX, int cellY, PathCrop crop, PathCrop view,
                                      int fallback, int ceiling, int pixelsPerVirtualPixel, SVGGeometry previous) {
            if (dropped)
                return null;
            int scale = pixelScale(pixelsPerVirtualPixel);
            long cell = ((long) cellX << 32) | (cellY & 0xFFFFFFFFL);
            int exact = find(level, scale, exponent, cell);
            if (exact >= 0 && states[exact] == BUILT) {
                lastFrames[exact] = frame;
                return geometries[exact];
            }
            if (exact < 0 && !closed) {
                int reference = nearestBuilt(fallback, PathDetail.MAX_LEVEL, scale);
                if (reference >= 0)
                    request(this, level, scale, exponent, cell, new PathCrop().set(crop),
                            geometries[reference]);
                else
                    prepare(fallback, pixelsPerVirtualPixel);
            }
            // A previous region that does not cover the view (a cell beside, a coarser cell when zoomed out) would
            // leave a band of the view empty: the fallback level covers it all
            if (previous != null && Covers(previous.crop(), view)) {
                for (int slot = 0; slot < count; ++slot) {
                    if (geometries[slot] == previous && states[slot] == BUILT) {
                        lastFrames[slot] = frame;
                        ++nearestThisFrame;
                        return previous;
                    }
                }
            }
            return draw(fallback, ceiling, pixelsPerVirtualPixel);
        }

        // The state of a region ("built", "building", "failed"), null when not asked; on a surface of one pixel per
        // virtual pixel
        public String regionState(int level, int exponent, int cellX, int cellY) {
            int slot = find(level, 1, exponent, ((long) cellX << 32) | (cellY & 0xFFFFFFFFL));
            if (slot < 0)
                return null;
            return states[slot] == BUILT ? "built" : states[slot] == BUILDING ? "building" : "failed";
        }

        // Regions built, building or failed of this entry
        public int regionCount() {
            int regions = 0;
            for (int slot = 0; slot < count; ++slot) {
                if (exponents[slot] != WHOLE)
                    ++regions;
            }
            return regions;
        }

        // At least one level is built: something can be drawn
        public boolean isReady() {
            return nearestBuilt(0, PathDetail.MAX_LEVEL, ANY_SCALE) >= 0;
        }

        /*
         * The largest absolute coordinate of the document in user units of the root (its viewBox, then the boxes of the
         * levels built): PathDetail.maxLevel of it bounds the levels asked
         */
        public float extent() {
            return extent;
        }

        /*
         * The box of the document in user units of the root at out[0..3]: the box of a level built (nearly the same
         * at every level: SVGImageAim) for the scale of the surface (a clipped non-scaling stroke is as many times
         * wider), else for another one, its viewBox before any
         */
        public void box(int pixelsPerVirtualPixel, float[] out) {
            int scale = pixelScale(pixelsPerVirtualPixel);
            SVGGeometry boxed = null;
            for (int slot = 0; slot < count; ++slot) {
                if (states[slot] != BUILT || exponents[slot] != WHOLE || !geometries[slot].hasBox())
                    continue;
                if (scales[slot] == scale) {
                    boxed = geometries[slot];
                    break;
                }
                if (boxed == null)
                    boxed = geometries[slot];
            }
            if (boxed != null) {
                out[0] = boxed.minX();
                out[1] = boxed.minY();
                out[2] = boxed.maxX();
                out[3] = boxed.maxY();
                return;
            }
            out[0] = document.viewBoxX();
            out[1] = document.viewBoxY();
            out[2] = document.viewBoxX() + document.viewBoxWidth();
            out[3] = document.viewBoxY() + document.viewBoxHeight();
        }

        // The box of a level built widens the extent
        private void widenExtent(SVGGeometry geometry) {
            if (!geometry.hasBox())
                return;
            float largest = Math.max(Math.max(Math.abs(geometry.minX()), Math.abs(geometry.maxX())),
                    Math.max(Math.abs(geometry.minY()), Math.abs(geometry.maxY())));
            if (Float.isFinite(largest))
                extent = Math.max(extent, largest);
        }

        public boolean isBuilt(int level) {
            return built(level, 1) != null;
        }

        // The scales (pixelScale) of the levels of the whole document known, sorted
        public int[] pixelScales() {
            int[] sorted = new int[count];
            int known = 0;
            for (int slot = 0; slot < count; ++slot) {
                if (exponents[slot] == WHOLE)
                    sorted[known++] = scales[slot];
            }
            return Arrays.stream(sorted, 0, known).distinct().sorted().toArray();
        }

        // The levels of the whole document known (built, building or failed) for a scale, sorted
        public int[] levels(int pixelScale) {
            int[] sorted = new int[count];
            int known = 0;
            for (int slot = 0; slot < count; ++slot) {
                if (exponents[slot] == WHOLE && scales[slot] == pixelScale)
                    sorted[known++] = levels[slot];
            }
            sorted = Arrays.copyOf(sorted, known);
            Arrays.sort(sorted);
            return sorted;
        }

        // "built", "building" or "failed"; null for a level not asked for this scale
        public String state(int level, int pixelScale) {
            int slot = find(level, pixelScale, WHOLE, 0L);
            if (slot < 0)
                return null;
            return states[slot] == BUILT ? "built" : states[slot] == BUILDING ? "building" : "failed";
        }

        /*
         * The rows of the gradient table of a geometry of this entry, by local index of its gradients: null when it has
         * none, when the table was full (drawn in average colors), or for a geometry no longer held (a level dropped:
         * its rows stay unchanged until the end of the frame, but are no longer found here).
         */
        public int[] gradientRows(SVGGeometry geometry) {
            for (int slot = 0; slot < count; ++slot) {
                if (geometries[slot] == geometry)
                    return rows[slot];
            }
            return null;
        }

        // The geometry built at the level for a surface of these pixels per virtual pixel, null when none
        public SVGGeometry built(int level, int pixelsPerVirtualPixel) {
            int slot = find(level, pixelScale(pixelsPerVirtualPixel), WHOLE, 0L);
            return slot >= 0 && states[slot] == BUILT ? geometries[slot] : null;
        }

        public long bytes() {
            long total = 0;
            for (int slot = 0; slot < count; ++slot) {
                if (states[slot] == BUILT)
                    total += geometries[slot].bytes();
            }
            return total;
        }

        // The nearest level built for the scale (ANY_SCALE: for any) at most the ceiling, the finer one between two as
        // near; -1 when none
        private int nearestBuilt(int level, int ceiling, int scale) {
            int best = -1;
            long bestDistance = Long.MAX_VALUE;
            for (int slot = 0; slot < count; ++slot) {
                if (states[slot] != BUILT || exponents[slot] != WHOLE || levels[slot] > ceiling
                        || (scale != ANY_SCALE && scales[slot] != scale))
                    continue;
                long distance = Math.abs((long) levels[slot] - level);
                if (distance < bestDistance || (distance == bestDistance && levels[slot] > levels[best])) {
                    best = slot;
                    bestDistance = distance;
                }
            }
            return best;
        }

        private int find(int level, int scale, int exponent, long cell) {
            for (int slot = 0; slot < count; ++slot) {
                if (levels[slot] == level && scales[slot] == scale && exponents[slot] == exponent
                        && cells[slot] == cell)
                    return slot;
            }
            return -1;
        }

        private void add(int level, int scale, int exponent, long cell, PathCrop crop) {
            if (count == levels.length) {
                int capacity = count * 2;
                levels = Arrays.copyOf(levels, capacity);
                scales = Arrays.copyOf(scales, capacity);
                exponents = Arrays.copyOf(exponents, capacity);
                cells = Arrays.copyOf(cells, capacity);
                crops = Arrays.copyOf(crops, capacity);
                geometries = Arrays.copyOf(geometries, capacity);
                rows = Arrays.copyOf(rows, capacity);
                lastFrames = Arrays.copyOf(lastFrames, capacity);
                states = Arrays.copyOf(states, capacity);
            }
            levels[count] = level;
            scales[count] = scale;
            exponents[count] = exponent;
            cells[count] = cell;
            crops[count] = crop;
            geometries[count] = null;
            rows[count] = null;
            lastFrames[count] = frame;
            states[count] = BUILDING;
            ++count;
        }

        private void remove(int slot) {
            --count;
            levels[slot] = levels[count];
            scales[slot] = scales[count];
            exponents[slot] = exponents[count];
            cells[slot] = cells[count];
            crops[slot] = crops[count];
            geometries[slot] = geometries[count];
            rows[slot] = rows[count];
            lastFrames[slot] = lastFrames[count];
            states[slot] = states[count];
            geometries[count] = null;
            rows[count] = null;
            crops[count] = null;
        }

        private void clear() {
            Arrays.fill(geometries, 0, count, null);
            Arrays.fill(crops, 0, count, null);
            Arrays.fill(rows, 0, count, null);
            count = 0;
        }
    }
}
