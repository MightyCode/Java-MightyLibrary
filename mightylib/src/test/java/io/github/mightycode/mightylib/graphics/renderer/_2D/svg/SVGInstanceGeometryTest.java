package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.graphics.path.PathCrop;
import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRangeTestAccess;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.ISVGRangeSender;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryBuilder;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometryCache;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimeline;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGTimelineState;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGInstanceGeometry.*;
import static org.junit.jupiter.api.Assertions.*;

/*
 * The instance geometry of a renderer, without GL: the elements its handles change rebuilt with their trim, dash
 * offset and clips. Oracle: the shared geometry of a file where the same change is written.
 */
class SVGInstanceGeometryTest {
    // The bytes of a static vertex that name its element and gradient: compared apart
    private static final int ELEMENT_BYTES_AT = 52;

    private final SVGGeometryBuilder builder = new SVGGeometryBuilder();
    private final SVGElementStates states = new SVGElementStates();
    private final SVGInstanceGeometry instance = new SVGInstanceGeometry();

    private SVGGeometry geometry(String body) {
        return builder.build(SVGTestAccess.readBody(body), 0, "test");
    }

    private SVGInstanceGeometry build(SVGGeometry geometry) {
        states.update(geometry, null);
        builder.buildInstance(geometry, states.overrides(), states.matrices(), "test", instance);
        return instance;
    }

    // The instance vertices and indices of a run are those of the elements [first, end) of the oracle, the element
    // numbers aside
    private static void assertSameAsFile(SVGInstanceGeometry instance, int run, SVGGeometry oracle, int first,
                                         int end) {
        int firstVertex = Integer.MAX_VALUE, endVertex = 0;
        for (int part = 0; part < oracle.partCount(); ++part) {
            int element = oracle.part(part, SVGGeometry.PART_ELEMENT);
            if (element < first || element >= end)
                continue;
            firstVertex = Math.min(firstVertex, oracle.part(part, SVGGeometry.PART_FIRST_VERTEX));
            endVertex = Math.max(endVertex, oracle.part(part, SVGGeometry.PART_FIRST_VERTEX)
                    + oracle.part(part, SVGGeometry.PART_VERTEX_COUNT));
        }
        int firstIndex = instance.run(run, RUN_FIRST_INDEX), endIndex = instance.run(run, RUN_END_INDEX);
        int oracleFirstIndex = oracle.elementIndexStart(first), oracleEndIndex = oracle.elementIndexStart(end);
        assertEquals(oracleEndIndex - oracleFirstIndex, endIndex - firstIndex, "indices of run " + run);
        if (endIndex == firstIndex)
            return;
        IntBuffer indices = instance.indices();
        IntBuffer oracleIndices = oracle.staticIndices();
        int instanceFirstVertex = Integer.MAX_VALUE;
        for (int i = firstIndex; i < endIndex; ++i)
            instanceFirstVertex = Math.min(instanceFirstVertex, indices.get(i));
        for (int i = 0; i < endIndex - firstIndex; ++i)
            assertEquals(oracleIndices.get(oracleFirstIndex + i) - firstVertex,
                    indices.get(firstIndex + i) - instanceFirstVertex, "index " + i);
        ByteBuffer vertices = instance.vertices();
        ByteBuffer oracleVertices = oracle.staticVertices();
        for (int v = 0; v < endVertex - firstVertex; ++v) {
            for (int b = 0; b < SVGGeometry.STATIC_VERTEX_BYTES; b += 4) {
                if (b == ELEMENT_BYTES_AT)
                    continue;
                int at = (instanceFirstVertex + v) * SVGGeometry.STATIC_VERTEX_BYTES + b;
                int oracleAt = (firstVertex + v) * SVGGeometry.STATIC_VERTEX_BYTES + b;
                assertEquals(oracleVertices.getFloat(oracleAt), vertices.getFloat(at), 1e-4f,
                        "byte " + b + " of vertex " + v);
            }
        }
    }

    @Test
    void aWholeTrimGivesTheOriginalParts() {
        // The dash offset of the file plus one pattern: its own geometry, the same dashes
        String body = "<path d='M0 0 L40 0 L40 30' fill='red' stroke='blue' stroke-width='2'"
                + " stroke-dasharray='4 2'/>";
        SVGGeometry geometry = geometry(body);
        SVGGeometry withId = geometry(body.replace("<path", "<path id='p'"));
        states.get("p").setTrim(0, 1).setDashOffset(6);
        SVGInstanceGeometry built = build(withId);
        assertEquals(1, built.runCount());
        assertEquals(0, built.run(0, RUN_FIRST_ELEMENT));
        assertEquals(1, built.run(0, RUN_END_ELEMENT));
        assertEquals(0, built.run(0, RUN_SHARED_FIRST_INDEX));
        assertEquals(withId.indexCount(), built.run(0, RUN_SHARED_END_INDEX));
        assertSameAsFile(built, 0, geometry, 0, 1);
    }

    @Test
    void halfOfALineIsTheFileOfHalfTheLine() {
        SVGGeometry geometry = geometry("<rect width='5' height='5'/><path id='p' d='M0 0 L100 0' stroke='black'"
                + " stroke-width='2' fill='none'/><rect y='10' width='5' height='5'/>");
        states.get("p").setTrim(0, 0.5f);
        SVGInstanceGeometry built = build(geometry);
        assertEquals(1, built.runCount());
        assertEquals(1, built.run(0, RUN_FIRST_ELEMENT));
        assertEquals(2, built.run(0, RUN_END_ELEMENT));
        assertEquals(geometry.elementIndexStart(1), built.run(0, RUN_SHARED_FIRST_INDEX));
        assertEquals(geometry.elementIndexStart(2), built.run(0, RUN_SHARED_END_INDEX));
        assertSameAsFile(built, 0, geometry("<path d='M0 0 L50 0' stroke='black' stroke-width='2' fill='none'/>"),
                0, 1);
        // The box of the half line
        assertEquals(50, built.maxX(), 0.5f);
    }

    @Test
    void trimOfAGroupInSequenceOrEach() {
        String group = "<g id='g'><path d='M0 0 L100 0' stroke='black' fill='none'/>"
                + "<path d='M0 10 L100 10' stroke='black' fill='none'/></g>";
        SVGGeometry geometry = geometry(group);
        // In sequence: the first line whole, the second one empty
        states.get("g").setTrim(0, 0.5f);
        SVGInstanceGeometry built = build(geometry);
        assertEquals(1, built.runCount());
        assertSameAsFile(built, 0, geometry("<path d='M0 0 L100 0' stroke='black' fill='none'/>"), 0, 1);
        // Each: both halves
        states.get("g").setTrimMode(ESVGTrimMode.EACH);
        built = build(geometry);
        assertSameAsFile(built, 0, geometry("<path d='M0 0 L50 0' stroke='black' fill='none'/>"
                + "<path d='M0 10 L50 10' stroke='black' fill='none'/>"), 0, 2);
    }

    @Test
    void dashOffsetIsTheOneWrittenInTheFile() {
        SVGGeometry geometry = geometry("<path id='p' d='M0 0 L50 0 L50 20' stroke='black' fill='none'"
                + " stroke-dasharray='5 3'/>");
        states.get("p").setDashOffset(3);
        assertSameAsFile(build(geometry), 0, geometry("<path d='M0 0 L50 0 L50 20' stroke='black' fill='none'"
                + " stroke-dasharray='5 3' stroke-dashoffset='3'/>"), 0, 1);
    }

    @Test
    void movedUnderAClipIsTheFileWhereTheMoveIsWritten() {
        String clip = "<clipPath id='c'><rect width='10' height='10'/></clipPath>";
        SVGGeometry geometry = geometry(clip + "<g clip-path='url(#c)'><rect id='m' x='5' y='5' width='10'"
                + " height='10' stroke='black'/></g>");
        states.get("m").setPosition(-3, 0);
        SVGInstanceGeometry built = build(geometry);
        assertSameAsFile(built, 0, geometry(clip + "<g clip-path='url(#c)'><rect x='5' y='5' width='10'"
                + " height='10' stroke='black' transform='translate(-3 0)'/></g>"), 0, 1);
        // Its box once moved: inside the clip
        assertTrue(built.maxX() <= 10.5f, String.valueOf(built.maxX()));
    }

    @Test
    void aMovedClipIsTheFileWhereItIsWritten() {
        SVGGeometry geometry = geometry("<clipPath id='c'><rect id='cr' width='10' height='10'/></clipPath>"
                + "<circle cx='8' cy='5' r='6' clip-path='url(#c)'/><rect width='1' height='1'/>"
                + "<circle cx='8' cy='25' r='6' clip-path='url(#c)'/>");
        states.get("c").setPosition(2, 0);
        states.get("cr").setScale(1.5f, 1f);
        SVGInstanceGeometry built = build(geometry);
        // Two runs around the element left alone
        assertEquals(2, built.runCount());
        // The shape of the clip scaled around the center of its box (5, 5), then the clip path moved
        String written = "<clipPath id='c' transform='translate(2 0)'><rect width='10' height='10'"
                + " transform='translate(5 5) scale(1.5 1) translate(-5 -5)'/></clipPath>"
                + "<circle cx='8' cy='5' r='6' clip-path='url(#c)'/><rect width='1' height='1'/>"
                + "<circle cx='8' cy='25' r='6' clip-path='url(#c)'/>";
        SVGGeometry oracle = geometry(written);
        assertSameAsFile(built, 0, oracle, 0, 1);
        assertSameAsFile(built, 1, oracle, 2, 3);
    }

    @Test
    void buildingAgainAllocatesNothingOnceGrown() {
        SVGGeometry geometry = geometry("<g id='g'><path id='p' d='M0 0 C20 40 40 -20 60 30' stroke='black'"
                + " fill='none' stroke-dasharray='4 2'/><circle cx='30' cy='30' r='12' stroke='blue'/></g>");
        SVGElementState trim = states.get("g").setTrim(0, 0.5f);
        SVGElementState dashes = states.get("p").setDashOffset(1f);
        build(geometry);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++) {
                trim.setTrim(0, 0.2f + (i % 50) * 0.01f);
                dashes.setDashOffset(i * 0.25f);
                build(geometry);
            }
        }, 200);
    }

    @Test
    void buildingAgainWithAClipAllocatesNothingOnceGrown() {
        SVGGeometry geometry = geometry("<clipPath id='c'><rect width='60' height='60'/></clipPath>"
                + "<g clip-path='url(#c)'><circle id='o' cx='30' cy='30' r='12' stroke='blue'/></g>");
        SVGElementState moved = states.get("o");
        build(geometry);
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++) {
                moved.setPosition(i % 7, 1);
                build(geometry);
            }
        }, 200);
    }

    // ---- The animations of the geometry ----

    // The instance geometry of a file at a time of its animations
    private SVGInstanceGeometry at(SVGGeometry geometry, float time) {
        SVGTimelineState play = SVGTimeline.of(geometry.document()).newState();
        play.seek(time);
        play.evaluate(time);
        states.setAnimation(play);
        states.animationChanged(true);
        return build(geometry);
    }

    @Test
    void anAnimatedBasicShapeIsTheShapeWrittenWithTheValuesOfTheTime() {
        SVGGeometry geometry = geometry("<rect width='5' height='5'/>"
                + "<circle cx='30' cy='30' r='10' fill='red'><animate attributeName='r' from='10' to='20' dur='2s'/>"
                + "<animate attributeName='cy' by='10' dur='2s'/></circle>"
                + "<rect x='10' y='60' width='20' height='30' rx='2'>"
                + "<animate attributeName='width' to='40' dur='2s'/>"
                + "<animate attributeName='rx' from='2' to='10' dur='2s'/></rect>"
                + "<ellipse cx='80' cy='30' rx='10' ry='5'><animate attributeName='ry' to='15' dur='2s'/></ellipse>"
                + "<line x2='10' stroke='black'><animate attributeName='x2' to='30' dur='2s'/></line>");
        SVGGeometry oracle = geometry("<rect width='5' height='5'/><circle cx='30' cy='35' r='15' fill='red'/>"
                + "<rect x='10' y='60' width='30' height='30' rx='6'/><ellipse cx='80' cy='30' rx='10' ry='10'/>"
                + "<line x2='20' stroke='black'/>");
        SVGInstanceGeometry built = at(geometry, 1);
        // The rectangle no animation changes stays in the level
        assertEquals(1, built.runCount());
        assertEquals(1, built.run(0, RUN_FIRST_ELEMENT));
        assertEquals(5, built.run(0, RUN_END_ELEMENT));
        assertSameAsFile(built, 0, oracle, 1, 5);
        // The box holds every value: the circle at its largest radius and lowest center
        assertTrue(states.boxMoved());
        assertEquals(60, states.boxMaxY() < 90 ? states.boxMaxY() : 60, 1e-4f);
        assertTrue(states.boxMinX() <= 0 && states.boxMaxX() >= 90);
        // After the animations: the file, no geometry of its own
        at(geometry, 3);
        assertEquals(0, states.overrides().instanceCount());
    }

    @Test
    void aShapeThatGrowsFromNothingIsBuiltByItsAnimation() {
        SVGGeometry geometry = geometry("<circle cx='30' cy='30' r='0' fill='red'>"
                + "<animate attributeName='r' values='0;16' dur='2s'/></circle>");
        // The file draws nothing: the element is there for the animation
        assertTrue(geometry.isEmpty());
        assertEquals(1, geometry.elementCount());
        SVGInstanceGeometry built = at(geometry, 1);
        assertEquals(1, built.runCount());
        assertSameAsFile(built, 0, geometry("<circle cx='30' cy='30' r='8' fill='red'/>"), 0, 1);
        assertTrue(states.boxMoved());
        assertEquals(46, states.boxMaxX(), 1e-4f);
        // A shape that draws nothing and that no animation changes is still left out
        assertEquals(0, geometry("<circle r='0'/><rect width='0' height='4'/>").elementCount());
    }

    // A ring that grows from nothing: while half the width of its stroke reaches its center, its stroke is a full
    // disc, made as one (the outline of such a stroke overlaps itself at every join: the bound of the crossings, a
    // frame of several seconds); then the ring written with the values of the time
    @Test
    void theStrokeOfAnAnimatedCircleSmallerThanItsWidthIsADisc() {
        SVGGeometry geometry = geometry("<circle cx='30' cy='30' r='0' fill='none' stroke='blue' stroke-width='6'>"
                + "<animate attributeName='r' values='0;28' dur='2.8s'/></circle>");
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            // r from 0.001 to 3: nothing reported, a disc of radius r + 3, its edge half a pixel of the level in (its
            // fringe draws the rest, as for any stroke turned into a fill)
            float inset = 0.5f * (float) Math.sqrt(2);
            for (float time : new float[]{0.0001f, 0.001f, 0.01f, 0.1f, 0.2f, 0.3f}) {
                SVGInstanceGeometry built = at(geometry, time);
                assertFalse(built.isEmpty(), "at " + time);
                assertEquals(30 + time * 10 + 3 - inset, built.maxX(), 0.15f, "at " + time);
            }
            assertEquals(List.of(), problems);
        } finally {
            Logger.RemoveListener(listener);
        }
        // Wider than its stroke: the ring of the file
        assertSameAsFile(at(geometry, 1), 0, geometry("<circle cx='30' cy='30' r='10' fill='none' stroke='blue'"
                + " stroke-width='6'/>"), 0, 1);
    }

    @Test
    void anAnimatedStrokeIsTheStrokeWrittenWithTheValuesOfTheTime() {
        SVGGeometry geometry = geometry("<path d='M0 0 L40 0 L40 30' fill='none' stroke='blue' stroke-width='2'"
                + " stroke-dasharray='4 4'><animate attributeName='stroke-width' to='6' dur='2s'/>"
                + "<animate attributeName='stroke-dasharray' values='4 4;12 8' dur='2s'/>"
                + "<animate attributeName='stroke-dashoffset' to='4' dur='2s'/></path>"
                // No stroke in the file: built for its animated width; dashes given to a line without any
                + "<path d='M0 50 L40 50' stroke='black' stroke-width='0'>"
                + "<animate attributeName='stroke-width' values='0;4' dur='2s'/>"
                + "<animate attributeName='stroke-dasharray' to='6 2' dur='2s'/></path>"
                // Inherited from a group, in pixels (extruded by the shader: the width of its vertices)
                + "<g stroke-width='1' stroke='red' fill='none'><animate attributeName='stroke-width' to='5' dur='2s'/>"
                + "<path d='M0 70 L40 70' vector-effect='non-scaling-stroke'/></g>");
        SVGGeometry oracle = geometry("<path d='M0 0 L40 0 L40 30' fill='none' stroke='blue' stroke-width='3.8'"
                + " stroke-dasharray='7.6 5.8' stroke-dashoffset='1.8'/>"
                + "<path d='M0 50 L40 50' stroke='black' stroke-width='1.8'/>"
                + "<g stroke-width='2.8' stroke='red' fill='none'><path d='M0 70 L40 70'"
                + " vector-effect='non-scaling-stroke'/></g>");
        assertEquals(3, geometry.elementCount());
        SVGInstanceGeometry built = at(geometry, 0.9f);
        assertEquals(1, built.runCount());
        assertSameAsFile(built, 0, oracle, 0, 3);
        // Dashes given to a line without any, not of the same length as none: from the middle of the time only
        built = at(geometry, 1.5f);
        assertSameAsFile(built, 0, geometry("<path d='M0 0 L40 0 L40 30' fill='none' stroke='blue'"
                + " stroke-width='5' stroke-dasharray='10 7' stroke-dashoffset='3'/>"
                + "<path d='M0 50 L40 50' stroke='black' stroke-width='3' stroke-dasharray='6 2'/>"
                + "<g stroke-width='4' stroke='red' fill='none'><path d='M0 70 L40 70'"
                + " vector-effect='non-scaling-stroke'/></g>"), 0, 3);
    }

    @Test
    void aMorphedPathIsThePathWrittenWithTheValuesOfTheTime() {
        SVGGeometry geometry = geometry("<path d='M10 10 L50 10 L50 50 Z' fill='red' stroke='black'>"
                + "<animate attributeName='d' to='M10 30 L70 10 L50 50 Z' dur='2s'/></path>"
                + "<path d='M0 60 C10 60 20 70 30 70' fill='none' stroke='black'>"
                + "<animate attributeName='d' values='M0 60 C10 60 20 70 30 70;M0 80 C10 100 20 70 50 70' dur='2s'/>"
                + "</path><polygon points='90,10 130,10 110,50'>"
                + "<animate attributeName='points' to='100,20 150,10 110,40' dur='2s'/></polygon>"
                // Other commands: the first value, then the second
                + "<path d='M0 100 L10 100'  stroke='black'>"
                + "<animate attributeName='d' values='M0 100 L10 100;M0 100 Q5 110 10 100' dur='2s'/></path>");
        SVGGeometry oracle = geometry("<path d='M10 20 L60 10 L50 50 Z' fill='red' stroke='black'/>"
                + "<path d='M0 70 C10 80 20 70 40 70' fill='none' stroke='black'/>"
                + "<polygon points='95,15 140,10 110,45'/><path d='M0 100 Q5 110 10 100' stroke='black'/>");
        SVGInstanceGeometry built = at(geometry, 1);
        assertEquals(1, built.runCount());
        assertSameAsFile(built, 0, oracle, 0, 4);
    }

    @Test
    void anAnimatedGeometryBuiltAgainAllocatesNothingOnceGrown() {
        SVGGeometry geometry = geometry("<circle cx='30' cy='30' r='4' fill='red' stroke='blue'"
                + " stroke-dasharray='4 2'><animate attributeName='r' values='4;12;4' dur='1s'"
                + " repeatCount='indefinite'/>"
                + "<animate attributeName='stroke-dasharray' values='4 2;8 6;4 2' dur='1s' repeatCount='indefinite'/>"
                + "<animate attributeName='stroke-width' values='1;3;1' dur='1s' repeatCount='indefinite'/></circle>"
                + "<path d='M0 60 L40 60 L40 90' fill='none' stroke='black'>"
                + "<animate attributeName='d' values='M0 60 L40 60 L40 90;M0 70 L50 60 L30 90' dur='1s'"
                + " repeatCount='indefinite'/></path>");
        SVGTimelineState play = SVGTimeline.of(geometry.document()).newState();
        states.setAnimation(play);
        int[] versions = {0};
        Runnable frame = () -> {
            float time = 0.013f * ++versions[0];
            play.advance(time);
            play.evaluate(time);
            states.animationChanged(true);
            build(geometry);
        };
        frame.run();
        assertEquals(2, states.overrides().instanceCount());
        int version = states.overrides().version();
        frame.run();
        assertNotEquals(version, states.overrides().version());
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                frame.run();
        }, 200);
    }

    // The stroke of a closed shape turned into a fill has a hole (two contours) and its joins cross
    @Test
    void anAnimatedRingBuiltAgainAllocatesNothingOnceGrown() {
        SVGGeometry geometry = geometry("<circle cx='30' cy='30' r='4' fill='none' stroke='blue' stroke-width='3'>"
                + "<animate attributeName='r' values='4;12;4' dur='1s' repeatCount='indefinite'/></circle>");
        SVGTimelineState play = SVGTimeline.of(geometry.document()).newState();
        states.setAnimation(play);
        int[] frames = {0};
        Runnable frame = () -> {
            float time = 0.013f * ++frames[0];
            play.advance(time);
            play.evaluate(time);
            states.animationChanged(true);
            build(geometry);
        };
        frame.run();
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; i++)
                frame.run();
        }, 200);
    }

    // ---- Its range of the shared geometry (SVGGeometryCache.buildInstance) ----

    // Ranges without buffers: a new one for a build without range held, the one held rewritten in place; or a failure
    private static final class InstanceSender implements ISVGRangeSender {
        final List<SharedRange> released = new ArrayList<>();
        int sent;
        boolean full;

        @Override
        public SharedRange send(SVGGeometry geometry) {
            return null;
        }

        @Override
        public void release(SVGGeometry geometry) {
        }

        @Override
        public SharedRange sendInstance(SVGInstanceGeometry instance, SharedRange previous) {
            if (full)
                throw new IllegalStateException("no buffer of the new capacity");
            ++sent;
            return previous != null ? previous : SharedRangeTestAccess.range(BatchFormats.SVG, sent,
                    instance.vertexCount(), instance.indices().remaining());
        }

        @Override
        public void releaseInstance(SharedRange range) {
            released.add(range);
            SharedRangeTestAccess.release(range);
        }
    }

    private SharedRange buildIn(SVGGeometryCache cache, SVGGeometry geometry, SharedRange previous) {
        states.update(geometry, null);
        return cache.buildInstance(geometry, states.overrides(), states.matrices(), "test", null, instance, previous);
    }

    @Test
    void theRangeOfAnInstanceIsCountedHeldAndGivenBack() {
        SVGGeometryCache cache = new SVGGeometryCache(Runnable::run, Runnable::run);
        InstanceSender sender = new InstanceSender();
        cache.setSender(sender);
        SVGGeometry geometry = geometry("<path id='p' d='M0 0 L100 0' stroke='black' stroke-width='2' fill='none'/>");
        SVGElementState trim = states.get("p").setTrim(0, 0.5f);

        SharedRange range = buildIn(cache, geometry, null);
        assertNotNull(range);
        assertEquals(1, cache.instanceRanges());
        assertEquals(instance.bytes(), cache.instanceBytes());
        // The builds of the frame counted once it is complete
        cache.beginFrame();
        assertEquals(1, cache.lastFrameInstanceBuilds());
        // Built again: the range held rewritten, still one
        trim.setTrim(0, 0.75f);
        assertSame(range, buildIn(cache, geometry, range));
        assertEquals(1, cache.instanceRanges());
        assertEquals(instance.bytes(), cache.instanceBytes());
        // Nothing drawn: the range given back
        trim.setTrim(0.5f, 0.5f);
        assertNull(buildIn(cache, geometry, range));
        assertTrue(instance.isEmpty());
        assertEquals(List.of(range), sender.released);
        assertEquals(0, cache.instanceRanges());
        assertEquals(0, cache.instanceBytes());
        // Drawn again: a new range, then given back by its renderer
        trim.setTrim(0, 0.5f);
        SharedRange again = buildIn(cache, geometry, null);
        assertNotSame(range, again);
        assertEquals(1, cache.instanceRanges());
        cache.releaseInstance(again);
        assertEquals(0, cache.instanceRanges());
        assertEquals(0, cache.instanceBytes());
        assertTrue(again.isReleased());
    }

    // No memory for the shared geometry: nothing held, the failure kept for the renderer (drawn whole), until a build
    // sent
    @Test
    void anInstanceNotSentHoldsNothingAndSaysWhy() {
        SVGGeometryCache cache = new SVGGeometryCache(Runnable::run, Runnable::run);
        InstanceSender sender = new InstanceSender();
        cache.setSender(sender);
        SVGGeometry geometry = geometry("<path id='p' d='M0 0 L100 0' stroke='black' stroke-width='2' fill='none'/>");
        SVGElementState trim = states.get("p").setTrim(0, 0.5f);
        SharedRange range = buildIn(cache, geometry, null);
        assertNull(instance.sendFailure());

        sender.full = true;
        trim.setTrim(0, 0.75f);
        assertNull(buildIn(cache, geometry, range));
        assertEquals("no buffer of the new capacity", instance.sendFailure());
        assertEquals(List.of(range), sender.released);
        assertEquals(0, cache.instanceRanges());
        assertEquals(0, cache.instanceBytes());
        // Without a range held either
        assertNull(buildIn(cache, geometry, null));
        assertNotNull(instance.sendFailure());
        assertEquals(0, cache.instanceRanges());

        sender.full = false;
        assertNotNull(buildIn(cache, geometry, null));
        assertNull(instance.sendFailure());
        assertEquals(1, cache.instanceRanges());
    }

    // A trimmed path of 60 curves at a level so fine that each is cut at the bound of the flattener: more points than
    // the tessellator fills. The instance build says why, without a WARNING (its renderer warns once)
    @Test
    void aFillDroppedByTheInstanceIsToldWithoutAWarning() {
        StringBuilder d = new StringBuilder("M0 0");
        for (int i = 0; i < 60; ++i)
            d.append(" c0 100 10 100 10 0");
        String body = "<path id='p' d='" + d + "' fill='red' stroke='black' stroke-width='2'/>";
        SVGGeometry[] fine = new SVGGeometry[1];
        // The geometry of the file at that level warns for its own fills (expected here)
        OutputCapture.errorsOf(() -> fine[0] = builder.build(SVGTestAccess.readBody(body), 30, "test"));
        states.get("p").setTrim(0, 0.5f);
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            build(fine[0]);
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems);
        assertNotNull(instance.fillFailure());
        assertTrue(instance.fillFailure().contains("points once flattened"), instance.fillFailure());

        // At the level 0, every fill made: nothing to tell
        build(geometry(body));
        assertNull(instance.fillFailure());
        assertFalse(instance.isEmpty());
    }

    // The ceiling of a renderer: below the level whose instance failed, for its document only; one WARNING
    @Test
    void theCeilingOfARendererFallsBelowAFailedLevelOnce() {
        SVGLevelCeiling ceiling = new SVGLevelCeiling();
        Object document = new Object(), other = new Object();
        assertEquals(PathDetail.MAX_LEVEL, ceiling.of(document));
        assertTrue(ceiling.allows(document, 20));
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            OutputCapture.errorsOf(() -> ceiling.failed(document, 20, "porthole.svg", "too many crossings"));
            // Not built again at that level nor finer, the coarser one asked
            assertFalse(ceiling.allows(document, 20));
            assertFalse(ceiling.allows(document, 25));
            assertTrue(ceiling.allows(document, 19));
            assertEquals(19, ceiling.of(document));
            // Failed again lower: lower, without another WARNING
            ceiling.failed(document, 19, "porthole.svg", "too many crossings");
            assertEquals(18, ceiling.of(document));
            ceiling.failed(document, PathDetail.MIN_LEVEL, "porthole.svg", "too many crossings");
            assertEquals(PathDetail.MIN_LEVEL, ceiling.of(document));
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(1, problems.size());
        assertTrue(problems.get(0).message().contains("porthole.svg")
                && problems.get(0).message().contains("level of detail 20"), problems.get(0).message());
        // Another document (setSVG, a reload): no ceiling
        assertEquals(PathDetail.MAX_LEVEL, ceiling.of(other));
        assertTrue(ceiling.allows(other, 20));
    }

    // The instance of a geometry made for three pixels per virtual pixel has its non-scaling strokes three times wider
    @Test
    void anInstanceHasTheScaleOfItsGeometry() {
        SVGDocument document = SVGTestAccess.readBody("<clipPath id='k'><rect width='50' height='100'/></clipPath>"
                + "<path id='p' d='M10 50 H90' stroke='black' stroke-width='4' fill='none'"
                + " vector-effect='non-scaling-stroke' clip-path='url(#k)'/>");
        states.get("p").setTrim(0, 0.9f);
        float[] heights = new float[2];
        for (int i = 0; i < 2; ++i) {
            SVGInstanceGeometry built = build(builder.build(document, 0, 1 + 2 * i, null, null, "test"));
            heights[i] = built.maxY() - built.minY();
        }
        // Widths of 4 and 12 pixels of the level, the outline half a pixel in on each side
        assertEquals((3 * 4 - 1) / (4f - 1), heights[1] / heights[0], 0.01f, heights[0] + " then " + heights[1]);
    }

    // On a region, the instance is cropped where its handles show it: a circle moved by 100, seen on its right edge
    @Test
    void anInstanceOnARegionIsCroppedWhereItsHandlesShowIt() {
        SVGDocument document = SVGTestAccess.readBody("<circle id='c' cx='50' cy='50' r='40' fill='red'"
                + " stroke='black' stroke-width='2' stroke-linejoin='round'/>");
        SVGGeometry reference = builder.build(document, 0, "test");
        SVGGeometry whole = builder.build(document, 8, "test");
        SVGGeometry region = builder.build(document, 8, 1, new PathCrop(189, 49, 191, 51), reference, "test");
        states.get("c").setPosition(100, 0).setTrim(0, 0.99f);
        int onWhole = build(whole).vertexCount();
        SVGInstanceGeometry cropped = build(region);
        assertTrue(cropped.vertexCount() * 4 < onWhole, cropped.vertexCount() + " of " + onWhole);
        // Its vertices where it is drawn: some of them in the view
        float[] m = states.matrices();
        ByteBuffer vertices = cropped.vertices();
        int seen = 0;
        for (int v = 0; v < cropped.vertexCount(); ++v) {
            float x = vertices.getFloat(v * SVGGeometry.STATIC_VERTEX_BYTES);
            float y = vertices.getFloat(v * SVGGeometry.STATIC_VERTEX_BYTES + 4);
            float drawnX = m[0] * x + m[2] * y + m[4], drawnY = m[1] * x + m[3] * y + m[5];
            if (drawnX >= 189 && drawnX <= 191 && drawnY >= 49 && drawnY <= 51)
                ++seen;
        }
        assertTrue(seen > 10, "vertices seen: " + seen);
    }

    // Moved by a handle: drawn by its matrix on a whole level, by its own geometry on a region (made in the pose of
    // the file), keyed by its composition
    @Test
    void aMovedElementOnARegionIsAnInstanceElement() {
        SVGDocument document = SVGTestAccess.readBody("<circle id='c' cx='50' cy='50' r='40' fill='red'/>"
                + "<rect width='5' height='5'/>");
        SVGGeometry whole = builder.build(document, 4, "test");
        SVGGeometry region = builder.build(document, 4, 1, new PathCrop(80, 40, 100, 60), whole, "test");
        SVGElementState c = states.get("c").setPosition(10, 0);
        states.update(whole, null);
        assertEquals(0, states.overrides().instanceCount());
        states.update(region, null);
        assertEquals(1, states.overrides().instanceCount());
        assertTrue(states.overrides().isInstance(0));
        int version = states.overrides().version();
        c.setPosition(20, 0);
        states.update(region, null);
        assertNotEquals(version, states.overrides().version());
        // Back to the pose of the file: nothing of its own
        c.setPosition(0, 0);
        states.update(region, null);
        assertEquals(0, states.overrides().instanceCount());
    }
}
