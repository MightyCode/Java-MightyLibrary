package io.github.mightycode.mightylib.resources.svg;

import io.github.mightycode.mightylib.graphics.path.VectorPath;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// Path data of SVG into absolute moves, lines, curves and closes
class SVGPathParseTest {
    private static final float EPSILON = 1e-4f;

    static VectorPath parse(String data, boolean valid) {
        VectorPath.Builder builder = new VectorPath.Builder();
        assertEquals(valid, SVGPathParser.parse(data, builder), data);
        return builder.build();
    }

    // Expected in the syntax of VectorPath.toString: "M 0 0 L 1 0 Z"
    static void assertPath(String expected, VectorPath path) {
        String[] tokens = expected.trim().split("\\s+");
        List<Byte> commands = new ArrayList<>();
        List<Float> coordinates = new ArrayList<>();
        for (String token : tokens) {
            if (token.isEmpty())
                continue;
            int command = "MLQCZ".indexOf(token.charAt(0));
            if (command >= 0 && token.length() == 1)
                commands.add((byte) command);
            else
                coordinates.add(Float.parseFloat(token));
        }
        assertEquals(commands.size(), path.commandCount(), "commands of " + path);
        for (int i = 0; i < commands.size(); i++)
            assertEquals((byte) commands.get(i), path.command(i), "command " + i + " of " + path);
        assertEquals(coordinates.size(), path.coordinateCount(), "coordinates of " + path);
        for (int i = 0; i < coordinates.size(); i++)
            assertEquals(coordinates.get(i), path.coordinate(i), EPSILON, "coordinate " + i + " of " + path);
    }

    private static void assertParsed(String expected, String data) {
        assertPath(expected, parse(data, true));
    }

    @Test
    void movesAndLines() {
        assertParsed("M 10 20 L 30 40", "M10 20L30 40");
        assertParsed("M 10 20 L 30 40", "m10 20l20 20");
        assertParsed("M 10 20 L 30 20 L 30 50", "M10,20 H30 V50");
        assertParsed("M 10 20 L 30 20 L 30 50", "M10,20 h20 v30");
        // Pairs after a move are lines
        assertParsed("M 0 0 L 10 0 L 10 10", "M0 0 10 0 10 10");
        assertParsed("M 1 1 L 2 2 L 4 4", "m1 1 1 1 2 2");
        // Repeated commands
        assertParsed("M 0 0 L 1 0 L 1 1", "M0 0 L1 0 1 1");
        assertParsed("M 0 0 L 5 0 L 5 0 L 7 0", "M0 0 H5 5 7");
    }

    @Test
    void closeReturnsToTheStartOfTheSubpath() {
        assertParsed("M 10 10 L 20 10 Z M 10 10 L 10 30", "M10 10 L20 10 Z L10 30");
        // Relative after a close: from the start of the closed subpath
        assertParsed("M 10 10 L 20 10 Z M 10 10 L 15 15", "M10 10 h10 z l5 5");
        assertParsed("M 10 10 L 20 10 Z M 25 25 L 26 26", "M10 10 h10 z m15 15 l1 1");
    }

    @Test
    void curvesAndReflections() {
        assertParsed("M 0 0 C 1 2 3 4 5 6", "M0 0C1 2 3 4 5 6");
        assertParsed("M 1 1 C 2 3 4 5 6 7", "M1 1c1 2 3 4 5 6");
        // S reflects the second control point of the previous cubic
        assertParsed("M 0 0 C 0 10 10 10 10 0 C 10 -10 20 -10 20 0", "M0 0 C0 10 10 10 10 0 S20 -10 20 0");
        assertParsed("M 0 0 C 0 10 10 10 10 0 C 10 -10 20 -10 20 0", "M0 0 c0 10 10 10 10 0 s10 -10 10 0");
        // S without a previous cubic: the first control point is the current point
        assertParsed("M 0 0 L 5 0 C 5 0 8 3 10 0", "M0 0 L5 0 S8 3 10 0");
        assertParsed("M 0 0 Q 5 10 10 0", "M0 0 Q5 10 10 0");
        assertParsed("M 0 0 Q 5 10 10 0", "M0 0 q5 10 10 0");
        // T reflects the control point of the previous quadratic, also of a previous T
        assertParsed("M 0 0 Q 5 10 10 0 Q 15 -10 20 0 Q 25 10 30 0", "M0 0 Q5 10 10 0 T20 0 T30 0");
        assertParsed("M 0 0 L 5 0 Q 5 0 10 0", "M0 0 L5 0 T10 0");
    }

    @Test
    void compactGrammar() {
        assertParsed("M 0.5 0.5 L -1 -2", "M.5.5L-1-2");
        assertParsed("M 100 0.01 L 1 2", "M1e2 1e-2L1,2");
        assertParsed("M 1 2 L 3 4", "  M 1 , 2   L 3 , 4  ");
    }

    @Test
    void arcsAgainstKnownPoints() {
        // Half of a circle of radius 10 around (10, 0), swept with growing angles (through y = +10)
        VectorPath half = parse("M0 0 A10 10 0 0 0 20 0", true);
        assertEquals(VectorPath.MOVE_TO, half.command(0));
        assertEquals(3, half.commandCount());
        assertEquals(VectorPath.CUBIC_TO, half.command(1));
        assertEquals(VectorPath.CUBIC_TO, half.command(2));
        // The middle point is on the circle, below the chord for sweep 0 (counterclockwise in y-down... from 0 to 20)
        float midX = half.coordinate(2 + 4), midY = half.coordinate(2 + 5);
        assertEquals(10, midX, EPSILON);
        assertEquals(10, Math.abs(midY), EPSILON);
        assertEquals(20, half.coordinate(2 + 6 + 4), EPSILON);
        assertEquals(0, half.coordinate(2 + 6 + 5), EPSILON);

        // Sweep 1 goes the other way
        VectorPath other = parse("M0 0 A10 10 0 0 1 20 0", true);
        assertEquals(-other.coordinate(2 + 5), half.coordinate(2 + 5), EPSILON);

        // Quarter of a circle: one cubic with the handles of KAPPA
        VectorPath quarter = parse("M10 0 A10 10 0 0 1 0 10", true);
        assertPath("M 10 0 C 10 5.522847 5.522847 10 0 10", quarter);

        // Large arc: three quarters, three cubics
        VectorPath large = parse("M10 0 A10 10 0 1 0 0 10", true);
        assertEquals(4, large.commandCount());
        assertEquals(0, large.coordinate(large.coordinateCount() - 2), EPSILON);
        assertEquals(10, large.coordinate(large.coordinateCount() - 1), EPSILON);
    }

    @Test
    void arcFlagsMayBeGlued() {
        VectorPath glued = parse("M0 0 a1 1 0 00 1 1", true);
        VectorPath spaced = parse("M0 0 a1 1 0 0 0 1 1", true);
        assertArrayEquals(spaced.coordinates(), glued.coordinates(), EPSILON);
        VectorPath glued2 = parse("M0 0a1 1 0 011 1", true);
        VectorPath spaced2 = parse("M0 0 a1 1 0 0 1 1 1", true);
        assertArrayEquals(spaced2.coordinates(), glued2.coordinates(), EPSILON);
    }

    @Test
    void arcRadiiCorrected() {
        // Radii too small: scaled up to join the points (a half circle of radius 10)
        VectorPath small = parse("M0 0 A1 1 0 0 1 20 0", true);
        VectorPath exact = parse("M0 0 A10 10 0 0 1 20 0", true);
        assertArrayEquals(exact.coordinates(), small.coordinates(), EPSILON);
        // Zero radius: a line; same end points: nothing
        assertParsed("M 0 0 L 20 0", "M0 0 A0 5 0 0 1 20 0");
        assertParsed("M 0 0 L 5 5", "M0 0 A5 5 0 0 1 0 0 L5 5");
        // Negative radii taken as positive
        VectorPath negative = parse("M0 0 A-10 -10 0 0 1 20 0", true);
        assertArrayEquals(exact.coordinates(), negative.coordinates(), EPSILON);
    }

    @Test
    void rotatedArcEndsAtItsEndPoint() {
        VectorPath path = parse("M0 0 A20 10 30 1 1 15 5", true);
        assertEquals(15, path.coordinate(path.coordinateCount() - 2), EPSILON);
        assertEquals(5, path.coordinate(path.coordinateCount() - 1), EPSILON);
        for (int i = 1; i < path.commandCount(); i++)
            assertEquals(VectorPath.CUBIC_TO, path.command(i));
    }

    @Test
    void errorKeepsThePathUpToIt() {
        assertPath("M 0 0 L 10 0", parse("M0 0 L10 0 L20", false));
        assertPath("M 0 0 L 10 0", parse("M0 0 L10 0 X 5 5", false));
        assertPath("M 0 0 L 10 0", parse("M0 0 L10 0,", false));
        assertPath("M 0 0 L 10 0 Z", parse("M0 0 L10 0 Z 5 5", false));
        assertPath("", parse("L10 0", false));
        assertPath("M 0 0 L 1 1", parse("M0 0 L1 1 A1 1 0 2 0 5 5", false));
        assertTrue(parse("", true).isEmpty());
        // A move alone draws nothing
        assertTrue(parse("M5 5", true).isEmpty());
    }

    @Test
    void boundsAndVisitor() {
        VectorPath path = parse("M0 0 C-5 10 20 30 10 0 Z", true);
        assertEquals(-5, path.minX(), EPSILON);
        assertEquals(20, path.maxX(), EPSILON);
        assertEquals(0, path.minY(), EPSILON);
        assertEquals(30, path.maxY(), EPSILON);

        StringBuilder visited = new StringBuilder();
        path.forEach(new VectorPath.ISegmentVisitor() {
            @Override
            public void moveTo(float x, float y) {
                visited.append("M");
            }

            @Override
            public void lineTo(float x, float y) {
                visited.append("L");
            }

            @Override
            public void quadTo(float x1, float y1, float x, float y) {
                visited.append("Q");
            }

            @Override
            public void cubicTo(float x1, float y1, float x2, float y2, float x, float y) {
                visited.append("C").append((int) x2);
            }

            @Override
            public void close() {
                visited.append("Z");
            }
        });
        assertEquals("MC20Z", visited.toString());
    }
}
