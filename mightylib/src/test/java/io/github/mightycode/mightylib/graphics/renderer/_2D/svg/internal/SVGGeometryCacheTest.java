package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executor;

import static org.junit.jupiter.api.Assertions.*;

// The cache with manual executors: the builds of the workers and the publications of the main thread run when asked
class SVGGeometryCacheTest {
    private static final String BODY = "<circle cx='50' cy='50' r='40' fill='red' stroke='black'/>";

    private final ManualExecutor workers = new ManualExecutor();
    private final ManualExecutor mainThread = new ManualExecutor();
    private final List<LogEntry> problems = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entry -> {
        if (entry.level().isProblem())
            problems.add(entry);
    };
    private SVGGeometryCache cache = new SVGGeometryCache(workers, mainThread);

    @BeforeEach
    void listen() {
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
    }

    private static SVGData data(String name) {
        return SVGTestAccess.data(name, SVGTestAccess.readBody(BODY));
    }

    // Drawn on a surface of one pixel per virtual pixel
    private static SVGGeometry draw(SVGGeometryCache.Entry entry, int level) {
        return entry.draw(level, PathDetail.MAX_LEVEL, 1);
    }

    // The builds asked, then their publications
    private void build() {
        workers.runAll();
        mainThread.runAll();
    }

    @Test
    void nearestLevelBuiltWhileTheAskedOneIsBuilding() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        assertFalse(entry.isReady());
        assertNull(draw(entry, 3));
        assertEquals(1, cache.pendingBuilds());
        build();
        assertEquals(0, cache.pendingBuilds());
        assertTrue(entry.isReady());
        assertEquals(3, draw(entry, 3).level());

        // Level 5 asked: the level 3 drawn until it is built
        assertEquals(3, draw(entry, 5).level());
        assertEquals("building", entry.state(5, 1));
        cache.beginFrame();
        assertEquals(1, cache.lastFrameNearest());
        build();
        assertEquals(5, draw(entry, 5).level());
        // Between two as near, the finer one (level 4 asked meanwhile)
        assertEquals(5, draw(entry, 4).level());
        assertEquals(2, cache.totalBuilds());
        assertArrayEquals(new int[]{3, 4, 5}, entry.levels(1));
    }

    // A renderer whose instance failed at a finer level: the nearest level at most its ceiling drawn while its level
    // builds, any level built when none is
    @Test
    void aCeilingDrawsTheCoarserLevelWhileItsLevelBuilds() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        draw(entry, 3);
        draw(entry, 6);
        build();
        assertEquals(6, draw(entry, 5).level());
        assertEquals(3, entry.draw(5, 5, 1).level());
        // None at most the ceiling: the nearest of all
        assertEquals(3, entry.draw(2, 2, 1).level());
        build();
        assertEquals(5, entry.draw(5, 5, 1).level());
    }

    // The extent of a document: its viewBox, then the box of the levels built (a stroke past the viewBox)
    @Test
    void theExtentOfADocumentGrowsWithTheBoxBuilt() {
        SVGGeometryCache.Entry entry = cache.entry(SVGTestAccess.data("wide.svg",
                SVGTestAccess.read("<svg xmlns='http://www.w3.org/2000/svg' viewBox='-10 0 100 50'>"
                        + "<circle cx='50' cy='50' r='40' fill='none' stroke='black' stroke-width='20'/></svg>")));
        assertEquals(90f, entry.extent());
        draw(entry, 0);
        build();
        // The bottom of the stroke, 100, flattened at the level 0
        assertTrue(entry.extent() > 99f && entry.extent() <= 100f, String.valueOf(entry.extent()));
    }

    // ---- Pixels per virtual pixel ----

    private static final String FIXED_BODY = "<g><line x1='10' y1='50' x2='90' y2='50' stroke='black'"
            + " stroke-width='4' vector-effect='non-scaling-stroke'/></g>";

    @Test
    void aFileWithoutFixedStrokeHasOneGeometryForEverySurface() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        entry.draw(3, PathDetail.MAX_LEVEL, 1);
        build();
        SVGGeometry geometry = entry.draw(3, PathDetail.MAX_LEVEL, 1);
        assertSame(geometry, entry.draw(3, PathDetail.MAX_LEVEL, 3));
        entry.prepare(3, 4);
        assertEquals(0, cache.pendingBuilds());
        assertSame(geometry, entry.built(3, 2));
        assertEquals(1, geometry.pixelScale());
        assertArrayEquals(new int[]{1}, entry.pixelScales());
    }

    @Test
    void aFixedStrokeHasAGeometryByScaleTheFormerDrawnMeanwhile() {
        SVGGeometryCache.Entry entry = cache.entry(SVGTestAccess.data("fixed.svg",
                SVGTestAccess.readBody(FIXED_BODY)));
        entry.draw(3, PathDetail.MAX_LEVEL, 1);
        entry.draw(4, PathDetail.MAX_LEVEL, 1);
        build();
        SVGGeometry former = entry.draw(4, PathDetail.MAX_LEVEL, 1);

        // Three pixels per virtual pixel: asked, the nearest of the former scale drawn
        assertSame(former, entry.draw(5, PathDetail.MAX_LEVEL, 3));
        assertEquals("building", entry.state(5, 3));
        build();
        SVGGeometry finer = entry.draw(5, PathDetail.MAX_LEVEL, 3);
        assertEquals(5, finer.level());
        assertEquals(3, finer.pixelScale());
        // Another level: one of its own scale before a nearer one of another
        assertSame(finer, entry.draw(3, PathDetail.MAX_LEVEL, 3));
        assertArrayEquals(new int[]{1, 3}, entry.pixelScales());
        assertArrayEquals(new int[]{3, 5}, entry.levels(3));
        assertSame(former, entry.draw(4, PathDetail.MAX_LEVEL, 1));
        assertEquals(List.of(), problems);
    }

    // An unpainted stroke, or one of no width, has no width to follow; one its animations paint does
    @Test
    void onlyAFixedStrokeThatIsPaintedFollowsTheSurface() {
        String line = "<line x1='10' y1='50' x2='90' y2='50' vector-effect='non-scaling-stroke'";
        String fill = "<rect width='20' height='20'/>";
        assertEquals(1, fixedScale(fill + line + " stroke-width='4'/>"));
        assertEquals(1, fixedScale(fill + line + " stroke='black' stroke-width='0'/>"));
        assertEquals(3, fixedScale(fill + line + " stroke='black' stroke-width='4'/>"));
        assertEquals(3, fixedScale(fill + line + " stroke='black' stroke-width='0'><animate"
                + " attributeName='stroke-width' from='0' to='4' dur='1s'/></line>"));
        assertEquals(3, fixedScale(fill + line + " stroke-width='4'><animate attributeName='stroke'"
                + " from='red' to='blue' dur='1s'/></line>"));
    }

    private int fixedScale(String body) {
        return cache.entry(SVGTestAccess.data("stroke.svg", SVGTestAccess.readBody(body))).pixelScale(3);
    }

    // The box a view is compared to: a clipped fixed stroke, turned into a fill, is wider on a finer surface
    @Test
    void theBoxIsTheOneOfTheScaleOfTheSurface() {
        SVGGeometryCache.Entry entry = cache.entry(SVGTestAccess.data("clipped.svg", SVGTestAccess.readBody(
                "<clipPath id='half'><rect width='50' height='100'/></clipPath><line x1='10' y1='50' x2='90' y2='50'"
                        + " stroke='black' stroke-width='4' vector-effect='non-scaling-stroke'"
                        + " clip-path='url(#half)'/>")));
        draw(entry, 2);
        build();
        float[] box = new float[4];
        entry.box(1, box);
        float height = box[3] - box[1];
        // None of this surface yet: the one drawn meanwhile
        entry.box(3, box);
        assertEquals(height, box[3] - box[1]);

        entry.draw(2, PathDetail.MAX_LEVEL, 3);
        build();
        entry.box(3, box);
        assertEquals(entry.built(2, 3).maxY(), box[3]);
        assertTrue(box[3] - box[1] > 2.5f * height, (box[3] - box[1]) + " after " + height);
        entry.box(1, box);
        assertEquals(height, box[3] - box[1]);
    }

    @Test
    void whatIsNotSeenAndTheRegionsAskTheScaleOfTheSurface() {
        SVGGeometryCache.Entry entry = cache.entry(SVGTestAccess.data("fixed.svg",
                SVGTestAccess.readBody(FIXED_BODY)));
        draw(entry, 2);
        build();
        // Out of the view: its strokes give the reach by which it is culled
        assertEquals(1, entry.drawBuilt(2, PathDetail.MAX_LEVEL, 3).pixelScale());
        assertEquals("building", entry.state(2, 3));
        build();
        assertEquals(3, entry.drawBuilt(6, PathDetail.MAX_LEVEL, 3).pixelScale());
        assertEquals(0, cache.pendingBuilds());

        // A region: its reference of the same scale first, whatever is drawn meanwhile
        entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        build();
        SVGGeometry region = entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        assertTrue(region.isCropped());
        assertSame(region, entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 2, region));
        assertEquals("building", entry.state(2, 2));
        build();
        assertSame(region, entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 2, region));
        build();
        SVGGeometry doubled = entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 2, region);
        assertTrue(doubled.isCropped());
        assertEquals(2, doubled.pixelScale());
    }

    // ---- Regions ----

    private static final PathCrop CROP = new PathCrop(80, 40, 100, 60);
    // A view inside CROP
    private static final PathCrop VIEW = new PathCrop(85, 45, 95, 55);

    @Test
    void aRegionIsAskedOnceItsReferenceIsBuilt() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        // No level built: the fallback level asked first, nothing drawn
        assertNull(entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null));
        assertNull(entry.regionState(10, 3, 11, 6));
        assertEquals("building", entry.state(2, 1));
        build();
        // Drawn: the fallback level while the region builds, asked once
        assertEquals(2, entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null).level());
        entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        assertEquals("building", entry.regionState(10, 3, 11, 6));
        assertEquals(1, workers.size());
        build();
        SVGGeometry region = entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        assertTrue(region.isCropped());
        assertEquals(10, region.level());
        assertEquals(80f, region.crop().minX());
        // Its own copy of the crop
        assertNotSame(CROP, region.crop());
        assertEquals(1, cache.regionCount());
        assertArrayEquals(new int[]{2}, entry.levels(1));
        cache.beginFrame();
        assertEquals(1, cache.lastFrameRegionBuilds());

        // Another cell: another entry, the previous region drawn while it builds
        assertSame(region, entry.drawRegion(10, 3, 12, 6, new PathCrop(88, 40, 108, 60), VIEW, 2,
                PathDetail.MAX_LEVEL, 1, region));
        build();
        assertEquals(2, cache.regionCount());
        assertNotSame(region, entry.drawRegion(10, 3, 12, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, region));
        assertEquals(List.of(), problems);
    }

    // A previous region that does not hold the whole view (a cell beside, a coarser cell) would leave a band empty
    @Test
    void aPreviousRegionIsDrawnOnlyWhileItCoversTheView() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        draw(entry, 2);
        build();
        entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        build();
        SVGGeometry region = entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        assertTrue(region.isCropped());
        // The view out of it by a half cell to the right: the fallback level while the next region builds
        SVGGeometry drawn = entry.drawRegion(10, 3, 12, 6, new PathCrop(88, 40, 108, 60),
                new PathCrop(94, 45, 104, 55), 2, PathDetail.MAX_LEVEL, 1, region);
        assertFalse(drawn.isCropped());
        assertEquals(2, drawn.level());
        // Zoomed out: a coarser cell, the view larger than the previous region
        drawn = entry.drawRegion(9, 4, 5, 3, new PathCrop(64, 32, 112, 80), new PathCrop(70, 38, 102, 70), 2,
                PathDetail.MAX_LEVEL, 1, region);
        assertFalse(drawn.isCropped());
        assertEquals(List.of(), problems);
    }

    // A renderer that sees nothing of its document: any level built, nothing asked but its level while none is
    @Test
    void aViewOutOfTheDocumentAsksNothingOnceALevelIsBuilt() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        assertNull(entry.drawBuilt(6, PathDetail.MAX_LEVEL, 1));
        assertEquals("building", entry.state(6, 1));
        build();
        assertEquals(6, entry.drawBuilt(2, PathDetail.MAX_LEVEL, 1).level());
        assertNull(entry.state(2, 1));
        assertEquals(0, workers.size());
    }

    @Test
    void regionsAreDroppedByTheBudgetAndWithTheDocument() {
        SVGData data = data("coin.svg");
        SVGGeometryCache.Entry entry = cache.entry(data);
        draw(entry, 2);
        build();
        entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        build();
        SVGGeometry region = entry.drawRegion(10, 3, 11, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        assertNotNull(region);
        long held = cache.bytes();
        // Beyond the budget, the region drawn the longest ago is dropped, never one of the current frame
        cache.setBudget(held - 1);
        cache.beginFrame();
        draw(entry, 2);
        entry.drawRegion(10, 3, 12, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, null);
        build();
        assertNull(entry.regionState(10, 3, 11, 6));
        assertEquals("built", entry.regionState(10, 3, 12, 6));
        // A previous region no longer held is not drawn
        cache.beginFrame();
        assertEquals(2, entry.drawRegion(10, 3, 13, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, region).level());
        assertFalse(entry.drawRegion(10, 3, 13, 6, CROP, VIEW, 2, PathDetail.MAX_LEVEL, 1, region).isCropped());

        // The document replaced: its regions go with it
        cache.setBudget(SVGGeometryCache.DEFAULT_BUDGET);
        build();
        SVGTestAccess.setDocument(data, SVGTestAccess.readBody(BODY));
        assertNotSame(entry, cache.entry(data));
        assertEquals(0, cache.regionCount());
    }

    @Test
    void oneBuildPerLevelAndDocument() {
        SVGData data = data("coin.svg");
        SVGGeometryCache.Entry entry = cache.entry(data);
        assertSame(entry, cache.entry(data));
        entry.prepare(2, 1);
        draw(entry, 2);
        draw(entry, 2);
        entry.prepare(2, 1);
        assertEquals(1, workers.size());
        assertEquals(1, cache.pendingBuilds());
        build();
        assertTrue(entry.isBuilt(2));
        draw(entry, 2);
        assertEquals(0, workers.size());

        // Another data of the same document: its own entry
        SVGGeometryCache.Entry other = cache.entry(SVGTestAccess.data("other.svg", data.document()));
        assertNotSame(entry, other);
        draw(other, 2);
        assertEquals(1, workers.size());
    }

    @Test
    void preparedLevelReadyWithoutDraw() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        entry.prepare(1, 1);
        build();
        assertTrue(entry.isReady());
        assertEquals(0, cache.lastFrameNearest());
        assertTrue(cache.bytes() > 0);
        assertEquals(cache.bytes(), entry.bytes());
    }

    @Test
    void levelsDrawnTheLongestAgoDroppedBeyondTheBudget() {
        SVGGeometryCache.Entry[] entries = new SVGGeometryCache.Entry[3];
        for (int i = 0; i < 3; ++i) {
            entries[i] = cache.entry(data("icon" + i + ".svg"));
            draw(entries[i], 0);
            build();
            cache.beginFrame();
        }
        long one = entries[0].bytes();
        assertEquals(3 * one, cache.bytes());

        // Each drawn again, the second one the longest ago
        draw(entries[1], 0);
        cache.beginFrame();
        draw(entries[0], 0);
        draw(entries[2], 0);
        cache.beginFrame();
        cache.setBudget(2 * one + one / 2);
        assertEquals(2 * one, cache.bytes());
        assertFalse(entries[1].isCurrent());
        assertTrue(entries[0].isCurrent());
        assertTrue(entries[2].isCurrent());
        assertEquals(2, cache.entryCount());
        assertEquals(1, cache.totalDropped());
        // Asked again: built again
        SVGGeometryCache.Entry again = cache.entry(entries[1].data());
        assertNull(draw(again, 0));
        assertEquals(1, workers.size());
    }

    @Test
    void levelDrawnDuringTheFrameNeverDropped() {
        cache.setBudget(0);
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        draw(entry, 0);
        build();
        // Published during the frame, then drawn: kept over the budget
        assertNotNull(draw(entry, 0));
        cache.setBudget(0);
        assertNotNull(draw(entry, 0));
        assertTrue(cache.bytes() > 0);

        cache.beginFrame();
        cache.setBudget(0);
        assertEquals(0, cache.bytes());
        assertFalse(entry.isCurrent());
        assertNull(draw(entry, 0));
    }

    @Test
    void documentReplacedByAReloadDropped() {
        SVGData data = data("coin.svg");
        SVGGeometryCache.Entry entry = cache.entry(data);
        draw(entry, 0);
        build();
        assertTrue(cache.bytes() > 0);

        // A build of the old document still running when the document changes
        draw(entry, 4);
        SVGTestAccess.setDocument(data, SVGTestAccess.readBody(BODY));
        assertFalse(entry.isCurrent());
        SVGGeometryCache.Entry reloaded = cache.entry(data);
        assertNotSame(entry, reloaded);
        assertEquals(0, cache.bytes());
        assertFalse(reloaded.isReady());
        build();
        assertEquals(0, cache.bytes());
        assertNull(draw(entry, 0));
        assertEquals(0, cache.pendingBuilds());

        // Unloaded: no entry, the old one dropped by the next trim
        draw(reloaded, 0);
        build();
        SVGTestAccess.setDocument(data, null);
        cache.setBudget(SVGGeometryCache.DEFAULT_BUDGET);
        assertEquals(0, cache.entryCount());
        assertEquals(0, cache.bytes());
        assertNull(cache.entry(data));
        assertEquals(List.of(), problems);
    }

    @Test
    void gradientRowsHeldByTheLevelsAndGivenBackTheNextFrame() {
        String gradients = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>"
                + "<rect width='10' height='10' fill='url(#g)' stroke='url(#g)'/>";
        SVGGradientRows rows = cache.gradientRows();
        SVGData data = SVGTestAccess.data("gradients.svg", SVGTestAccess.readBody(gradients));
        SVGGeometryCache.Entry entry = cache.entry(data);
        draw(entry, 0);
        build();
        SVGGeometry geometry = draw(entry, 0);
        assertArrayEquals(new int[]{0, 1}, entry.gradientRows(geometry));
        assertEquals(2, rows.rowCount());
        // The ramps copied into the table are dropped from the geometry and from the budget of the cache
        assertEquals(0, geometry.gradientRamps().length);
        assertEquals(2, geometry.gradientCount());
        assertEquals(0xFF, rows.ramps()[0] & 0xFF);
        assertEquals(geometry.bytes(), cache.bytes());

        // Without gradients: no rows
        SVGGeometryCache.Entry plain = cache.entry(data("plain.svg"));
        draw(plain, 0);
        build();
        assertNull(plain.gradientRows(draw(plain, 0)));
        assertEquals(2, rows.rowCount());

        // A reload drops the level drawn this frame: its rows are not given to the new document before the next one
        SVGTestAccess.setDocument(data, SVGTestAccess.readBody(gradients));
        SVGGeometryCache.Entry reloaded = cache.entry(data);
        assertEquals(0, rows.rowCount());
        draw(reloaded, 0);
        build();
        assertArrayEquals(new int[]{2, 3}, reloaded.gradientRows(draw(reloaded, 0)));
        assertNull(entry.gradientRows(geometry));

        // A level dropped by the budget gives its rows back too; free again from the next frame
        cache.beginFrame();
        cache.beginFrame();
        cache.setBudget(0);
        assertEquals(0, rows.rowCount());
        cache.setBudget(SVGGeometryCache.DEFAULT_BUDGET);
        SVGGeometryCache.Entry again = cache.entry(data);
        draw(again, 0);
        build();
        int[] reused = again.gradientRows(draw(again, 0));
        assertEquals(2, reused.length);
        assertTrue(reused[0] < 4 && reused[1] < 4);
        assertEquals(List.of(), problems);
    }

    @Test
    void closeGivesEveryRowBack() {
        SVGData data = SVGTestAccess.data("gradients.svg", SVGTestAccess.readBody("<defs><radialGradient id='g'>"
                + "<stop offset='0' stop-color='#ffffff'/><stop offset='1' stop-color='#000000'/></radialGradient>"
                + "</defs><circle cx='5' cy='5' r='5' fill='url(#g)'/>"));
        draw(cache.entry(data), 0);
        build();
        assertEquals(1, cache.gradientRows().rowCount());
        cache.close();
        assertEquals(0, cache.gradientRows().rowCount());
    }

    /*
     * With a sender (an engine with OpenGL): each level published sends its static vertices, the rows of the gradient
     * table put in them, then drops its arrays of vertices (its bytes those of the GPU and of the CPU); a level dropped
     * (reload, budget, close) gives its range back
     */
    @Test
    void publishedLevelsAreSentAndGivenBackWhenDropped() {
        RecordingSender sender = new RecordingSender();
        cache.setSender(sender);
        // A first file takes the row 0: the gradient of the second one is at the row 1
        SVGData first = SVGTestAccess.data("first.svg", SVGTestAccess.readBody("<defs><radialGradient id='g'>"
                + "<stop offset='0' stop-color='#ffffff'/><stop offset='1' stop-color='#000000'/></radialGradient>"
                + "</defs><circle cx='5' cy='5' r='5' fill='url(#g)'/>"));
        String linear = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>"
                + "<rect width='10' height='10' fill='url(#g)' stroke='black'/>";
        SVGData second = SVGTestAccess.data("second.svg", SVGTestAccess.readBody(linear));
        draw(cache.entry(first), 0);
        build();
        SVGGeometryCache.Entry entry = cache.entry(second);
        draw(entry, 0);
        build();

        assertEquals(2, sender.sent.size());
        SVGGeometry geometry = draw(entry, 0);
        assertSame(geometry, sender.sent.get(1));
        assertEquals(new TreeSet<>(List.of(0, 2)), sender.gradients.get(1));
        assertTrue(geometry.isSent());
        assertNull(geometry.staticVertices());
        assertEquals(0, geometry.bases().length);
        assertEquals(0, geometry.indices().length);
        assertTrue(geometry.vertexCount() > 0 && geometry.partCount() > 0);
        assertTrue(geometry.bytes() >= (long) geometry.vertexCount() * SVGGeometry.STATIC_VERTEX_BYTES);
        long both = cache.bytes();
        assertEquals(sender.sent.get(0).bytes() + geometry.bytes(), both);

        // A reload drops the level: its range given back
        SVGTestAccess.setDocument(second, SVGTestAccess.readBody(linear));
        cache.entry(second);
        assertEquals(List.of(geometry), sender.released);
        // The budget, then the close
        cache.beginFrame();
        cache.setBudget(0);
        assertEquals(2, sender.released.size());
        cache.setBudget(SVGGeometryCache.DEFAULT_BUDGET);
        draw(cache.entry(first), 0);
        build();
        cache.close();
        assertEquals(3, sender.released.size());
        assertEquals(List.of(), problems);
    }

    /*
     * A level its sender refuses (no memory for the shared geometry, a table too large for the GL): a failed level,
     * never drawn nor asked again, one WARNING naming the file and the level
     */
    @Test
    void levelNotSentIsAFailedLevel() {
        cache.setSender(new ISVGRangeSender() {
            @Override
            public SharedRange send(SVGGeometry geometry) {
                throw new IllegalStateException("The shared geometry is full");
            }

            @Override
            public void release(SVGGeometry geometry) {
                fail("A level not sent is not given back");
            }
        });
        List<LogEntry> logged = new ArrayList<>();
        ILogListener all = logged::add;
        Logger.AddListener(all);
        try {
            SVGGeometryCache.Entry entry = cache.entry(data("full.svg"));
            draw(entry, 0);
            build();
            assertNull(draw(entry, 0));
            assertEquals("failed", entry.state(0, 1));
            assertEquals(0, workers.size());
            assertEquals(0, cache.bytes());
            assertEquals(1, cache.totalFailures());
            List<LogEntry> warnings = new ArrayList<>();
            for (LogEntry log : logged) {
                if (log.level() == ELogLevel.WARNING)
                    warnings.add(log);
            }
            assertEquals(1, warnings.size(), String.valueOf(logged));
            assertTrue(warnings.get(0).message().contains("full.svg"), warnings.get(0).message());
            assertTrue(warnings.get(0).message().contains("The shared geometry is full"));
        } finally {
            Logger.RemoveListener(all);
        }
        problems.clear();
        cache.close();
    }

    // Records the geometries sent (with the gradients of their static vertices) and given back
    private static final class RecordingSender implements ISVGRangeSender {
        final List<SVGGeometry> sent = new ArrayList<>();
        final List<TreeSet<Integer>> gradients = new ArrayList<>();
        final List<SVGGeometry> released = new ArrayList<>();

        @Override
        public SharedRange send(SVGGeometry geometry) {
            sent.add(geometry);
            TreeSet<Integer> values = new TreeSet<>();
            for (int v = 0; v < geometry.vertexCount(); ++v)
                values.add(geometry.staticVertices().getInt(v * SVGGeometry.STATIC_VERTEX_BYTES + 56));
            gradients.add(values);
            return null;
        }

        @Override
        public void release(SVGGeometry geometry) {
            released.add(geometry);
        }
    }

    @Test
    void failedBuildWarnsOnceAndIsNotBuiltAgain() {
        cache = new SVGGeometryCache(workers, mainThread, (builder, document, level, scale, crop, reference, name) -> {
            if (level == 6)
                throw new IllegalStateException("too fine");
            return builder.build(document, level, scale, crop, reference, name);
        });
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        draw(entry, 0);
        build();
        assertEquals(0, draw(entry, 6).level());
        build();
        assertEquals("failed", entry.state(6, 1));
        assertEquals(1, problems.size());
        String message = problems.get(0).message();
        assertTrue(message.contains("coin.svg") && message.contains("level of detail 6"), message);
        assertEquals(1, cache.totalFailures());

        // The nearest level drawn, nothing asked again
        for (int i = 0; i < 3; ++i)
            assertEquals(0, draw(entry, 6).level());
        assertEquals(0, workers.size());
        assertEquals(1, problems.size());
    }

    // An Error (out of memory...) still publishes a failed level: nothing stays building, the Error goes on
    @Test
    void buildStoppedByAnErrorIsAFailedLevel() {
        cache = new SVGGeometryCache(workers, mainThread, (builder, document, level, scale, crop, reference, name) -> {
            throw new OutOfMemoryError("test: no memory for the level " + level);
        });
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        assertNull(draw(entry, 3));
        assertThrows(OutOfMemoryError.class, workers::runOne);
        mainThread.runAll();
        assertEquals(0, cache.pendingBuilds());
        assertEquals("failed", entry.state(3, 1));
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).message().contains("level of detail 3"), problems.get(0).message());

        // Not built again
        assertNull(draw(entry, 3));
        assertEquals(0, workers.size());
    }

    @Test
    void buildEndingAfterTheEngineStopsIgnored() {
        SVGGeometryCache.Entry entry = cache.entry(data("coin.svg"));
        draw(entry, 0);
        draw(entry, 2);
        // The first build ends before the stop, published after it; the second ends after it
        workers.runOne();
        cache.close();
        assertTrue(cache.isClosed());
        build();
        assertEquals(0, cache.bytes());
        assertEquals(0, cache.entryCount());
        assertFalse(entry.isCurrent());
        assertNull(draw(entry, 0));
        assertEquals(0, workers.size());
        assertEquals(List.of(), problems);
    }

    @Test
    void geometryOfTheCacheIsTheOneOfTheBuilder() {
        SVGData data = data("coin.svg");
        SVGGeometryCache.Entry entry = cache.entry(data);
        draw(entry, 1);
        build();
        SVGGeometry expected = new SVGGeometryBuilder().build(data.document(), 1, "coin.svg");
        SVGGeometry geometry = draw(entry, 1);
        assertSame(data.document(), geometry.document());
        assertArrayEquals(expected.bases(), geometry.bases());
        assertArrayEquals(expected.indices(), geometry.indices());
    }

    // Runs its tasks when asked, on the thread of the test
    private static final class ManualExecutor implements Executor {
        private final Queue<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }

        int size() {
            return tasks.size();
        }

        void runOne() {
            tasks.remove().run();
        }

        void runAll() {
            while (!tasks.isEmpty())
                runOne();
        }
    }
}
