package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.TestFiles;
import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.concurrent.CopyOnWriteArrayList;

import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_FILL;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_FRINGE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.KIND_STROKE;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_ELEMENT;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_EXTRA;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_INDEX;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_FIRST_VERTEX;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_INDEX_COUNT;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_KIND;
import static io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal.SVGGeometry.PART_VERTEX_COUNT;
import static org.junit.jupiter.api.Assertions.*;

class SVGGeometryTest {
    private static final float EPSILON = 1e-4f;

    private final SVGGeometryBuilder builder = new SVGGeometryBuilder();

    private SVGGeometry build(String body, int level) {
        SVGGeometry geometry = builder.build(SVGTestAccess.readBody(body), level, "test");
        assertConsistent(geometry);
        return geometry;
    }

    private static int[][] partsOf(SVGGeometry geometry) {
        int[][] parts = new int[geometry.partCount()][];
        for (int i = 0; i < parts.length; ++i)
            parts[i] = new int[]{geometry.part(i, PART_ELEMENT), geometry.part(i, PART_KIND)};
        return parts;
    }

    @Test
    void elementsInTheOrderOfTheTreeAndOfPaintOrder() {
        SVGGeometry geometry = build("<rect id='a' x='10' y='10' width='20' height='20' fill='red' stroke='blue'/>"
                + "<circle id='b' cx='50' cy='50' r='10' fill='green' stroke='black' paint-order='stroke'/>", 0);
        assertEquals(2, geometry.elementCount());
        assertEquals("a", geometry.element(0).shape().id());
        assertEquals("b", geometry.element(1).shape().id());
        assertArrayEquals(new int[][]{{0, KIND_FILL}, {0, KIND_FRINGE}, {0, KIND_STROKE},
                {1, KIND_STROKE}, {1, KIND_FILL}, {1, KIND_FRINGE}}, partsOf(geometry));
        assertEquals(0xFF0000FF, geometry.element(0).fillColor());
        assertEquals(0x0000FFFF, geometry.element(0).strokeColor());
        assertEquals(1f, geometry.element(0).strokeWidth());
    }

    @Test
    void hiddenShapesAreLeftOut() {
        SVGGeometry geometry = build("<g display='none'><rect id='h1' width='10' height='10'/></g>"
                + "<rect id='h2' width='10' height='10' visibility='hidden'/>"
                + "<g visibility='hidden'><rect id='v' width='10' height='10' visibility='visible'/></g>"
                + "<rect id='nothing' width='10' height='10' fill='none'/>"
                + "<rect id='noWidth' width='10' height='10' fill='none' stroke='red' stroke-width='0'/>"
                + "<rect id='empty' width='0' height='10'/>", 0);
        assertEquals(1, geometry.elementCount());
        assertEquals("v", geometry.element(0).shape().id());
    }

    @Test
    void opacitiesOfTheGroupsMultipliedIntoEachShape() {
        SVGGeometry geometry = build("<g opacity='0.5'><g opacity='0.5'><rect width='10' height='10' opacity='0.5'"
                + " fill-opacity='0.5' stroke='black' stroke-opacity='0.25'/></g></g>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertEquals(0.0625f, element.fillOpacity(), EPSILON);
        assertEquals(0.03125f, element.strokeOpacity(), EPSILON);
        assertEquals(element.fillOpacity(), element.opacity(KIND_FRINGE));
        assertEquals(element.strokeOpacity(), element.opacity(KIND_STROKE));
    }

    @Test
    void transformationFromTheShapeToTheRoot() {
        SVGGeometry geometry = build("<defs><rect id='r' width='10' height='10'/></defs>"
                + "<g transform='translate(10 0)'><g transform='scale(2)'><use href='#r' x='5' y='1'/></g></g>", 0);
        Vector2f corner = geometry.element(0).transform().transformPosition(new Vector2f(10, 10));
        assertEquals(new Vector2f(40, 22), corner);
        // The box of the vertices in the root, without stroke
        assertBox(geometry, 20, 2, 40, 22);
    }

    @Test
    void dashesInTheUnitsOfTheShape() {
        String body = "<g transform='scale(3)'><path d='M0 0 H100' stroke='black' stroke-width='2'"
                + " stroke-dasharray='10 10' fill='none'/></g>";
        for (int level : new int[]{-2, 0, 6}) {
            SVGGeometry geometry = build(body, level);
            assertEquals(1, geometry.partCount());
            TreeSet<Float> xs = new TreeSet<>();
            for (int i = 0; i < geometry.vertexCount(); ++i) {
                float x = geometry.bases()[i * 2];
                assertTrue(x % 20f <= 10f + EPSILON, "a vertex in a gap: " + x);
                xs.add(x);
            }
            assertEquals(new TreeSet<>(List.of(0f, 10f, 20f, 30f, 40f, 50f, 60f, 70f, 80f, 90f)), xs);
            // Half the width scaled by the transformation around the vertices
            assertBox(geometry, -3, -3, 273, 3);
        }
    }

    @Test
    void nonScalingStrokeMarkedAndInPixels() {
        SVGGeometry geometry = build("<path d='M10 10 H90' stroke='black' stroke-width='4' fill='none'"
                + " vector-effect='non-scaling-stroke'/>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertTrue(element.nonScalingStroke());
        assertEquals(4f, element.strokeWidth());
        // Its width is not in the box but in the margin in pixels: half width, fringe
        assertBox(geometry, 10, 10, 90, 10);
        assertTrue(geometry.pixelMargin() >= 3f, String.valueOf(geometry.pixelMargin()));

        SVGGeometry scaling = build("<path d='M10 10 H90' stroke='black' stroke-width='4' fill='none'/>", 0);
        assertFalse(scaling.element(0).nonScalingStroke());
        assertBox(scaling, 8, 8, 92, 12);
    }

    @Test
    void currentColorLeftToTheRenderer() {
        SVGGeometry geometry = build("<rect width='10' height='10' fill='currentColor' color='#ff8000'"
                + " stroke='currentColor'/>", 0);
        SVGGeometry.Element element = geometry.element(0);
        assertEquals(ESVGPaintType.CURRENT_COLOR, element.fillType());
        assertEquals(ESVGPaintType.CURRENT_COLOR, element.strokeType());
        assertEquals(0xFF8000FF, element.fillColor());
        assertEquals(0xFF8000FF, element.color(KIND_STROKE));
    }

    @Test
    void averageColorOfAGradient() {
        SVGDocument document = SVGTestAccess.readBody("<defs>"
                + "<linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient>"
                + "<linearGradient id='fading'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff' stop-opacity='0'/></linearGradient>"
                + "<linearGradient id='one'><stop offset='0.5' stop-color='#00ff00'/></linearGradient>"
                + "<radialGradient id='inside'><stop offset='0.25' stop-color='#ffffff'/>"
                + "<stop offset='0.75' stop-color='#000000'/></radialGradient></defs>"
                + "<rect width='10' height='10' fill='url(#g)' stroke='url(#fading)'/>");
        assertEquals(0x800080FF, SVGGeometryBuilder.AverageColor(document.gradient("g")));
        // Alpha from 1 to 0: half on average; premultiplied, the transparent blue adds nothing
        assertEquals(0xFF000080, SVGGeometryBuilder.AverageColor(document.gradient("fading")));
        assertEquals(0x00FF00FF, SVGGeometryBuilder.AverageColor(document.gradient("one")));
        // The first and the last stops extended to the ends
        assertEquals(0x808080FF, SVGGeometryBuilder.AverageColor(document.gradient("inside")));

        SVGGeometry geometry = builder.build(document, 0, "test");
        assertEquals(ESVGPaintType.GRADIENT, geometry.element(0).fillType());
        assertEquals(0x800080FF, geometry.element(0).fillColor());
        assertEquals(0xFF000080, geometry.element(0).strokeColor());
    }

    @Test
    void eachGradientPaintedHasItsRampAndParameters() {
        String defs = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>";
        SVGGeometry geometry = build(defs + "<rect x='0' y='0' width='10' height='10' fill='url(#g)' "
                + "stroke='url(#g)'/><rect x='20' y='0' width='40' height='10' fill='url(#g)'/>"
                + "<rect x='0' y='20' width='10' height='10' fill='red'/>", 0);
        assertEquals(3, geometry.gradientCount());
        assertEquals(3 * SVGGradientMath.RAMP_BYTES, geometry.gradientRamps().length);
        assertEquals(3 * SVGGradientMath.PARAM_FLOATS, geometry.gradientParams().length);
        assertEquals(0, geometry.element(0).gradient(KIND_FILL));
        assertEquals(0, geometry.element(0).gradient(KIND_FRINGE));
        assertEquals(1, geometry.element(0).gradient(KIND_STROKE));
        assertEquals(2, geometry.element(1).gradient(KIND_FILL));
        assertEquals(-1, geometry.element(1).gradient(KIND_STROKE));
        assertEquals(-1, geometry.element(2).gradient(KIND_FILL));
        assertEquals(ESVGPaintType.COLOR, geometry.element(2).fillType());

        // The stroke on the box of the fill; the second rectangle on its own box
        float[] params = geometry.gradientParams();
        int second = 2 * SVGGradientMath.PARAM_FLOATS;
        assertEquals(0.5f, SVGGradientMath.T(params, 0, 5, 3), EPSILON);
        assertEquals(0.5f, SVGGradientMath.T(params, SVGGradientMath.PARAM_FLOATS, 5, 3), EPSILON);
        assertEquals(0.5f, SVGGradientMath.T(params, second, 40, 3), EPSILON);
        assertEquals(0.25f, SVGGradientMath.T(params, second, 30, 3), EPSILON);
        assertEquals(0xFF, geometry.gradientRamps()[0] & 0xFF);

        // The ramps and parameters counted in the bytes
        SVGGeometry plain = build(defs.replace("url(#g)", "red") + "<rect x='0' y='0' width='10' height='10' "
                + "fill='red' stroke='red'/><rect x='20' y='0' width='40' height='10' fill='red'/>"
                + "<rect x='0' y='20' width='10' height='10' fill='red'/>", 0);
        assertEquals(0, plain.gradientCount());
        assertEquals(3L * (SVGGradientMath.RAMP_BYTES + 4 * SVGGradientMath.PARAM_FLOATS),
                geometry.bytes() - plain.bytes());
    }

    @Test
    void objectBoundingBoxGradientOnABoxOfNoSizeIsIgnored() {
        String defs = "<defs><linearGradient id='g'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient>"
                + "<linearGradient id='u' gradientUnits='userSpaceOnUse' x2='10'><stop offset='0' stop-color='#ff0000'/>"
                + "<stop offset='1' stop-color='#0000ff'/></linearGradient></defs>";
        // A horizontal line: its box has no height, its stroke in objectBoundingBox paints nothing
        SVGGeometry ignored = build(defs + "<line x1='0' y1='5' x2='10' y2='5' fill='none' stroke='url(#g)'/>", 0);
        assertEquals(0, ignored.elementCount());
        assertEquals(0, ignored.gradientCount());
        SVGGeometry user = build(defs + "<line x1='0' y1='5' x2='10' y2='5' fill='none' stroke='url(#u)'/>", 0);
        assertEquals(1, user.elementCount());
        assertEquals(1, user.gradientCount());
        assertEquals(0, user.element(0).gradient(KIND_STROKE));
    }

    @Test
    void boxWidenedByTheMitersAndBytes() {
        SVGGeometry geometry = build("<rect x='10' y='10' width='20' height='20' fill='none' stroke='black'"
                + " stroke-width='4'/>", 0);
        // A square corner: a miter of sqrt(2) half widths
        float reach = 2f * (float) Math.sqrt(2);
        assertBox(geometry, 10 - reach, 10 - reach, 30 + reach, 30 + reach);
        assertTrue(geometry.pixelMargin() >= 1f);

        long bytes = geometry.bytes();
        assertTrue(bytes > 4L * (geometry.bases().length + geometry.extrusions().length
                + geometry.coverages().length + geometry.indices().length), String.valueOf(bytes));
        SVGGeometry finer = build("<circle cx='50' cy='50' r='40' stroke='black'/>", 6);
        SVGGeometry coarser = build("<circle cx='50' cy='50' r='40' stroke='black'/>", 0);
        assertTrue(finer.vertexCount() > coarser.vertexCount());
        assertTrue(finer.bytes() > coarser.bytes());

        SVGGeometry nothing = build("<rect width='10' height='10' fill='none'/>", 0);
        assertTrue(nothing.isEmpty());
        assertFalse(nothing.hasBox());
    }

    @Test
    void theSameGeometryAtEachBuild() {
        for (Path file : realFiles()) {
            SVGDocument document = SVGTestAccess.readFile(file);
            SVGGeometry first = builder.build(document, 2, file.toString());
            SVGGeometry again = builder.build(document, 2, file.toString());
            SVGGeometry other = new SVGGeometryBuilder().build(document, 2, file.toString());
            for (SVGGeometry geometry : new SVGGeometry[]{again, other}) {
                assertArrayEquals(first.bases(), geometry.bases(), file.toString());
                assertArrayEquals(first.extrusions(), geometry.extrusions(), file.toString());
                assertArrayEquals(first.coverages(), geometry.coverages(), file.toString());
                assertArrayEquals(first.indices(), geometry.indices(), file.toString());
                assertArrayEquals(first.parts(), geometry.parts(), file.toString());
                assertEquals(first.bytes(), geometry.bytes());
            }
        }
    }

    @Test
    void realFilesBuiltAtSeveralLevels() {
        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().isProblem())
                problems.add(entry);
        };
        Logger.AddListener(listener);
        try {
            for (Path file : realFiles()) {
                SVGDocument document = SVGTestAccess.readFile(file);
                int vertices = 0;
                for (int level : new int[]{-3, 0, 3, 6}) {
                    SVGGeometry geometry = builder.build(document, level, file.toString());
                    assertConsistent(geometry);
                    assertFalse(geometry.isEmpty(), file + " at " + level);
                    assertTrue(geometry.vertexCount() >= vertices, file + " at " + level);
                    vertices = geometry.vertexCount();
                }
            }
        } finally {
            Logger.RemoveListener(listener);
        }
        assertEquals(List.of(), problems);
    }

    private static List<Path> realFiles() {
        List<Path> files = new ArrayList<>();
        for (String editor : new String[]{"figma", "illustrator", "inkscape"})
            files.add(TestFiles.path("svg/exports/example-" + editor + ".svg"));
        files.addAll(SVGTestAccess.demoIcons());
        assertTrue(files.size() > 3);
        return files;
    }

    private static void assertBox(SVGGeometry geometry, float minX, float minY, float maxX, float maxY) {
        assertTrue(geometry.hasBox());
        float[] expected = {minX, minY, maxX, maxY};
        float[] actual = {geometry.minX(), geometry.minY(), geometry.maxX(), geometry.maxY()};
        assertArrayEquals(expected, actual, 1e-3f);
    }

    // Each part within the arrays, its indices within its vertices
    private static void assertConsistent(SVGGeometry geometry) {
        int vertices = 0, extras = 0, indices = 0;
        for (int part = 0; part < geometry.partCount(); ++part) {
            int kind = geometry.part(part, PART_KIND);
            int count = geometry.part(part, PART_VERTEX_COUNT);
            assertEquals(vertices, geometry.part(part, PART_FIRST_VERTEX));
            assertEquals(indices, geometry.part(part, PART_FIRST_INDEX));
            assertTrue(count > 0);
            if (kind == KIND_FILL) {
                assertEquals(-1, geometry.part(part, PART_FIRST_EXTRA));
            } else {
                assertEquals(extras, geometry.part(part, PART_FIRST_EXTRA));
                extras += count;
            }
            int first = geometry.part(part, PART_FIRST_INDEX);
            int indexCount = geometry.part(part, PART_INDEX_COUNT);
            assertEquals(0, indexCount % 3);
            for (int i = first; i < first + indexCount; ++i)
                assertTrue(geometry.indices()[i] >= 0 && geometry.indices()[i] < count);
            assertTrue(geometry.part(part, PART_ELEMENT) < geometry.elementCount());
            vertices += count;
            indices += indexCount;
        }
        assertEquals(geometry.vertexCount(), vertices);
        assertEquals(geometry.extrusions().length / 4, extras);
        assertEquals(geometry.indexCount(), indices);
    }
}
