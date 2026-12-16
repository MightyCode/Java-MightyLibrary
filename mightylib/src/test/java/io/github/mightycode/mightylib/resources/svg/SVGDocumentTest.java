package io.github.mightycode.mightylib.resources.svg;

import org.joml.Matrix3x2f;
import org.joml.Vector2f;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.resources.svg.SVGStyleCascadeTest.readFile;
import static org.junit.jupiter.api.Assertions.*;

// Size, viewBox and preserveAspectRatio of the root, and the transformation to a viewport
class SVGDocumentTest {
    private static final float EPSILON = 1e-4f;

    private static SVGDocument root(String attributes) {
        return readFile("<svg xmlns='http://www.w3.org/2000/svg' " + attributes + "/>");
    }

    @Test
    void sizeFromWidthAndHeight() {
        SVGDocument document = root("width='2in' height='30' viewBox='0 0 10 20'");
        assertEquals(192, document.width(), EPSILON);
        assertEquals(30, document.height(), EPSILON);
        assertTrue(document.hasViewBox());
        assertEquals(10, document.viewBoxWidth(), EPSILON);
        assertTrue(document.problems().isEmpty());
    }

    @Test
    void sizeFromTheViewBox() {
        SVGDocument document = root("viewBox='5 6 10 20'");
        assertEquals(10, document.width(), EPSILON);
        assertEquals(20, document.height(), EPSILON);
        assertEquals(5, document.viewBoxX(), EPSILON);
        assertEquals(6, document.viewBoxY(), EPSILON);

        // One side given: the other one keeps the aspect ratio of the viewBox
        SVGDocument widthOnly = root("width='40' viewBox='0 0 10 20'");
        assertEquals(80, widthOnly.height(), EPSILON);
        SVGDocument percent = root("width='50%' height='100%' viewBox='0 0 10 20'");
        assertEquals(5, percent.width(), EPSILON);
        assertEquals(20, percent.height(), EPSILON);
    }

    @Test
    void sizeWithoutViewBox() {
        SVGDocument document = root("width='30' height='40'");
        assertFalse(document.hasViewBox());
        assertEquals(30, document.viewBoxWidth(), EPSILON);
        assertEquals(40, document.viewBoxHeight(), EPSILON);

        SVGDocument nothing = root("");
        assertEquals(100, nothing.width(), EPSILON);
        assertEquals(100, nothing.height(), EPSILON);
        assertEquals(1, (int) nothing.problems().get("svg without width, height or viewBox"));

        SVGDocument invalid = root("viewBox='0 0 -1 10' width='10' height='10'");
        assertFalse(invalid.hasViewBox());
        assertEquals(1, (int) invalid.problems().get("invalid value of viewBox"));
    }

    @Test
    void viewportTransformForEachAlignment() {
        // A viewBox of 10 x 20 in a viewport of 100 x 100: meet scales by 5 (50 x 100), slice by 10 (100 x 200)
        assertMaps("xMinYMin meet", 0, 0, 5, 5);
        assertMaps("xMidYMid meet", 25, 0, 5, 5);
        assertMaps("xMaxYMax meet", 50, 0, 5, 5);
        assertMaps("xMidYMin", 25, 0, 5, 5);
        assertMaps("xMinYMin slice", 0, 0, 10, 10);
        assertMaps("xMinYMid slice", 0, -50, 10, 10);
        assertMaps("xMaxYMax slice", 0, -100, 10, 10);
        assertMaps("none", 0, 0, 10, 5);
        assertMaps(null, 25, 0, 5, 5);

        SVGDocument document = root("viewBox='10 10 10 20' preserveAspectRatio='xMinYMin'");
        Vector2f origin = document.viewportTransform(100, 100, new Matrix3x2f())
                .transformPosition(new Vector2f(10, 10));
        assertEquals(0, origin.x, EPSILON);
        assertEquals(0, origin.y, EPSILON);
    }

    private static void assertMaps(String ratio, float tx, float ty, float sx, float sy) {
        SVGDocument document = root("viewBox='0 0 10 20'" + (ratio == null ? "" : " preserveAspectRatio='" + ratio + "'"));
        assertTrue(document.problems().isEmpty(), document.problems().toString());
        Matrix3x2f matrix = document.viewportTransform(100, 100, new Matrix3x2f());
        Vector2f point = matrix.transformPosition(new Vector2f(1, 1));
        assertEquals(tx + sx, point.x, EPSILON, String.valueOf(ratio));
        assertEquals(ty + sy, point.y, EPSILON, String.valueOf(ratio));
    }

    @Test
    void slicedAndAligned() {
        SVGDocument document = root("viewBox='0 0 10 20' preserveAspectRatio='defer xMaxYMid slice'");
        assertEquals(ESVGAlign.X_MAX_Y_MID, document.align());
        assertTrue(document.slice());
        SVGDocument invalid = root("viewBox='0 0 10 20' preserveAspectRatio='middle'");
        assertEquals(ESVGAlign.X_MID_Y_MID, invalid.align());
        assertEquals(1, (int) invalid.problems().get("invalid value of preserveAspectRatio"));
    }

    @Test
    void countsOfTheTree() {
        SVGDocument document = readFile("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 10 10'>"
                + "<g><rect width='1' height='1'/><path d='M0 0 L1 1'/></g></svg>");
        assertEquals(4, document.nodeCount());
        assertEquals(2, document.pathCount());
        assertEquals(8 + 4, document.coordinateCount());
    }
}
