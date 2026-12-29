package io.github.mightycode.mightylib.graphics.path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Checks of a fill against the winding numbers of its polylines sampled on a grid, for the tests of the fill and of
// the paths of the SVG files
public final class FillChecks {
    private FillChecks() {
    }

    // Every sample point away from the edges is covered by one triangle when inside by the winding and the rule, by
    // none when outside; no triangle flipped or flat; the outline has the same area as the triangles and the filled
    // area on the left of each of its edges. The tolerance of the fill (0: exact) sets the size of its grid, so the
    // margin around the edges
    public static void assertConsistent(Polylines polylines, EFillRule rule, float tolerance, FillGeometry geometry) {
        assertConsistent(new PathRegion[]{new PathRegion(polylines, rule)}, tolerance, geometry);
    }

    // The same for an intersection: the filled polylines first, then the clips; inside when inside every source
    public static void assertConsistent(PathRegion[] sources, float tolerance, FillGeometry geometry) {
        Polylines polylines = sources[0].polylines();
        for (int i = 0; i < geometry.indexCount(); i += 3) {
            double area = twiceArea(geometry, geometry.index(i), geometry.index(i + 1), geometry.index(i + 2));
            assertTrue(area > 0, "triangle " + i / 3 + " flipped or flat: " + area);
        }
        double outlineArea = 0;
        Polylines outline = geometry.outline();
        for (int s = 0; s < outline.subpathCount(); s++) {
            assertTrue(outline.isClosed(s));
            int first = outline.start(s), count = outline.pointCount(s);
            for (int i = 0; i < count; i++) {
                int a = first + i, b = first + (i + 1) % count;
                outlineArea += ((double) outline.x(a) * outline.y(b) - (double) outline.x(b) * outline.y(a)) / 2;
            }
        }
        assertEquals(geometry.area(), outlineArea, 1e-6 * Math.max(1, Math.abs(outlineArea)) + 1e-3,
                "area of the outline");

        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < polylines.pointCount(); i++) {
            minX = Math.min(minX, polylines.x(i));
            minY = Math.min(minY, polylines.y(i));
            maxX = Math.max(maxX, polylines.x(i));
            maxY = Math.max(maxY, polylines.y(i));
        }
        double extent = Math.max(maxX - minX, maxY - minY);
        if (!(extent > 0))
            return;
        double near = Math.max(extent * 1e-4, tolerance);
        int samples = 61;
        for (int i = 0; i < samples; i++) {
            for (int j = 0; j < samples; j++) {
                // Off the integers and the lines of the sides
                double x = minX - extent * 0.05 + (i + 0.5137) * extent * 1.1 / samples;
                double y = minY - extent * 0.05 + (j + 0.3911) * extent * 1.1 / samples;
                // Twice the margin: crossings rounded to the grid move edges by a fraction of the margin
                if (distanceToEdges(sources, x, y) < near * 2)
                    continue;
                boolean inside = inside(sources, x, y);
                int covering = covering(geometry, x, y, near);
                if (inside)
                    assertTrue(covering >= 1, "point " + x + ", " + y + " inside (windings " + windings(sources, x, y)
                            + ") not covered");
                else
                    assertEquals(0, covering, "point " + x + ", " + y + " outside (windings "
                            + windings(sources, x, y) + ") covered");
                assertTrue(strictlyCovering(geometry, x, y, near) <= 1, "triangles overlap at " + x + ", " + y);
            }
        }

        // The filled area on the left of the long enough edges of the outline, the empty one on their right
        for (int s = 0; s < outline.subpathCount(); s++) {
            int first = outline.start(s), count = outline.pointCount(s);
            for (int i = 0; i < count; i++) {
                int a = first + i, b = first + (i + 1) % count;
                double dx = outline.x(b) - outline.x(a), dy = outline.y(b) - outline.y(a);
                double length = length(dx, dy);
                if (length < near * 20)
                    continue;
                double mx = (outline.x(a) + outline.x(b)) / 2.0, my = (outline.y(a) + outline.y(b)) / 2.0;
                // Half way to the nearest other edge, so that no edge lies between the two test points; the edges of
                // the outline are those of the path moved by the rounding to the grid, a fraction of the margin
                double offset = Math.min(near * 4, distanceToOtherEdges(sources, mx, my, near * 0.5) / 2);
                if (offset < near * 0.5)
                    continue;
                double lx = mx - dy / length * offset, ly = my + dx / length * offset;
                double rx = mx + dy / length * offset, ry = my - dx / length * offset;
                assertTrue(inside(sources, lx, ly) && !inside(sources, rx, ry), "outline edge " + i + " of ring " + s
                        + " is not a border: " + outline.x(a) + "," + outline.y(a) + " to " + outline.x(b) + ","
                        + outline.y(b) + ", windings " + windings(sources, lx, ly) + " on its left, "
                        + windings(sources, rx, ry) + " on its right");
            }
        }
    }

    private static boolean inside(PathRegion[] sources, double x, double y) {
        for (PathRegion source : sources) {
            int winding = winding(source.polylines(), x, y);
            if (!(source.rule() == EFillRule.EVEN_ODD ? (winding & 1) != 0 : winding != 0))
                return false;
        }
        return true;
    }

    private static String windings(PathRegion[] sources, double x, double y) {
        StringBuilder builder = new StringBuilder();
        for (PathRegion source : sources)
            builder.append(builder.length() == 0 ? "" : " ").append(winding(source.polylines(), x, y));
        return builder.toString();
    }

    private static double twiceArea(FillGeometry g, int a, int b, int c) {
        return ((double) g.x(b) - g.x(a)) * ((double) g.y(c) - g.y(a))
                - ((double) g.y(b) - g.y(a)) * ((double) g.x(c) - g.x(a));
    }

    static int winding(Polylines polylines, double x, double y) {
        int winding = 0;
        for (int s = 0; s < polylines.subpathCount(); s++) {
            int first = polylines.start(s), count = polylines.pointCount(s);
            for (int i = 0; i < count; i++) {
                int a = first + i, b = first + (i + 1) % count;
                double ax = polylines.x(a), ay = polylines.y(a), bx = polylines.x(b), by = polylines.y(b);
                double side = (bx - ax) * (y - ay) - (by - ay) * (x - ax);
                if (ay <= y) {
                    if (by > y && side > 0)
                        winding++;
                } else if (by <= y && side < 0) {
                    winding--;
                }
            }
        }
        return winding;
    }

    private static double distanceToEdges(PathRegion[] sources, double x, double y) {
        return distanceToOtherEdges(sources, x, y, -1);
    }

    // Distance to the nearest edge of the sources farther than the threshold (the edges through the point left out)
    private static double distanceToOtherEdges(PathRegion[] sources, double x, double y, double threshold) {
        double best = Double.MAX_VALUE;
        int near = 0;
        for (PathRegion source : sources) {
            Polylines polylines = source.polylines();
            for (int s = 0; s < polylines.subpathCount(); s++) {
                int first = polylines.start(s), count = polylines.pointCount(s);
                for (int i = 0; i < count; i++) {
                    int a = first + i, b = first + (i + 1) % count;
                    double ax = polylines.x(a), ay = polylines.y(a);
                    double dx = polylines.x(b) - ax, dy = polylines.y(b) - ay;
                    double lengthSquared = dx * dx + dy * dy;
                    double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy)
                            / lengthSquared));
                    double distance = length(x - ax - dx * t, y - ay - dy * t);
                    if (distance > threshold)
                        best = Math.min(best, distance);
                    else
                        near++;
                }
            }
        }
        // Several edges within the threshold (a thin spike, overlapping edges): which one the point is on is unknown
        return near > 1 ? 0 : best;
    }

    // Triangles at most the margin away from the point
    private static int covering(FillGeometry g, double x, double y, double margin) {
        int count = 0;
        for (int i = 0; i < g.indexCount(); i += 3) {
            int a = g.index(i), b = g.index(i + 1), c = g.index(i + 2);
            if (inTriangle(g, a, b, c, x, y) || edgeDistance(g, a, b, c, x, y) <= margin)
                count++;
        }
        return count;
    }

    // Triangles containing the point at least the margin away from their edges
    private static int strictlyCovering(FillGeometry g, double x, double y, double margin) {
        int count = 0;
        for (int i = 0; i < g.indexCount(); i += 3) {
            int a = g.index(i), b = g.index(i + 1), c = g.index(i + 2);
            if (inTriangle(g, a, b, c, x, y) && edgeDistance(g, a, b, c, x, y) >= margin)
                count++;
        }
        return count;
    }

    private static boolean inTriangle(FillGeometry g, int a, int b, int c, double x, double y) {
        return side(g, a, b, x, y) >= 0 && side(g, b, c, x, y) >= 0 && side(g, c, a, x, y) >= 0;
    }

    private static double side(FillGeometry g, int a, int b, double x, double y) {
        return ((double) g.x(b) - g.x(a)) * (y - g.y(a)) - ((double) g.y(b) - g.y(a)) * (x - g.x(a));
    }

    private static double edgeDistance(FillGeometry g, int a, int b, int c, double x, double y) {
        return Math.min(segmentDistance(g, a, b, x, y), Math.min(segmentDistance(g, b, c, x, y),
                segmentDistance(g, c, a, x, y)));
    }

    private static double segmentDistance(FillGeometry g, int a, int b, double x, double y) {
        double ax = g.x(a), ay = g.y(a);
        double dx = g.x(b) - ax, dy = g.y(b) - ay;
        double lengthSquared = dx * dx + dy * dy;
        double t = lengthSquared == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy) / lengthSquared));
        return length(x - ax - dx * t, y - ay - dy * t);
    }

    // Not Math.hypot, exact to the last bit but ten times slower: millions of calls, a third of the time of the tests
    static double length(double x, double y) {
        return Math.sqrt(x * x + y * y);
    }

    public static boolean covers(FillGeometry g, double x, double y) {
        return covering(g, x, y, 0) > 0;
    }
}
