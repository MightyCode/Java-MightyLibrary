package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.Arrays;
import java.util.List;

/**
 * Fills polylines (every subpath closed) under a fill rule: triangles without overlap, the outline of the filled area
 * on its real edges, any crossing, overlap, hole or nesting resolved. Three steps: the edges are cut at their
 * crossings (a grid of cells tests only neighbor edges, in a crowded cell only those that overlap along an axis),
 * then the faces of the planar graph they make are kept by their winding number and the rule, their edges gathered
 * into outer edges and holes, and each outer edge with its holes is cut into ears, the holes joined by bridges. A
 * single closed subpath that touches nothing goes straight to the ears.
 * <p>
 * {@link #fillClipped} fills the intersection of the polylines with regions (clips) in the same graph: each edge and
 * each face keeps a winding number per path, and a face is filled when it is inside every path under the rule of
 * that path. The outline is then the one of the intersection.
 * <p>
 * The points are rounded to a grid (a sixteenth of the flattening tolerance, or for a polygon given exactly a power
 * of ten at most a millionth of its size, which holds its whole and short decimal coordinates) and every test on the
 * grid is exact: the result does not depend on the machine, never has a flipped or flat triangle, and is the same at
 * each call. Beyond {@link #MAX_POINTS} points, a million edges once cut at the crossings, so many long edges
 * across the path that its search grid would hold more than sixteen million entries, or so many edges in one place
 * that a search would test more than two billion pairs of them, nothing is filled and a WARNING
 * names the path (the fill methods then return false, {@link #refusalCount()} counts it); a WARNING also names a
 * path whose crossings are not all resolved after a few passes of cuts (its fill may then be wrong).
 * <p>
 * Reusable and allocation-free once its arrays have grown to the size of the paths; not thread-safe: one per thread or
 * per renderer.
 */
public final class PathTessellator {
    /** Most points of the polylines filled; beyond them the fill is dropped with a WARNING. */
    public static final int MAX_POINTS = 200_000;

    private static final double GRID_PER_TOLERANCE = 16;
    private static final double EXACT_GRID = 1e-6;
    // Largest coordinate on the grid: every product of the exact tests fits a long, every earcut test a double
    private static final double MAX_GRID_EXTENT = 1 << 25;
    private static final int MAX_SPLIT_PASSES = 8;
    // Most edges once cut at the crossings: beyond them the fill is dropped with a WARNING
    private static final int MAX_CUT_EDGES = 1_000_000;
    // Cuts found between two merges of the repeated ones, once the search has reached MAX_CUT_EDGES
    private static final int CUTS_PER_MERGE = MAX_CUT_EDGES / 2;
    // Most pairs of edges tested by one pass (about 5 ns each, 15 when they meet): many edges in a few cells would
    // otherwise take minutes; beyond them the fill is dropped with a WARNING
    private static final long MAX_PAIRS = 2_000_000_000L;
    // A cell of this many edges or more is swept: its edges sorted along an axis, only those that overlap on it tested
    private static final int SWEEP_MIN = 64;
    private static final int MAX_CELLS_PER_SIDE = 1024;
    // Most entries of the edges in the cells of the grid (an edge in every cell it passes through): long edges across
    // the grid would otherwise ask for gigabytes before any other bound; beyond them the fill is dropped with a WARNING
    private static final long MAX_CELL_ENTRIES = 16L * MAX_CUT_EDGES;

    private final FillGeometry output = new FillGeometry();
    private final Earcut earcut = new Earcut();

    // Fills dropped beyond a bound since its creation, why the last one was, and whether a refusal is warned
    private int refusalCount;
    private String lastRefusal;
    private boolean warnRefusals = true;

    private double originX, originY, grid;
    private int subpathsLoaded;

    // Sources: the filled polylines (0), then each clip; a winding number per source on every edge and face
    private int sourceCount = 1;
    private EFillRule[] sourceRules = new EFillRule[1];
    private int[] rayWinding = new int[1];

    // Directed edges on the grid, each of winding +1 from its point 0 to its point 1 for its source
    private int edgeCount;
    private int[] ex0 = new int[64], ey0 = new int[64], ex1 = new int[64], ey1 = new int[64], esrc = new int[64];
    private boolean[] es0 = new boolean[64], es1 = new boolean[64];
    private int[] nx0 = new int[64], ny0 = new int[64], nx1 = new int[64], ny1 = new int[64], nsrc = new int[64];
    private boolean[] ns0 = new boolean[64], ns1 = new boolean[64];
    // The vertices of each edge and its direction, (lo << 33) | (hi << 1) | (1 when it goes from hi to lo)
    private long[] edgePair = new long[64];
    // The graph vertices of the point 0 and the point 1 of each edge
    private int[] edgeFrom = new int[64], edgeTo = new int[64];

    // Points where an edge must be cut; an edge is cut several times at one point (each edge through it, each cell where
    // two edges meet) until mergeSplits
    private int splitCount;
    private int[] splitEdge = new int[16], splitX = new int[16], splitY = new int[16];
    private int[] splitStart = new int[65], splitOrder = new int[16];
    // The last cut added to each edge; may be the one of a pass or a merge before (compared to the edge when read)
    private int[] lastSplit = new int[64];
    // Hash table of the cuts kept by mergeSplits: the index of a cut + 1, 0 when free
    private int[] splitTable = new int[64];

    // Cells of the grid of edges
    private int[] cellStart = new int[2], cellEdges = new int[64];
    private int cellsX, cellsY;
    private long cellWidth, cellHeight;
    // For each cell of SWEEP_MIN edges or more, whether its edges are sorted along y (else along x)
    private boolean[] cellAlongY = new boolean[1];
    // Whether the cells of the last pass gave more than MAX_PAIRS pairs of edges to test (none tested)
    private boolean tooManyPairs;
    // Entries counted by the first pass of buildCells, and whether they went beyond MAX_CELL_ENTRIES (nothing placed)
    private long cellEntries;
    private boolean cellsTooFull;

    // Planar graph: vertices sorted by x then y, undirected edges with their winding from lo to hi
    private long[] keys = new long[128];
    // Radix sort of the keys from RADIX_SORT_MIN (sortKeys): its second buffer and the counts of one byte
    private static final int RADIX_SORT_MIN = 44;
    private long[] sortBuffer = new long[0];
    private final int[] radixCounts = new int[256];
    private int vertexCount;
    private int[] vx = new int[64], vy = new int[64];
    private boolean[] vSmooth = new boolean[64];
    private int graphEdgeCount;
    // gWinding[e * sourceCount + s]: the winding of edge e from lo to hi for the source s
    private int[] gLo = new int[64], gHi = new int[64], gWinding = new int[64];
    // Half-edges: 2 e from lo to hi, 2 e + 1 back; the outgoing ones of each vertex in counter-clockwise order
    private int[] outStart = new int[65], outgoing = new int[128], position = new int[128];
    // cycleWinding[c * sourceCount + s]: the winding of the face of cycle c for the source s
    private int[] cycleOf = new int[128], cycleFirst = new int[64], cycleWinding = new int[64];
    private boolean[] cycleKnown = new boolean[64], cycleFilled = new boolean[64];
    private int cycleCount;
    private int[] parent = new int[64], componentOuter = new int[64], queue = new int[64];
    // Edges already counted by the ray of windingAt: the stamp of its last call
    private int[] edgeStamp = new int[64];
    private int stamp;
    private boolean[] boundary = new boolean[128], visited = new boolean[128];

    // Boundary cycles of the filled area: their vertices, bounds and twice their area
    private int ringCount;
    private int[] ringStart = new int[9], ringVertices = new int[64], ringOwner = new int[8];
    private long[] ringArea = new long[8];
    private int[] ringMinX = new int[8], ringMinY = new int[8], ringMaxX = new int[8], ringMaxY = new int[8];

    // Input of earcut and the vertex of the output of each graph vertex
    private double[] polygon = new double[128];
    private int[] polygonVertex = new int[64], holeStarts = new int[8], outputVertex = new int[64];
    private int[] holeFirst = new int[9], holeList = new int[8];

    /** Fills a polygon given exactly (no flattening tolerance) under the rule, into the geometry of this tessellator. */
    public FillGeometry fill(Polylines polylines, EFillRule rule) {
        fill(polylines, rule, 0, null, output);
        return output;
    }

    /**
     * Fills the polylines under the rule into the geometry of this tessellator, valid until its next call.
     *
     * @param tolerance the flattening tolerance of the polylines (their points are rounded to a sixteenth of it), or
     *                  0 for a polygon given exactly
     * @param name      what the WARNINGs of the fill name, or {@code null}
     */
    public FillGeometry fill(Polylines polylines, EFillRule rule, float tolerance, String name) {
        fill(polylines, rule, tolerance, name, output);
        return output;
    }

    /**
     * Fills the polylines under the rule into {@code out}, cleared first.
     *
     * @param tolerance the flattening tolerance of the polylines (their points are rounded to a sixteenth of it), or
     *                  0 for a polygon given exactly
     * @param name      what the WARNINGs of the fill name, or {@code null}
     * @return false when the fill was dropped beyond a bound ({@link #lastRefusal()}), {@code out} then empty
     */
    public boolean fill(Polylines polylines, EFillRule rule, float tolerance, String name, FillGeometry out) {
        if (polylines == null || rule == null || out == null)
            throw new IllegalArgumentException("The polylines, the rule and the geometry of a fill can't be null");
        return run(polylines, rule, null, tolerance, name, out);
    }

    /**
     * Fills the part of the polylines under the rule that is inside every clip, into {@code out}, cleared first: the
     * triangles and the outline of the intersection. The clips are in the units of the polylines and flattened at the
     * same tolerance; an empty list fills as {@link #fill(Polylines, EFillRule, float, String, FillGeometry)} does,
     * and a clip that encloses nothing (no closed subpath of an area) leaves nothing filled. The points of the clips
     * count in {@link #MAX_POINTS}.
     *
     * @param tolerance the flattening tolerance of the polylines and of the clips (their points are rounded to a
     *                  sixteenth of it), or 0 for polygons given exactly
     * @param name      what the WARNINGs of the fill name, or {@code null}
     * @return false when the fill was dropped beyond a bound ({@link #lastRefusal()}), {@code out} then empty
     */
    public boolean fillClipped(Polylines polylines, EFillRule rule, List<PathRegion> clips, float tolerance,
                            String name, FillGeometry out) {
        if (polylines == null || rule == null || clips == null || out == null)
            throw new IllegalArgumentException("The polylines, the rule, the clips and the geometry of a fill can't "
                    + "be null");
        for (int c = 0; c < clips.size(); c++) {
            if (clips.get(c) == null)
                throw new IllegalArgumentException("A clip of a fill can't be null");
        }
        return run(polylines, rule, clips, tolerance, name, out);
    }

    /**
     * Whether a fill dropped beyond a bound gives a WARNING (the default); a caller that reports the refusal itself
     * (once, rather than at each frame) turns it off and reads {@link #refusalCount()}.
     */
    public void setWarnRefusals(boolean warn) {
        warnRefusals = warn;
    }

    /**
     * Fills dropped beyond a bound since this tessellator was created ({@link #MAX_POINTS}, the edges once cut, the
     * entries of the grid, the pairs of edges to test): a caller compares it before and after its fills, those made for it included.
     */
    public int refusalCount() {
        return refusalCount;
    }

    /** Why the last fill dropped beyond a bound was, as its WARNING says; {@code null} when none was. */
    public String lastRefusal() {
        return lastRefusal;
    }

    // A fill dropped beyond a bound: counted, warned unless the caller reports it
    private boolean refuse(String message) {
        ++refusalCount;
        lastRefusal = message;
        if (warnRefusals)
            Logger.Warn(Logger.CATEGORY_GL, message);
        return false;
    }

    private boolean run(Polylines polylines, EFillRule rule, List<PathRegion> clips, float tolerance,
                     String name, FillGeometry out) {
        if (!(tolerance >= 0) || Float.isInfinite(tolerance))
            throw new IllegalArgumentException("The tolerance of a fill must be 0 or above and finite: " + tolerance);
        out.clear();
        int clipCount = clips == null ? 0 : clips.size();
        int points = polylines.pointCount();
        for (int c = 0; c < clipCount; c++)
            points += clips.get(c).polylines().pointCount();
        if (points > MAX_POINTS)
            return refuse("The fill of " + (name != null ? name : "a path") + " has " + points
                    + " points once flattened, more than " + MAX_POINTS + ": not filled");
        sourceCount = 1 + clipCount;
        if (sourceRules.length < sourceCount) {
            sourceRules = new EFillRule[sourceCount];
            rayWinding = new int[sourceCount];
        }
        sourceRules[0] = rule;
        for (int c = 0; c < clipCount; c++)
            sourceRules[c + 1] = clips.get(c).rule();
        if (!load(polylines, clips, tolerance))
            return true;

        // Cut until no edge crosses another; the cells of the grid are then those of the final edges (windingAt)
        boolean split = false;
        int passes = 0;
        while (findSplits()) {
            if (cellsTooFull)
                return refuse("The fill of " + (name != null ? name : "a path") + " would put more than "
                        + MAX_CELL_ENTRIES + " edges in the cells of its grid (long edges across it): not filled");
            if (tooManyPairs)
                return refuse("The fill of " + (name != null ? name : "a path") + " would test more than "
                        + MAX_PAIRS + " pairs of edges for crossings (too many edges in one place): not filled");
            if (passes == MAX_SPLIT_PASSES) {
                Logger.Warn(Logger.CATEGORY_GL, "The fill of " + (name != null ? name : "a path")
                        + " still has crossings after " + MAX_SPLIT_PASSES + " passes of cuts: it may be wrong");
                break;
            }
            // Each cut adds an edge: the search of a pass stops at the bound, whatever the passes before it made
            if (tooManyCuts())
                return refuse("The fill of " + (name != null ? name : "a path") + " would have more than "
                        + MAX_CUT_EDGES + " edges once cut at its crossings: not filled");
            applySplits();
            split = true;
            passes++;
        }

        if (!split && sourceCount == 1 && subpathsLoaded == 1 && fillSimpleRing(out))
            return true;
        buildGraph();
        if (graphEdgeCount == 0)
            return true;
        traceFaces();
        windFaces();
        traceBoundary();
        assignHoles();
        triangulateRings(out);
        return true;
    }

    // ---- Loading: the points rounded to the grid, an edge for each pair of different consecutive points ----

    // Every source on one grid, over the bounds of them all; false when nothing can be filled: a source encloses no
    // area or the bounds of the sources have no common area
    private boolean load(Polylines polylines, List<PathRegion> clips, float tolerance) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        // The intersection of the bounds of the sources
        double commonMinX = Double.NEGATIVE_INFINITY, commonMinY = Double.NEGATIVE_INFINITY;
        double commonMaxX = Double.POSITIVE_INFINITY, commonMaxY = Double.POSITIVE_INFINITY;
        for (int source = 0; source < sourceCount; source++) {
            Polylines lines = source == 0 ? polylines : clips.get(source - 1).polylines();
            double sMinX = Double.POSITIVE_INFINITY, sMinY = Double.POSITIVE_INFINITY;
            double sMaxX = Double.NEGATIVE_INFINITY, sMaxY = Double.NEGATIVE_INFINITY;
            for (int s = 0; s < lines.subpathCount(); s++) {
                if (lines.pointCount(s) < 3)
                    continue;
                int first = lines.start(s);
                for (int i = first; i < first + lines.pointCount(s); i++) {
                    sMinX = Math.min(sMinX, lines.x(i));
                    sMinY = Math.min(sMinY, lines.y(i));
                    sMaxX = Math.max(sMaxX, lines.x(i));
                    sMaxY = Math.max(sMaxY, lines.y(i));
                }
            }
            minX = Math.min(minX, sMinX);
            minY = Math.min(minY, sMinY);
            maxX = Math.max(maxX, sMaxX);
            maxY = Math.max(maxY, sMaxY);
            commonMinX = Math.max(commonMinX, sMinX);
            commonMinY = Math.max(commonMinY, sMinY);
            commonMaxX = Math.min(commonMaxX, sMaxX);
            commonMaxY = Math.min(commonMaxY, sMaxY);
        }
        if (sourceCount > 1 && (!(commonMinX < commonMaxX) || !(commonMinY < commonMaxY)))
            return false;
        double extent = Math.max(maxX - minX, maxY - minY);
        if (!(extent > 0) || Double.isInfinite(extent))
            return false;
        // A polygon given exactly: a power of ten at most a millionth of its size, and an origin on it, so that its
        // whole or short decimal coordinates are on the grid (points rounded off their lines cut each other in cascade)
        grid = tolerance > 0 ? tolerance / GRID_PER_TOLERANCE
                : Math.pow(10, Math.floor(Math.log10(Math.hypot(maxX - minX, maxY - minY) * EXACT_GRID)));
        if (extent / grid > MAX_GRID_EXTENT)
            grid = extent / MAX_GRID_EXTENT;
        originX = Math.floor(minX / grid) * grid;
        originY = Math.floor(minY / grid) * grid;

        edgeCount = 0;
        subpathsLoaded = 0;
        for (int source = 0; source < sourceCount; source++) {
            Polylines lines = source == 0 ? polylines : clips.get(source - 1).polylines();
            int sourceFirstEdge = edgeCount;
            for (int s = 0; s < lines.subpathCount(); s++) {
                int count = lines.pointCount(s);
                if (count < 3)
                    continue;
                int first = lines.start(s);
                int edgesBefore = edgeCount;
                for (int i = 0; i < count; i++) {
                    int a = first + i;
                    int b = first + (i + 1) % count;
                    int ax = snapX(lines.x(a)), ay = snapY(lines.y(a));
                    int bx = snapX(lines.x(b)), by = snapY(lines.y(b));
                    if (ax != bx || ay != by)
                        addEdge(ax, ay, bx, by, lines.isSmooth(a), lines.isSmooth(b), source);
                }
                if (edgeCount > edgesBefore)
                    subpathsLoaded++;
            }
            if (edgeCount - sourceFirstEdge < 2)
                return false;
        }
        return true;
    }

    private int snapX(float x) {
        return (int) Math.round((x - originX) / grid);
    }

    private int snapY(float y) {
        return (int) Math.round((y - originY) / grid);
    }

    private float unsnapX(int x) {
        return (float) (originX + x * grid);
    }

    private float unsnapY(int y) {
        return (float) (originY + y * grid);
    }

    private void addEdge(int x0, int y0, int x1, int y1, boolean smooth0, boolean smooth1, int source) {
        if (edgeCount == ex0.length) {
            int capacity = edgeCount * 2;
            ex0 = Arrays.copyOf(ex0, capacity);
            ey0 = Arrays.copyOf(ey0, capacity);
            ex1 = Arrays.copyOf(ex1, capacity);
            ey1 = Arrays.copyOf(ey1, capacity);
            esrc = Arrays.copyOf(esrc, capacity);
            es0 = Arrays.copyOf(es0, capacity);
            es1 = Arrays.copyOf(es1, capacity);
        }
        ex0[edgeCount] = x0;
        ey0[edgeCount] = y0;
        ex1[edgeCount] = x1;
        ey1[edgeCount] = y1;
        esrc[edgeCount] = source;
        es0[edgeCount] = smooth0;
        es1[edgeCount] = smooth1;
        edgeCount++;
    }

    // ---- Step 1: the edges cut where they cross, touch or overlap ----

    private static int orientation(long ax, long ay, long bx, long by, long px, long py) {
        return Long.signum((bx - ax) * (py - ay) - (by - ay) * (px - ax));
    }

    // True when the cuts to make were found (the splits); stops when they would make more than MAX_CUT_EDGES edges
    // (tooManyCuts), the cuts of an edge at one point counted once, without keeping the others; also true, with
    // cellsTooFull, when the grid would hold more than MAX_CELL_ENTRIES entries (no cell built), and with tooManyPairs,
    // when its cells would give more than MAX_PAIRS pairs to test (none tested)
    private boolean findSplits() {
        splitCount = 0;
        tooManyPairs = false;
        if (!buildCells())
            return true;
        int cells = cellsX * cellsY;
        if (sortFullCells(cells) > MAX_PAIRS) {
            tooManyPairs = true;
            return true;
        }
        if (lastSplit.length < edgeCount)
            lastSplit = new int[Math.max(edgeCount, lastSplit.length * 2)];
        int mergeAt = MAX_CUT_EDGES - edgeCount;
        for (int cell = 0; cell < cells; cell++) {
            int from = cellStart[cell];
            int to = cellStart[cell + 1];
            boolean swept = to - from >= SWEEP_MIN;
            boolean alongY = swept && cellAlongY[cell];
            for (int i = from; i < to; i++) {
                int e = cellEdges[i];
                int end = swept ? maxAlong(e, alongY) : 0;
                for (int j = i + 1; j < to; j++) {
                    if (swept && minAlong(cellEdges[j], alongY) > end)
                        break;
                    testPair(e, cellEdges[j]);
                    if (splitCount > mergeAt) {
                        mergeSplits();
                        if (tooManyCuts())
                            return true;
                        mergeAt = splitCount + CUTS_PER_MERGE;
                    }
                }
            }
        }
        mergeSplits();
        return splitCount > 0;
    }

    // Sorts the edges of the cells to sweep; the pairs of edges the cells give to test (the count stops past MAX_PAIRS)
    private long sortFullCells(int cells) {
        if (cellAlongY.length < cells)
            cellAlongY = new boolean[cells];
        long pairs = 0;
        for (int cell = 0; cell < cells && pairs <= MAX_PAIRS; cell++) {
            int from = cellStart[cell], to = cellStart[cell + 1];
            long edges = to - from;
            if (edges < SWEEP_MIN) {
                pairs += edges * (edges - 1) / 2;
                continue;
            }
            boolean alongY = overlapAlong(cell, true) < overlapAlong(cell, false);
            cellAlongY[cell] = alongY;
            pairs += sortCell(from, to, alongY);
        }
        return pairs;
    }

    private int minAlong(int e, boolean alongY) {
        return alongY ? Math.min(ey0[e], ey1[e]) : Math.min(ex0[e], ex1[e]);
    }

    private int maxAlong(int e, boolean alongY) {
        return alongY ? Math.max(ey0[e], ey1[e]) : Math.max(ex0[e], ex1[e]);
    }

    // How much the edges of a cell overlap on an axis: the mean length of their parts in the cell over the length they
    // all cover there (1: each one all along it, near 0: short ones after one another)
    private double overlapAlong(int cell, boolean alongY) {
        long cellFrom = alongY ? cell / cellsX * cellHeight : cell % cellsX * cellWidth;
        long cellTo = cellFrom + (alongY ? cellHeight : cellWidth);
        long lowest = cellTo, highest = cellFrom, sum = 0;
        int from = cellStart[cell], to = cellStart[cell + 1];
        for (int i = from; i < to; i++) {
            long low = Math.max(cellFrom, minAlong(cellEdges[i], alongY));
            long high = Math.min(cellTo, maxAlong(cellEdges[i], alongY));
            // A cell a segment only passes beside (registerEdge takes a row more)
            if (low > high)
                continue;
            lowest = Math.min(lowest, low);
            highest = Math.max(highest, high);
            sum += high - low;
        }
        return highest > lowest ? (double) sum / (highest - lowest) / (to - from) : 1;
    }

    // Sorts the edges of a cell by their start along an axis; the pairs of them that overlap on it
    private long sortCell(int from, int to, boolean alongY) {
        int count = to - from;
        ensureKeys(count);
        for (int i = 0; i < count; i++) {
            int e = cellEdges[from + i];
            keys[i] = ((long) minAlong(e, alongY) << 32) | e;
        }
        sortKeys(count);
        long pairs = 0;
        for (int i = 0; i < count; i++) {
            int e = (int) keys[i];
            cellEdges[from + i] = e;
            // The edges after it that start at its end or before
            long end = ((long) maxAlong(e, alongY) << 32) | 0xFFFFFFFFL;
            int low = i + 1, high = count;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (keys[middle] <= end)
                    low = middle + 1;
                else
                    high = middle;
            }
            pairs += low - i - 1;
        }
        return pairs;
    }

    private boolean tooManyCuts() {
        return edgeCount + splitCount > MAX_CUT_EDGES;
    }

    // False, with cellsTooFull, when the edges would make more than MAX_CELL_ENTRIES entries: nothing is placed, and
    // the count stops past the bound (an edge adds at most MAX_CELLS_PER_SIDE squared)
    private boolean buildCells() {
        int maxX = 0, maxY = 0;
        for (int e = 0; e < edgeCount; e++) {
            maxX = Math.max(maxX, Math.max(ex0[e], ex1[e]));
            maxY = Math.max(maxY, Math.max(ey0[e], ey1[e]));
        }
        int side = (int) Math.min(MAX_CELLS_PER_SIDE, Math.max(1, Math.ceil(Math.sqrt(edgeCount))));
        cellsX = side;
        cellsY = side;
        cellWidth = (long) maxX / side + 1;
        cellHeight = (long) maxY / side + 1;
        int cells = cellsX * cellsY;
        if (cellStart.length < cells + 1)
            cellStart = new int[cells + 1];
        Arrays.fill(cellStart, 0, cells + 1, 0);
        // Counted, then placed: cellStart[c + 1] counts first
        cellEntries = 0;
        for (int e = 0; e < edgeCount; e++) {
            registerEdge(e, false);
            if (cellEntries > MAX_CELL_ENTRIES) {
                cellsTooFull = true;
                return false;
            }
        }
        cellsTooFull = false;
        for (int c = 0; c < cells; c++)
            cellStart[c + 1] += cellStart[c];
        int total = cellStart[cells];
        if (cellEdges.length < total)
            cellEdges = new int[Math.max(total, cellEdges.length * 2)];
        // Placed from the end of each cell backward: cellStart[c + 1] goes down to the start of the cell
        for (int e = edgeCount - 1; e >= 0; e--)
            registerEdge(e, true);
        // cellStart[c + 1] is now the start of cell c: shifted back by one
        System.arraycopy(cellStart, 1, cellStart, 0, cells);
        cellStart[cells] = total;
        return true;
    }

    // The cells a segment passes through (a row more on each side of its rows in each column)
    private void registerEdge(int e, boolean place) {
        int column0 = (int) (Math.min(ex0[e], ex1[e]) / cellWidth);
        int column1 = (int) (Math.max(ex0[e], ex1[e]) / cellWidth);
        for (int column = column0; column <= column1; column++) {
            int row0 = firstRow(e, column);
            int row1 = lastRow(e, column);
            if (!place)
                cellEntries += Math.max(0, row1 - row0 + 1);
            for (int row = row0; row <= row1; row++) {
                int cell = row * cellsX + column;
                if (place)
                    cellEdges[--cellStart[cell + 1]] = e;
                else
                    cellStart[cell + 1]++;
            }
        }
    }

    // The first row of a segment in a column it passes through
    private int firstRow(int e, int column) {
        if (ex0[e] == ex1[e])
            return (int) (Math.min(ey0[e], ey1[e]) / cellHeight);
        double y = Math.min(yAtLeft(e, column), yAtRight(e, column));
        return Math.max(0, (int) Math.floor(y / cellHeight) - 1);
    }

    private int lastRow(int e, int column) {
        if (ex0[e] == ex1[e])
            return (int) (Math.max(ey0[e], ey1[e]) / cellHeight);
        double y = Math.max(yAtLeft(e, column), yAtRight(e, column));
        return Math.min(cellsY - 1, (int) Math.floor(y / cellHeight) + 1);
    }

    // The y of a segment, not vertical, where it enters a column (or starts in it), from the left
    private double yAtLeft(int e, int column) {
        return yAt(e, Math.max(Math.min(ex0[e], ex1[e]), column * cellWidth));
    }

    private double yAtRight(int e, int column) {
        return yAt(e, Math.min(Math.max(ex0[e], ex1[e]), (column + 1) * cellWidth));
    }

    private double yAt(int e, double x) {
        // From its left end, whatever its direction
        boolean leftFirst = ex0[e] <= ex1[e];
        long x0 = leftFirst ? ex0[e] : ex1[e], y0 = leftFirst ? ey0[e] : ey1[e];
        long x1 = leftFirst ? ex1[e] : ex0[e], y1 = leftFirst ? ey1[e] : ey0[e];
        return y0 + (x - x0) * ((double) (y1 - y0) / (x1 - x0));
    }

    private void testPair(int e, int f) {
        int a0x = ex0[e], a0y = ey0[e], a1x = ex1[e], a1y = ey1[e];
        int b0x = ex0[f], b0y = ey0[f], b1x = ex1[f], b1y = ey1[f];
        if (Math.max(a0x, a1x) < Math.min(b0x, b1x) || Math.max(b0x, b1x) < Math.min(a0x, a1x)
                || Math.max(a0y, a1y) < Math.min(b0y, b1y) || Math.max(b0y, b1y) < Math.min(a0y, a1y))
            return;
        int o1 = orientation(a0x, a0y, a1x, a1y, b0x, b0y);
        int o2 = orientation(a0x, a0y, a1x, a1y, b1x, b1y);
        if (o1 == 0 && o2 == 0) {
            // On one line: each cut where the other one ends inside it
            if (strictlyInside(a0x, a0y, a1x, a1y, b0x, b0y))
                addSplit(e, b0x, b0y);
            if (strictlyInside(a0x, a0y, a1x, a1y, b1x, b1y))
                addSplit(e, b1x, b1y);
            if (strictlyInside(b0x, b0y, b1x, b1y, a0x, a0y))
                addSplit(f, a0x, a0y);
            if (strictlyInside(b0x, b0y, b1x, b1y, a1x, a1y))
                addSplit(f, a1x, a1y);
            return;
        }
        int o3 = orientation(b0x, b0y, b1x, b1y, a0x, a0y);
        int o4 = orientation(b0x, b0y, b1x, b1y, a1x, a1y);
        if (o1 * o2 < 0 && o3 * o4 < 0) {
            // Crossing inside both: its exact point rounded to the grid, the same whatever the edges crossing there
            long dax = (long) a1x - a0x, day = (long) a1y - a0y;
            long dbx = (long) b1x - b0x, dby = (long) b1y - b0y;
            long denominator = dax * dby - day * dbx;
            long numerator = ((long) b0x - a0x) * dby - ((long) b0y - a0y) * dbx;
            if (denominator < 0) {
                denominator = -denominator;
                numerator = -numerator;
            }
            int px = roundCrossing(a0x, numerator, dax, denominator);
            int py = roundCrossing(a0y, numerator, day, denominator);
            if (!(px == a0x && py == a0y) && !(px == a1x && py == a1y))
                addSplit(e, px, py);
            if (!(px == b0x && py == b0y) && !(px == b1x && py == b1y))
                addSplit(f, px, py);
            return;
        }
        // An end of one on the other, or nearer to it than a unit of the grid (rounded points of edges that were
        // on one line are no longer exactly on it: the edge goes through the point, as in snap rounding)
        if (nearInside(a0x, a0y, a1x, a1y, b0x, b0y))
            addSplit(e, b0x, b0y);
        if (nearInside(a0x, a0y, a1x, a1y, b1x, b1y))
            addSplit(e, b1x, b1y);
        if (nearInside(b0x, b0y, b1x, b1y, a0x, a0y))
            addSplit(f, a0x, a0y);
        if (nearInside(b0x, b0y, b1x, b1y, a1x, a1y))
            addSplit(f, a1x, a1y);
    }

    // A point beside the segment between its ends (not one of them) whose pixel the segment passes through: the open
    // square of a unit of the grid around it (its hot pixel, as in snap rounding). A segment only grazing a corner of
    // the square leaves it out: a wider reach, such as a unit around the point, cuts a diagonal through both
    // neighbours across it, in zigzag, and the zigzags cut each other again at each pass
    private static boolean nearInside(long ax, long ay, long bx, long by, long px, long py) {
        long dx = bx - ax, dy = by - ay;
        long along = (px - ax) * dx + (py - ay) * dy;
        if (along <= 0 || along >= dx * dx + dy * dy)
            return false;
        // Doubled: the square is (2p - 1, 2p + 1) on each axis, the ends even
        long x0 = 2 * ax, y0 = 2 * ay, x1 = 2 * bx, y1 = 2 * by;
        long cx = 2 * px, cy = 2 * py;
        if (Math.max(x0, x1) <= cx - 1 || Math.min(x0, x1) >= cx + 1
                || Math.max(y0, y1) <= cy - 1 || Math.min(y0, y1) >= cy + 1)
            return false;
        // Separated by the line of the segment when no corner of the square is strictly on each side
        int below = 0, above = 0;
        for (int corner = 0; corner < 4; corner++) {
            long qx = cx + ((corner & 1) == 0 ? -1 : 1);
            long qy = cy + ((corner & 2) == 0 ? -1 : 1);
            int side = orientation(x0, y0, x1, y1, qx, qy);
            if (side < 0)
                below++;
            else if (side > 0)
                above++;
        }
        return below > 0 && above > 0;
    }

    // base + numerator * delta / denominator (denominator above 0, result at 0 or above) rounded half up. The double
    // is off by 1e-8 at most: away from a half, it rounds as the exact value does; near a half, exact arithmetic
    static int roundCrossing(long base, long numerator, long delta, long denominator) {
        double approximate = base + (double) numerator * delta / denominator;
        long below = (long) Math.floor(approximate);
        if (Math.abs(approximate - below - 0.5) > 1e-6)
            return (int) Math.round(approximate);
        // The exact value minus the half, times 2 denominator: both products may pass a long (2^77), but the value is
        // within 2e-6 of the half, so their difference is under 2^34 and exact once they wrapped
        long overHalf = 2 * numerator * delta - (2 * (below - base) + 1) * denominator;
        return (int) (overHalf >= 0 ? below + 1 : below);
    }

    // A point on the line of the segment strictly between its ends
    private static boolean strictlyInside(long ax, long ay, long bx, long by, long px, long py) {
        if (orientation(ax, ay, bx, by, px, py) != 0)
            return false;
        long dx = bx - ax, dy = by - ay;
        return (px - ax) * dx + (py - ay) * dy > 0 && (px - bx) * -dx + (py - by) * -dy > 0;
    }

    private void addSplit(int edge, int x, int y) {
        // Many edges through one point follow each other: the point kept once without waiting for mergeSplits
        int last = lastSplit[edge];
        if (last < splitCount && splitEdge[last] == edge && splitX[last] == x && splitY[last] == y)
            return;
        if (splitCount == splitEdge.length) {
            int capacity = splitCount * 2;
            splitEdge = Arrays.copyOf(splitEdge, capacity);
            splitX = Arrays.copyOf(splitX, capacity);
            splitY = Arrays.copyOf(splitY, capacity);
        }
        splitEdge[splitCount] = edge;
        splitX[splitCount] = x;
        splitY[splitCount] = y;
        lastSplit[edge] = splitCount++;
    }

    // The cuts of an edge at the same point kept once, in the order they were found
    private void mergeSplits() {
        // A power of two, two to four times the cuts
        int capacity = Math.max(1, Integer.highestOneBit(splitCount) * 4);
        if (splitTable.length < capacity)
            splitTable = new int[capacity];
        else
            Arrays.fill(splitTable, 0, capacity, 0);
        int mask = capacity - 1;
        int kept = 0;
        for (int i = 0; i < splitCount; i++) {
            int edge = splitEdge[i], x = splitX[i], y = splitY[i];
            int hash = (edge * 0x9E3779B1 + x) * 0x85EBCA6B + y;
            hash *= 0xC2B2AE35;
            int slot = (hash ^ hash >>> 16) & mask;
            int other;
            while ((other = splitTable[slot] - 1) >= 0
                    && (splitEdge[other] != edge || splitX[other] != x || splitY[other] != y))
                slot = (slot + 1) & mask;
            if (other >= 0)
                continue;
            splitEdge[kept] = edge;
            splitX[kept] = x;
            splitY[kept] = y;
            splitTable[slot] = ++kept;
        }
        splitCount = kept;
    }

    // Each edge replaced by its pieces between its cuts, in order along it
    private void applySplits() {
        if (splitStart.length < edgeCount + 1)
            splitStart = new int[Math.max(edgeCount + 1, splitStart.length * 2)];
        Arrays.fill(splitStart, 0, edgeCount + 1, 0);
        for (int i = 0; i < splitCount; i++)
            splitStart[splitEdge[i] + 1]++;
        for (int e = 0; e < edgeCount; e++)
            splitStart[e + 1] += splitStart[e];
        if (splitOrder.length < splitCount)
            splitOrder = new int[Math.max(splitCount, splitOrder.length * 2)];
        for (int i = splitCount - 1; i >= 0; i--)
            splitOrder[--splitStart[splitEdge[i] + 1]] = i;
        // splitStart[e + 1] went down to the start of edge e: shifted back by one
        System.arraycopy(splitStart, 1, splitStart, 0, edgeCount);
        splitStart[edgeCount] = splitCount;

        int newCount = 0;
        for (int e = 0; e < edgeCount; e++) {
            int from = splitStart[e];
            int to = splitStart[e + 1];
            long ax = ex0[e], ay = ey0[e];
            long dx = ex1[e] - ax, dy = ey1[e] - ay;
            // Insertion sort of the cuts by their place along the edge (few per edge)
            for (int i = from + 1; i < to; i++) {
                int split = splitOrder[i];
                long key = (splitX[split] - ax) * dx + (splitY[split] - ay) * dy;
                int j = i - 1;
                while (j >= from && (splitX[splitOrder[j]] - ax) * dx + (splitY[splitOrder[j]] - ay) * dy > key) {
                    splitOrder[j + 1] = splitOrder[j];
                    j--;
                }
                splitOrder[j + 1] = split;
            }
            int px = ex0[e], py = ey0[e];
            boolean pSmooth = es0[e];
            for (int i = from; i <= to; i++) {
                int qx, qy;
                boolean qSmooth;
                if (i < to) {
                    qx = splitX[splitOrder[i]];
                    qy = splitY[splitOrder[i]];
                    qSmooth = false;
                } else {
                    qx = ex1[e];
                    qy = ey1[e];
                    qSmooth = es1[e];
                }
                if (qx == px && qy == py) {
                    pSmooth &= qSmooth;
                    continue;
                }
                newCount = addNextEdge(newCount, px, py, qx, qy, pSmooth, qSmooth, esrc[e]);
                px = qx;
                py = qy;
                pSmooth = qSmooth;
            }
        }
        // The new edges become the edges
        int[] t = ex0; ex0 = nx0; nx0 = t;
        t = ey0; ey0 = ny0; ny0 = t;
        t = ex1; ex1 = nx1; nx1 = t;
        t = ey1; ey1 = ny1; ny1 = t;
        t = esrc; esrc = nsrc; nsrc = t;
        boolean[] b = es0; es0 = ns0; ns0 = b;
        b = es1; es1 = ns1; ns1 = b;
        edgeCount = newCount;
    }

    private int addNextEdge(int count, int x0, int y0, int x1, int y1, boolean smooth0, boolean smooth1, int source) {
        if (count == nx0.length) {
            int capacity = count * 2;
            nx0 = Arrays.copyOf(nx0, capacity);
            ny0 = Arrays.copyOf(ny0, capacity);
            nx1 = Arrays.copyOf(nx1, capacity);
            ny1 = Arrays.copyOf(ny1, capacity);
            nsrc = Arrays.copyOf(nsrc, capacity);
            ns0 = Arrays.copyOf(ns0, capacity);
            ns1 = Arrays.copyOf(ns1, capacity);
        }
        nx0[count] = x0;
        ny0[count] = y0;
        nx1[count] = x1;
        ny1[count] = y1;
        nsrc[count] = source;
        ns0[count] = smooth0;
        ns1[count] = smooth1;
        return count + 1;
    }

    // ---- Shortcut: a single closed subpath touching nothing, cut into ears as it is ----

    private boolean fillSimpleRing(FillGeometry out) {
        // Its edges follow each other: the ring is the start of each edge
        int count = edgeCount;
        ensureKeys(count);
        for (int e = 0; e < count; e++)
            keys[e] = ((long) ex0[e] << 32) | ey0[e];
        sortKeys(count);
        for (int i = 1; i < count; i++) {
            if (keys[i] == keys[i - 1])
                return false;
        }
        long area = 0;
        for (int e = 0; e < count; e++)
            area += (long) ex0[e] * ey1[e] - (long) ex1[e] * ey0[e];
        if (area == 0)
            return true;
        boolean reversed = area < 0;
        ensurePolygon(count);
        Polylines outline = out.outline();
        outline.beginSubpath();
        for (int i = 0; i < count; i++) {
            int e = reversed ? count - 1 - i : i;
            int x = reversed ? ex1[e] : ex0[e];
            int y = reversed ? ey1[e] : ey0[e];
            boolean smooth = reversed ? es1[e] : es0[e];
            polygon[i * 2] = x;
            polygon[i * 2 + 1] = y;
            out.addVertex(unsnapX(x), unsnapY(y));
            outline.addPoint(unsnapX(x), unsnapY(y), smooth);
        }
        outline.endSubpath(true);
        earcut.triangulate(polygon, count, holeStarts, 0);
        int[] triangles = earcut.triangles();
        for (int i = 0; i < earcut.triangleIndexCount(); i += 3) {
            int a = triangles[i], b = triangles[i + 1], c = triangles[i + 2];
            if (twiceArea(a, b, c) != 0 && positiveOnOutput((int) polygon[a * 2], (int) polygon[a * 2 + 1],
                    (int) polygon[b * 2], (int) polygon[b * 2 + 1], (int) polygon[c * 2], (int) polygon[c * 2 + 1]))
                out.addTriangle(a, b, c);
        }
        return true;
    }

    private double twiceArea(int a, int b, int c) {
        return (polygon[b * 2] - polygon[a * 2]) * (polygon[c * 2 + 1] - polygon[a * 2 + 1])
                - (polygon[b * 2 + 1] - polygon[a * 2 + 1]) * (polygon[c * 2] - polygon[a * 2]);
    }

    // ---- Step 2: the planar graph, the windings of its faces, the boundary of the filled area ----

    private void ensureKeys(int count) {
        if (keys.length < count)
            keys = new long[Math.max(count, keys.length * 2)];
    }

    // Sorts keys[0, count) without allocating once grown: Arrays.sort of a long[] looks for sorted runs from 44 keys
    // (JDK 14 and later) and allocates their table (528 bytes, more past 4 096 keys), so these counts go through a
    // radix sort on a reused buffer (under half a microsecond slower below 200 keys, faster above)
    private void sortKeys(int count) {
        if (count < RADIX_SORT_MIN) {
            Arrays.sort(keys, 0, count);
            return;
        }
        if (sortBuffer.length < count)
            sortBuffer = new long[Math.max(count, sortBuffer.length * 2)];
        RadixSort(keys, count, sortBuffer, radixCounts);
    }

    // Sorts keys[0, count) as Arrays.sort, by bytes from the lowest; buffer: count values at least, counts: 256
    static void RadixSort(long[] keys, int count, long[] buffer, int[] counts) {
        if (count < 2)
            return;

        // The bytes every key shares are not sorted (the high bytes of coordinates in a small grid)
        long first = keys[0];
        long differ = 0;
        for (int i = 1; i < count; i++)
            differ |= keys[i] ^ first;

        long[] from = keys;
        long[] to = buffer;
        for (int shift = 0; shift < Long.SIZE; shift += Byte.SIZE) {
            if (((differ >>> shift) & 0xFF) == 0)
                continue;
            // The byte of the sign turned over: negative keys first, as Arrays.sort
            int flip = shift == Long.SIZE - Byte.SIZE ? 0x80 : 0;
            Arrays.fill(counts, 0);
            for (int i = 0; i < count; i++)
                ++counts[((int) (from[i] >>> shift) & 0xFF) ^ flip];
            int start = 0;
            for (int d = 0; d < counts.length; d++) {
                int n = counts[d];
                counts[d] = start;
                start += n;
            }
            for (int i = 0; i < count; i++) {
                long key = from[i];
                to[counts[((int) (key >>> shift) & 0xFF) ^ flip]++] = key;
            }
            long[] swap = from;
            from = to;
            to = swap;
        }
        if (from != keys)
            System.arraycopy(from, 0, keys, 0, count);
    }

    private void ensurePolygon(int points) {
        if (polygon.length < points * 2)
            polygon = new double[Math.max(points * 2, polygon.length * 2)];
        if (polygonVertex.length < points)
            polygonVertex = new int[Math.max(points, polygonVertex.length * 2)];
    }

    private int vertexOf(int x, int y) {
        long key = ((long) x << 32) | y;
        int low = 0, high = vertexCount - 1;
        while (low <= high) {
            int middle = (low + high) >>> 1;
            long value = ((long) vx[middle] << 32) | vy[middle];
            if (value < key)
                low = middle + 1;
            else if (value > key)
                high = middle - 1;
            else
                return middle;
        }
        throw new IllegalStateException("Point of an edge missing from the vertices");
    }

    private void buildGraph() {
        // Vertices: the ends of the edges, sorted by x then y, smooth when every end on them is
        ensureKeys(edgeCount * 2);
        for (int e = 0; e < edgeCount; e++) {
            keys[e * 2] = ((long) ex0[e] << 33) | ((long) ey0[e] << 1) | (es0[e] ? 1 : 0);
            keys[e * 2 + 1] = ((long) ex1[e] << 33) | ((long) ey1[e] << 1) | (es1[e] ? 1 : 0);
        }
        sortKeys(edgeCount * 2);
        vertexCount = 0;
        for (int i = 0; i < edgeCount * 2; i++) {
            long point = keys[i] >>> 1;
            boolean smooth = (keys[i] & 1) != 0;
            if (vertexCount > 0 && (((long) vx[vertexCount - 1] << 32) | vy[vertexCount - 1]) == point) {
                vSmooth[vertexCount - 1] &= smooth;
                continue;
            }
            if (vertexCount == vx.length) {
                int capacity = vertexCount * 2;
                vx = Arrays.copyOf(vx, capacity);
                vy = Arrays.copyOf(vy, capacity);
                vSmooth = Arrays.copyOf(vSmooth, capacity);
            }
            vx[vertexCount] = (int) (point >>> 32);
            vy[vertexCount] = (int) (point & 0xFFFFFFFFL);
            vSmooth[vertexCount] = smooth;
            vertexCount++;
        }

        if (edgeFrom.length < edgeCount) {
            edgeFrom = new int[Math.max(edgeCount, edgeFrom.length * 2)];
            edgeTo = new int[edgeFrom.length];
        }
        for (int e = 0; e < edgeCount; e++) {
            edgeFrom[e] = vertexOf(ex0[e], ey0[e]);
            edgeTo[e] = vertexOf(ex1[e], ey1[e]);
        }

        // Undirected edges with their winding from lo to hi; the ones that cancel out are dropped
        if (sourceCount == 1)
            buildEdges();
        else
            buildEdgesOfSources();
        if (graphEdgeCount == 0)
            return;

        // Outgoing half-edges of each vertex, counter-clockwise from the direction +x
        int halfEdges = graphEdgeCount * 2;
        if (outStart.length < vertexCount + 1)
            outStart = new int[Math.max(vertexCount + 1, outStart.length * 2)];
        Arrays.fill(outStart, 0, vertexCount + 1, 0);
        for (int e = 0; e < graphEdgeCount; e++) {
            outStart[gLo[e] + 1]++;
            outStart[gHi[e] + 1]++;
        }
        for (int v = 0; v < vertexCount; v++)
            outStart[v + 1] += outStart[v];
        if (outgoing.length < halfEdges) {
            int capacity = Math.max(halfEdges, outgoing.length * 2);
            outgoing = new int[capacity];
            position = new int[capacity];
            cycleOf = new int[capacity];
            boundary = new boolean[capacity];
            visited = new boolean[capacity];
        }
        for (int h = halfEdges - 1; h >= 0; h--)
            outgoing[--outStart[origin(h) + 1]] = h;
        System.arraycopy(outStart, 1, outStart, 0, vertexCount);
        outStart[vertexCount] = halfEdges;
        for (int v = 0; v < vertexCount; v++) {
            int from = outStart[v], to = outStart[v + 1];
            for (int a = from + 1; a < to; a++) {
                int h = outgoing[a];
                int b = a - 1;
                while (b >= from && compareAngle(outgoing[b], h) > 0) {
                    outgoing[b + 1] = outgoing[b];
                    b--;
                }
                outgoing[b + 1] = h;
            }
            for (int a = from; a < to; a++)
                position[outgoing[a]] = a;
        }
    }

    // A single source: the edges of a pair summed in their sorted run
    private void buildEdges() {
        for (int e = 0; e < edgeCount; e++) {
            int u = edgeFrom[e];
            int v = edgeTo[e];
            int lo = Math.min(u, v), hi = Math.max(u, v);
            keys[e] = ((long) lo << 33) | ((long) hi << 1) | (u < v ? 0 : 1);
        }
        sortKeys(edgeCount);
        graphEdgeCount = 0;
        int i = 0;
        while (i < edgeCount) {
            long pair = keys[i] >>> 1;
            int winding = 0;
            while (i < edgeCount && keys[i] >>> 1 == pair) {
                winding += (keys[i] & 1) == 0 ? 1 : -1;
                i++;
            }
            if (winding == 0)
                continue;
            if (graphEdgeCount == gLo.length) {
                int capacity = graphEdgeCount * 2;
                gLo = Arrays.copyOf(gLo, capacity);
                gHi = Arrays.copyOf(gHi, capacity);
                gWinding = Arrays.copyOf(gWinding, capacity);
            }
            gLo[graphEdgeCount] = (int) (pair >>> 32);
            gHi[graphEdgeCount] = (int) (pair & 0xFFFFFFFFL);
            gWinding[graphEdgeCount] = winding;
            graphEdgeCount++;
        }
    }

    // Several sources: the different pairs first, then the winding of each edge added to its pair for its source; a
    // pair is kept when the winding of a source on it is not 0
    private void buildEdgesOfSources() {
        if (edgePair.length < edgeCount)
            edgePair = new long[Math.max(edgeCount, edgePair.length * 2)];
        for (int e = 0; e < edgeCount; e++) {
            int u = edgeFrom[e];
            int v = edgeTo[e];
            int lo = Math.min(u, v), hi = Math.max(u, v);
            edgePair[e] = ((long) lo << 33) | ((long) hi << 1) | (u < v ? 0 : 1);
            keys[e] = edgePair[e] >>> 1;
        }
        sortKeys(edgeCount);
        int pairs = 0;
        for (int i = 0; i < edgeCount; i++) {
            if (pairs == 0 || keys[i] != keys[pairs - 1])
                keys[pairs++] = keys[i];
        }
        int sources = sourceCount;
        if (gLo.length < pairs) {
            gLo = new int[Math.max(pairs, gLo.length * 2)];
            gHi = new int[gLo.length];
        }
        if (gWinding.length < pairs * sources)
            gWinding = new int[Math.max(pairs * sources, gWinding.length * 2)];
        Arrays.fill(gWinding, 0, pairs * sources, 0);
        for (int e = 0; e < edgeCount; e++) {
            int pair = Arrays.binarySearch(keys, 0, pairs, edgePair[e] >>> 1);
            gWinding[pair * sources + esrc[e]] += (edgePair[e] & 1) == 0 ? 1 : -1;
        }
        graphEdgeCount = 0;
        for (int pair = 0; pair < pairs; pair++) {
            boolean kept = false;
            for (int s = 0; s < sources && !kept; s++)
                kept = gWinding[pair * sources + s] != 0;
            if (!kept)
                continue;
            gLo[graphEdgeCount] = (int) (keys[pair] >>> 32);
            gHi[graphEdgeCount] = (int) (keys[pair] & 0xFFFFFFFFL);
            if (graphEdgeCount != pair)
                System.arraycopy(gWinding, pair * sources, gWinding, graphEdgeCount * sources, sources);
            graphEdgeCount++;
        }
    }

    private int origin(int half) {
        int e = half >> 1;
        return (half & 1) == 0 ? gLo[e] : gHi[e];
    }

    private int head(int half) {
        int e = half >> 1;
        return (half & 1) == 0 ? gHi[e] : gLo[e];
    }

    // Winding of the half-edge in its direction for the source: the winding on its left minus the one on its right
    private int winding(int half, int source) {
        int w = gWinding[(half >> 1) * sourceCount + source];
        return (half & 1) == 0 ? w : -w;
    }

    private long dx(int half) {
        return (long) vx[head(half)] - vx[origin(half)];
    }

    private long dy(int half) {
        return (long) vy[head(half)] - vy[origin(half)];
    }

    // Order of the directions of two half-edges leaving the same vertex, counter-clockwise from +x
    private int compareAngle(int a, int b) {
        long ax = dx(a), ay = dy(a), bx = dx(b), by = dy(b);
        int halfA = ay > 0 || (ay == 0 && ax > 0) ? 0 : 1;
        int halfB = by > 0 || (by == 0 && bx > 0) ? 0 : 1;
        if (halfA != halfB)
            return halfA - halfB;
        long cross = ax * by - ay * bx;
        return cross > 0 ? -1 : cross < 0 ? 1 : 0;
    }

    // The half-edge after this one on its face (the face on its left): the first clockwise from its twin
    private int nextOnFace(int half) {
        int v = head(half);
        int from = outStart[v], degree = outStart[v + 1] - from;
        int i = position[half ^ 1] - from;
        return outgoing[from + (i - 1 + degree) % degree];
    }

    private void traceFaces() {
        int halfEdges = graphEdgeCount * 2;
        Arrays.fill(cycleOf, 0, halfEdges, -1);
        cycleCount = 0;
        for (int h = 0; h < halfEdges; h++) {
            if (cycleOf[h] >= 0)
                continue;
            if (cycleCount == cycleFirst.length) {
                int capacity = cycleCount * 2;
                cycleFirst = Arrays.copyOf(cycleFirst, capacity);
                cycleKnown = Arrays.copyOf(cycleKnown, capacity);
            }
            cycleFirst[cycleCount] = h;
            cycleKnown[cycleCount] = false;
            int current = h;
            do {
                cycleOf[current] = cycleCount;
                current = nextOnFace(current);
            } while (current != h && cycleOf[current] < 0);
            cycleCount++;
        }
    }

    private int find(int v) {
        while (parent[v] != v) {
            parent[v] = parent[parent[v]];
            v = parent[v];
        }
        return v;
    }

    // The winding number of every face: the faces around each connected component from the one outside it, whose
    // winding is the one of the other components around its lowest left vertex
    private void windFaces() {
        if (parent.length < vertexCount) {
            int capacity = Math.max(vertexCount, parent.length * 2);
            parent = new int[capacity];
            componentOuter = new int[capacity];
        }
        for (int v = 0; v < vertexCount; v++)
            parent[v] = v;
        for (int e = 0; e < graphEdgeCount; e++) {
            int a = find(gLo[e]), b = find(gHi[e]);
            if (a != b)
                parent[Math.max(a, b)] = Math.min(a, b);
        }
        // The vertices are sorted by x then y: the root of each component, its smallest vertex, is its lowest left one
        int components = 0;
        for (int v = 0; v < vertexCount; v++) {
            if (outStart[v + 1] > outStart[v] && find(v) == v)
                componentOuter[components++] = v;
        }
        if (queue.length < cycleCount)
            queue = new int[Math.max(cycleCount, queue.length * 2)];
        int sources = sourceCount;
        if (cycleWinding.length < cycleCount * sources)
            cycleWinding = new int[Math.max(cycleCount * sources, cycleWinding.length * 2)];

        for (int c = 0; c < components; c++) {
            int p = componentOuter[c];
            // The outer face of the component is on the left of its most counter-clockwise half-edge leaving p
            // (every direction from p points to x >= 0, up when x = 0)
            int outer = outgoing[outStart[p]];
            for (int a = outStart[p] + 1; a < outStart[p + 1]; a++) {
                int h = outgoing[a];
                if (dx(outer) * dy(h) - dy(outer) * dx(h) > 0)
                    outer = h;
            }
            int startCycle = cycleOf[outer];
            if (components > 1)
                windingAt(p);
            for (int s = 0; s < sources; s++)
                cycleWinding[startCycle * sources + s] = components > 1 ? rayWinding[s] : 0;
            cycleKnown[startCycle] = true;
            int head = 0, tail = 0;
            queue[tail++] = startCycle;
            while (head < tail) {
                int cycle = queue[head++];
                int first = cycleFirst[cycle];
                int h = first;
                do {
                    int other = cycleOf[h ^ 1];
                    if (!cycleKnown[other]) {
                        cycleKnown[other] = true;
                        for (int s = 0; s < sources; s++)
                            cycleWinding[other * sources + s] = cycleWinding[cycle * sources + s] - winding(h, s);
                        queue[tail++] = other;
                    }
                    h = nextOnFace(h);
                } while (h != first);
            }
        }
    }

    // Winding number of each source, into rayWinding, at the vertex p of the edges of the other components (none
    // passes through p): a ray toward +x through the cells of the row of p only, on the edges of the last cut (each
    // of winding +1 from its point 0 to its point 1 for its source; those that cancel out in the graph cancel out
    // here too), each edge counted once
    private void windingAt(int p) {
        int root = find(p);
        long px = vx[p], py = vy[p];
        if (edgeStamp.length < edgeCount)
            edgeStamp = new int[Math.max(edgeCount, edgeStamp.length * 2)];
        if (++stamp == 0) {
            Arrays.fill(edgeStamp, 0);
            stamp = 1;
        }
        int row = (int) Math.min(cellsY - 1, py / cellHeight);
        Arrays.fill(rayWinding, 0, sourceCount, 0);
        for (int column = (int) Math.min(cellsX - 1, px / cellWidth); column < cellsX; column++) {
            int cell = row * cellsX + column;
            for (int i = cellStart[cell]; i < cellStart[cell + 1]; i++) {
                int e = cellEdges[i];
                if (edgeStamp[e] == stamp)
                    continue;
                edgeStamp[e] = stamp;
                long ax = ex0[e], ay = ey0[e], bx = ex1[e], by = ey1[e];
                if (Math.max(ax, bx) < px)
                    continue;
                int crossing = 0;
                if (ay <= py) {
                    if (by > py && orientation(ax, ay, bx, by, px, py) > 0)
                        crossing = 1;
                } else if (by <= py && orientation(ax, ay, bx, by, px, py) < 0) {
                    crossing = -1;
                }
                // Both ends tested: the edges of a pair that cancels out (a spike going back on itself) are out of
                // the graph and may join a vertex of the component to one alone; they must all count or none
                if (crossing != 0 && find(edgeFrom[e]) != root && find(edgeTo[e]) != root)
                    rayWinding[esrc[e]] += crossing;
            }
        }
    }

    private static boolean inside(int winding, EFillRule rule) {
        return rule == EFillRule.EVEN_ODD ? (winding & 1) != 0 : winding != 0;
    }

    // The half-edges with the filled area on their left only, then their cycles: outer edges and holes. A face is
    // filled when it is inside every source under its rule
    private void traceBoundary() {
        int halfEdges = graphEdgeCount * 2;
        int sources = sourceCount;
        if (cycleFilled.length < cycleCount)
            cycleFilled = new boolean[Math.max(cycleCount, cycleFilled.length * 2)];
        for (int c = 0; c < cycleCount; c++) {
            boolean filled = true;
            for (int s = 0; s < sources && filled; s++)
                filled = inside(cycleWinding[c * sources + s], sourceRules[s]);
            cycleFilled[c] = filled;
        }
        int boundaryCount = 0;
        for (int e = 0; e < graphEdgeCount; e++) {
            boolean left = cycleFilled[cycleOf[e * 2]];
            boolean right = cycleFilled[cycleOf[e * 2 + 1]];
            boundary[e * 2] = left && !right;
            boundary[e * 2 + 1] = right && !left;
            if (left != right)
                boundaryCount++;
        }
        Arrays.fill(visited, 0, halfEdges, false);
        ringCount = 0;
        int vertices = 0;
        if (ringVertices.length < boundaryCount)
            ringVertices = new int[Math.max(boundaryCount, ringVertices.length * 2)];
        for (int h = 0; h < halfEdges; h++) {
            if (!boundary[h] || visited[h])
                continue;
            int start = vertices;
            int current = h;
            boolean closed = false;
            while (vertices < boundaryCount && !visited[current]) {
                visited[current] = true;
                ringVertices[vertices++] = origin(current);
                current = nextOnBoundary(current);
                if (current < 0)
                    break;
                if (current == h) {
                    closed = true;
                    break;
                }
            }
            if (!closed || vertices - start < 3) {
                vertices = start;
                continue;
            }
            addRing(start, vertices);
        }
    }

    // The boundary half-edge after this one: the first clockwise from its twin among those leaving its head
    private int nextOnBoundary(int half) {
        int v = head(half);
        int from = outStart[v], degree = outStart[v + 1] - from;
        int i = position[half ^ 1] - from;
        for (int step = 1; step <= degree; step++) {
            int candidate = outgoing[from + ((i - step) % degree + degree) % degree];
            if (boundary[candidate])
                return candidate;
        }
        return -1;
    }

    private void addRing(int start, int end) {
        if (ringCount + 1 >= ringStart.length) {
            int capacity = ringStart.length * 2;
            ringStart = Arrays.copyOf(ringStart, capacity);
            ringOwner = Arrays.copyOf(ringOwner, capacity);
            ringArea = Arrays.copyOf(ringArea, capacity);
            ringMinX = Arrays.copyOf(ringMinX, capacity);
            ringMinY = Arrays.copyOf(ringMinY, capacity);
            ringMaxX = Arrays.copyOf(ringMaxX, capacity);
            ringMaxY = Arrays.copyOf(ringMaxY, capacity);
        }
        // Twice the area, exact: the sum wraps around but its result fits
        long area = 0;
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE;
        for (int i = start; i < end; i++) {
            int a = ringVertices[i];
            int b = ringVertices[i + 1 < end ? i + 1 : start];
            area += (long) vx[a] * vy[b] - (long) vx[b] * vy[a];
            minX = Math.min(minX, vx[a]);
            minY = Math.min(minY, vy[a]);
            maxX = Math.max(maxX, vx[a]);
            maxY = Math.max(maxY, vy[a]);
        }
        if (area == 0)
            return;
        ringStart[ringCount] = start;
        ringArea[ringCount] = area;
        ringOwner[ringCount] = -1;
        ringMinX[ringCount] = minX;
        ringMinY[ringCount] = minY;
        ringMaxX[ringCount] = maxX;
        ringMaxY[ringCount] = maxY;
        ringCount++;
        ringStart[ringCount] = end;
    }

    // Each hole (negative area) goes to the smallest outer edge around the middle of its first edge
    private void assignHoles() {
        for (int hole = 0; hole < ringCount; hole++) {
            if (ringArea[hole] > 0)
                continue;
            int a = ringVertices[ringStart[hole]];
            int b = ringVertices[ringStart[hole] + 1];
            // Doubled coordinates: the middle stays on the grid
            long px = (long) vx[a] + vx[b], py = (long) vy[a] + vy[b];
            int best = -1;
            for (int outer = 0; outer < ringCount; outer++) {
                if (ringArea[outer] <= 0 || px < 2L * ringMinX[outer] || px > 2L * ringMaxX[outer]
                        || py < 2L * ringMinY[outer] || py > 2L * ringMaxY[outer])
                    continue;
                if ((best < 0 || ringArea[outer] < ringArea[best]) && contains(outer, px, py))
                    best = outer;
            }
            ringOwner[hole] = best;
        }
    }

    // Crossing parity of the ring with a ray from the doubled point toward +x (the point is on no edge)
    private boolean contains(int ring, long px, long py) {
        int start = ringStart[ring], end = ringStart[ring + 1];
        boolean inside = false;
        for (int i = start; i < end; i++) {
            int a = ringVertices[i];
            int b = ringVertices[i + 1 < end ? i + 1 : start];
            long ax = 2L * vx[a], ay = 2L * vy[a], bx = 2L * vx[b], by = 2L * vy[b];
            if (ay <= py) {
                if (by > py && orientation(ax, ay, bx, by, px, py) > 0)
                    inside = !inside;
            } else if (by <= py && orientation(ax, ay, bx, by, px, py) < 0) {
                inside = !inside;
            }
        }
        return inside;
    }

    // ---- Step 3: each outer edge with its holes cut into ears; the outline ----

    private void triangulateRings(FillGeometry out) {
        if (outputVertex.length < vertexCount)
            outputVertex = new int[Math.max(vertexCount, outputVertex.length * 2)];
        Arrays.fill(outputVertex, 0, vertexCount, -1);
        Polylines outline = out.outline();
        groupHoles();
        for (int outer = 0; outer < ringCount; outer++) {
            if (ringArea[outer] <= 0)
                continue;
            int points = 0;
            int holes = 0;
            points = appendRing(outer, points);
            for (int h = holeFirst[outer]; h < holeFirst[outer + 1]; h++) {
                int hole = holeList[h];
                if (holes == holeStarts.length)
                    holeStarts = Arrays.copyOf(holeStarts, holes * 2);
                holeStarts[holes++] = points;
                points = appendRing(hole, points);
            }
            earcut.triangulate(polygon, points, holeStarts, holes);
            int[] triangles = earcut.triangles();
            for (int i = 0; i < earcut.triangleIndexCount(); i += 3) {
                int a = triangles[i], b = triangles[i + 1], c = triangles[i + 2];
                if (twiceArea(a, b, c) == 0 || !positiveOnOutput(polygonVertex[a], polygonVertex[b], polygonVertex[c]))
                    continue;
                out.addTriangle(output(out, polygonVertex[a]), output(out, polygonVertex[b]),
                        output(out, polygonVertex[c]));
            }
        }
        // The outline: every ring of the filled area (an orphan hole, impossible on a consistent graph, is kept too)
        for (int ring = 0; ring < ringCount; ring++) {
            outline.beginSubpath();
            for (int i = ringStart[ring]; i < ringStart[ring + 1]; i++) {
                int v = ringVertices[i];
                outline.addPoint(unsnapX(vx[v]), unsnapY(vy[v]), vSmooth[v]);
            }
            outline.endSubpath(true);
        }
    }

    // The holes of each outer ring, in order: holeList[holeFirst[outer]] to holeList[holeFirst[outer + 1] - 1]
    private void groupHoles() {
        if (holeFirst.length < ringCount + 1)
            holeFirst = new int[Math.max(ringCount + 1, holeFirst.length * 2)];
        if (holeList.length < ringCount)
            holeList = new int[Math.max(ringCount, holeList.length * 2)];
        Arrays.fill(holeFirst, 0, ringCount + 1, 0);
        for (int ring = 0; ring < ringCount; ring++) {
            if (ringOwner[ring] >= 0)
                holeFirst[ringOwner[ring] + 1]++;
        }
        for (int ring = 0; ring < ringCount; ring++)
            holeFirst[ring + 1] += holeFirst[ring];
        int total = holeFirst[ringCount];
        // Placed from the last hole backward: holeFirst[o + 1] goes down to the start of the holes of o
        for (int ring = ringCount - 1; ring >= 0; ring--) {
            if (ringOwner[ring] >= 0)
                holeList[--holeFirst[ringOwner[ring] + 1]] = ring;
        }
        // holeFirst[o + 1] is now the start of the holes of o: shifted back by one
        System.arraycopy(holeFirst, 1, holeFirst, 0, ringCount);
        holeFirst[ringCount] = total;
    }

    private int appendRing(int ring, int points) {
        int start = ringStart[ring], end = ringStart[ring + 1];
        ensurePolygonGrowing(points + end - start);
        for (int i = start; i < end; i++) {
            int v = ringVertices[i];
            polygon[points * 2] = vx[v];
            polygon[points * 2 + 1] = vy[v];
            polygonVertex[points] = v;
            points++;
        }
        return points;
    }

    private void ensurePolygonGrowing(int points) {
        if (polygon.length < points * 2)
            polygon = Arrays.copyOf(polygon, Math.max(points * 2, polygon.length * 2));
        if (polygonVertex.length < points)
            polygonVertex = Arrays.copyOf(polygonVertex, Math.max(points, polygonVertex.length * 2));
    }

    // A sliver positive on the grid, at most a unit of the grid wide, may turn flat or negative once its vertices are
    // rounded to floats: left out, the gap is narrower than the grid
    private boolean positiveOnOutput(int a, int b, int c) {
        return positiveOnOutput(vx[a], vy[a], vx[b], vy[b], vx[c], vy[c]);
    }

    // The same for a triangle given by its points on the grid
    private boolean positiveOnOutput(int ax, int ay, int bx, int by, int cx, int cy) {
        float x = unsnapX(ax), y = unsnapY(ay);
        double abx = (double) unsnapX(bx) - x, aby = (double) unsnapY(by) - y;
        double acx = (double) unsnapX(cx) - x, acy = (double) unsnapY(cy) - y;
        return abx * acy - aby * acx > 0;
    }

    private int output(FillGeometry out, int vertex) {
        if (outputVertex[vertex] < 0)
            outputVertex[vertex] = out.addVertex(unsnapX(vx[vertex]), unsnapY(vy[vertex]));
        return outputVertex[vertex];
    }

}
