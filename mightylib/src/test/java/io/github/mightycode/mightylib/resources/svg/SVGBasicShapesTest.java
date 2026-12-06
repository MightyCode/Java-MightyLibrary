package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import org.junit.jupiter.api.Test;

import static io.github.mightycode.mightylib.resources.svg.SVGPathParseTest.assertPath;
import static org.junit.jupiter.api.Assertions.*;

// Basic shapes of SVG as paths
class SVGBasicShapesTest {
    private static final float EPSILON = 1e-4f;
    private static final float NONE = Float.NaN;

    @Test
    void rectangle() {
        SVGProblems problems = new SVGProblems();
        assertPath("M 1 2 L 11 2 L 11 22 L 1 22 Z", SVGBasicShapes.rect(1, 2, 10, 20, NONE, NONE, problems));
        assertTrue(problems.isEmpty());
    }

    @Test
    void roundedRectangle() {
        SVGProblems problems = new SVGProblems();
        VectorPath path = SVGBasicShapes.rect(0, 0, 20, 10, 2, NONE, problems);
        // ry auto = rx: starts after the top left corner, four lines and four corners
        assertEquals(10, path.commandCount());
        assertEquals(2, path.coordinate(0), EPSILON);
        assertEquals(0, path.coordinate(1), EPSILON);
        assertEquals(0, path.minX(), EPSILON);
        assertEquals(20, path.maxX(), EPSILON);
        assertEquals(10, path.maxY(), EPSILON);
        // First corner: from (18, 0) to (20, 2)
        assertEquals(VectorPath.CUBIC_TO, path.command(2));
        assertEquals(18 + 2 * SVGBasicShapes.KAPPA, path.coordinate(4), EPSILON);
        assertEquals(20, path.coordinate(8), EPSILON);
        assertEquals(2, path.coordinate(9), EPSILON);

        // Radii bounded by half of the size
        VectorPath bounded = SVGBasicShapes.rect(0, 0, 20, 10, 50, 50, problems);
        assertEquals(10, bounded.coordinate(0), EPSILON);
        VectorPath onlyRy = SVGBasicShapes.rect(0, 0, 20, 10, NONE, 3, problems);
        assertEquals(3, onlyRy.coordinate(0), EPSILON);
        assertTrue(problems.isEmpty());
    }

    @Test
    void emptyOrNegativeSizes() {
        SVGProblems problems = new SVGProblems();
        assertTrue(SVGBasicShapes.rect(0, 0, 0, 10, NONE, NONE, problems).isEmpty());
        assertTrue(SVGBasicShapes.circle(0, 0, 0, problems).isEmpty());
        assertTrue(SVGBasicShapes.ellipse(0, 0, 5, 0, problems).isEmpty());
        assertTrue(problems.isEmpty());

        assertTrue(SVGBasicShapes.rect(0, 0, -1, 10, NONE, NONE, problems).isEmpty());
        assertTrue(SVGBasicShapes.circle(0, 0, -2, problems).isEmpty());
        assertTrue(SVGBasicShapes.ellipse(0, 0, -5, 5, problems).isEmpty());
        assertEquals(1, problems.count("rect with a negative size"));
        assertEquals(1, problems.count("circle with a negative r"));
        assertEquals(1, problems.count("ellipse with a negative radius"));

        // Negative rx: taken as auto
        VectorPath rx = SVGBasicShapes.rect(0, 0, 10, 10, -1, NONE, problems);
        assertEquals(5, rx.commandCount());
        assertEquals(1, problems.count("rect with a negative rx"));
    }

    @Test
    void circleAndEllipse() {
        SVGProblems problems = new SVGProblems();
        VectorPath circle = SVGBasicShapes.circle(10, 20, 5, problems);
        assertEquals(6, circle.commandCount());
        assertEquals(15, circle.coordinate(0), EPSILON);
        assertEquals(20, circle.coordinate(1), EPSILON);
        // First quarter ends at the bottom (growing y)
        assertEquals(10, circle.coordinate(6), EPSILON);
        assertEquals(25, circle.coordinate(7), EPSILON);
        assertEquals(5, circle.minX(), EPSILON);
        assertEquals(25, circle.maxY(), EPSILON);

        VectorPath ellipse = SVGBasicShapes.ellipse(0, 0, 4, NONE, problems);
        assertEquals(4, ellipse.maxY(), EPSILON);
        VectorPath ellipse2 = SVGBasicShapes.ellipse(0, 0, 4, 2, problems);
        assertEquals(2, ellipse2.maxY(), EPSILON);
        assertEquals(4, ellipse2.maxX(), EPSILON);
        assertTrue(problems.isEmpty());
    }

    @Test
    void lineAndPoints() {
        SVGProblems problems = new SVGProblems();
        assertPath("M 1 2 L 3 4", SVGBasicShapes.line(1, 2, 3, 4));
        assertPath("M 0 0 L 10 0 L 10 10", SVGBasicShapes.points("0,0 10,0 10,10", false, problems));
        assertPath("M 0 0 L 10 0 L 10 10 Z", SVGBasicShapes.points("0 0 10 0 10 10", true, problems));
        assertTrue(problems.isEmpty());

        assertPath("M 0 0 L 10 0", SVGBasicShapes.points("0,0 10,0 10", false, problems));
        assertEquals(1, problems.count("polyline with an odd number of coordinates"));
        assertPath("M 0 0 L 10 0 Z", SVGBasicShapes.points("0,0 10,0 x 5", true, problems));
        assertEquals(1, problems.count("invalid points of polygon"));
        assertTrue(SVGBasicShapes.points("", true, problems).isEmpty());
    }
}
