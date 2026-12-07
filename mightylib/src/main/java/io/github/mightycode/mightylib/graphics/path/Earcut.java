/*
 * Ported from earcut (https://github.com/mapbox/earcut), under this license:
 *
 * ISC License
 *
 * Copyright (c) 2016, Mapbox
 *
 * Permission to use, copy, modify, and/or distribute this software for any purpose
 * with or without fee is hereby granted, provided that the above copyright notice
 * and this permission notice appear in all copies.
 *
 * THE SOFTWARE IS PROVIDED "AS IS" AND ISC DISCLAIMS ALL WARRANTIES WITH REGARD TO
 * THIS SOFTWARE INCLUDING ALL IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS.
 * IN NO EVENT SHALL ISC BE LIABLE FOR ANY SPECIAL, DIRECT, INDIRECT, OR
 * CONSEQUENTIAL DAMAGES OR ANY DAMAGES WHATSOEVER RESULTING FROM LOSS OF USE, DATA
 * OR PROFITS, WHETHER IN AN ACTION OF CONTRACT, NEGLIGENCE OR OTHER TORTIOUS ACTION,
 * ARISING OUT OF OR IN CONNECTION WITH THE USE OR PERFORMANCE OF THIS SOFTWARE.
 */
package io.github.mightycode.mightylib.graphics.path;

import java.util.Arrays;

// Ear clipping of a polygon with holes, ported from earcut of Mapbox (ISC license, see licence.md): the holes are
// joined to the outer ring by bridges, then ears are cut, indexed in z-order beyond 80 points; a ring left without
// ears is filtered, cured of its local self-intersections, then split in two. The nodes live in reusable arrays (no
// object per point). The coordinates are integers of a grid stored in doubles (below 2^26): every predicate is exact.
// Not thread-safe; reusable.
final class Earcut {
    private static final int NONE = -1;
    private static final int HASH_THRESHOLD = 80;

    // Nodes of the circular lists
    private int[] index = new int[64];
    private double[] nx = new double[64];
    private double[] ny = new double[64];
    private int[] prev = new int[64];
    private int[] next = new int[64];
    private int[] prevZ = new int[64];
    private int[] nextZ = new int[64];
    private int[] z = new int[64];
    private boolean[] steiner = new boolean[64];
    private int nodeCount;

    // Leftmost node of each hole
    private int[] queue = new int[8];

    private int[] triangles = new int[96];
    private int triangleIndexCount;

    private double minX, minY, invSize;

    // The triangles: indices into the points, 3 per triangle, counter-clockwise with y up
    int[] triangles() {
        return triangles;
    }

    int triangleIndexCount() {
        return triangleIndexCount;
    }

    /**
     * Triangulates the polygon of {@code count} points of {@code coordinates} (x, y), the outer ring first, each hole
     * starting at an entry of {@code holeStarts} (a point index).
     */
    void triangulate(double[] coordinates, int count, int[] holeStarts, int holeCount) {
        nodeCount = 0;
        triangleIndexCount = 0;
        int outerEnd = holeCount > 0 ? holeStarts[0] : count;
        int outer = linkedList(coordinates, 0, outerEnd, true);
        if (outer == NONE || next[outer] == prev[outer])
            return;
        if (holeCount > 0)
            outer = eliminateHoles(coordinates, count, holeStarts, holeCount, outer);

        invSize = 0;
        if (count > HASH_THRESHOLD) {
            minX = Double.POSITIVE_INFINITY;
            minY = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < outerEnd; i++) {
                double x = coordinates[i * 2], y = coordinates[i * 2 + 1];
                minX = Math.min(minX, x);
                minY = Math.min(minY, y);
                maxX = Math.max(maxX, x);
                maxY = Math.max(maxY, y);
            }
            invSize = Math.max(maxX - minX, maxY - minY);
            invSize = invSize != 0 ? 32767 / invSize : 0;
        }
        earcutLinked(outer, 0);
    }

    private int createNode(int i, double x, double y) {
        if (nodeCount == index.length) {
            int capacity = nodeCount * 2;
            index = Arrays.copyOf(index, capacity);
            nx = Arrays.copyOf(nx, capacity);
            ny = Arrays.copyOf(ny, capacity);
            prev = Arrays.copyOf(prev, capacity);
            next = Arrays.copyOf(next, capacity);
            prevZ = Arrays.copyOf(prevZ, capacity);
            nextZ = Arrays.copyOf(nextZ, capacity);
            z = Arrays.copyOf(z, capacity);
            steiner = Arrays.copyOf(steiner, capacity);
        }
        int node = nodeCount++;
        index[node] = i;
        nx[node] = x;
        ny[node] = y;
        prev[node] = NONE;
        next[node] = NONE;
        prevZ[node] = NONE;
        nextZ[node] = NONE;
        z[node] = 0;
        steiner[node] = false;
        return node;
    }

    // A circular list of the points from start to end (point indices), in the orientation asked
    private int linkedList(double[] data, int start, int end, boolean clockwise) {
        int last = NONE;
        if (clockwise == (signedArea(data, start, end) > 0)) {
            for (int i = start; i < end; i++)
                last = insertNode(i, data[i * 2], data[i * 2 + 1], last);
        } else {
            for (int i = end - 1; i >= start; i--)
                last = insertNode(i, data[i * 2], data[i * 2 + 1], last);
        }
        if (last != NONE && equals(last, next[last])) {
            removeNode(last);
            last = next[last];
        }
        return last;
    }

    private static double signedArea(double[] data, int start, int end) {
        double sum = 0;
        for (int i = start, j = end - 1; i < end; j = i, i++)
            sum += (data[j * 2] - data[i * 2]) * (data[i * 2 + 1] + data[j * 2 + 1]);
        return sum;
    }

    private int filterPoints(int start, int end) {
        if (start == NONE)
            return start;
        if (end == NONE)
            end = start;
        int p = start;
        boolean again;
        do {
            again = false;
            if (!steiner[p] && (equals(p, next[p]) || area(prev[p], p, next[p]) == 0)) {
                removeNode(p);
                p = end = prev[p];
                if (p == next[p])
                    break;
                again = true;
            } else {
                p = next[p];
            }
        } while (again || p != end);
        return end;
    }

    private void earcutLinked(int ear, int pass) {
        if (ear == NONE)
            return;
        if (pass == 0 && invSize != 0)
            indexCurve(ear);
        int stop = ear;
        while (prev[ear] != next[ear]) {
            int p = prev[ear];
            int n = next[ear];
            if (invSize != 0 ? isEarHashed(ear) : isEar(ear)) {
                addTriangle(index[p], index[ear], index[n]);
                removeNode(ear);
                ear = next[n];
                stop = next[n];
                continue;
            }
            ear = n;
            if (ear == stop) {
                if (pass == 0) {
                    earcutLinked(filterPoints(ear, NONE), 1);
                } else if (pass == 1) {
                    ear = cureLocalIntersections(filterPoints(ear, NONE));
                    earcutLinked(ear, 2);
                } else {
                    splitEarcut(ear);
                }
                break;
            }
        }
    }

    private void addTriangle(int a, int b, int c) {
        if (triangleIndexCount + 3 > triangles.length)
            triangles = Arrays.copyOf(triangles, triangles.length * 2);
        triangles[triangleIndexCount++] = a;
        triangles[triangleIndexCount++] = b;
        triangles[triangleIndexCount++] = c;
    }

    private boolean isEar(int ear) {
        int a = prev[ear], b = ear, c = next[ear];
        if (area(a, b, c) >= 0)
            return false;
        double ax = nx[a], bx = nx[b], cx = nx[c], ay = ny[a], by = ny[b], cy = ny[c];
        double x0 = Math.min(ax, Math.min(bx, cx)), y0 = Math.min(ay, Math.min(by, cy));
        double x1 = Math.max(ax, Math.max(bx, cx)), y1 = Math.max(ay, Math.max(by, cy));
        int p = next[c];
        while (p != a) {
            if (nx[p] >= x0 && nx[p] <= x1 && ny[p] >= y0 && ny[p] <= y1
                    && pointInTriangleExceptFirst(ax, ay, bx, by, cx, cy, nx[p], ny[p])
                    && area(prev[p], p, next[p]) >= 0)
                return false;
            p = next[p];
        }
        return true;
    }

    private boolean isEarHashed(int ear) {
        int a = prev[ear], b = ear, c = next[ear];
        if (area(a, b, c) >= 0)
            return false;
        double ax = nx[a], bx = nx[b], cx = nx[c], ay = ny[a], by = ny[b], cy = ny[c];
        double x0 = Math.min(ax, Math.min(bx, cx)), y0 = Math.min(ay, Math.min(by, cy));
        double x1 = Math.max(ax, Math.max(bx, cx)), y1 = Math.max(ay, Math.max(by, cy));
        int minZ = zOrder(x0, y0);
        int maxZ = zOrder(x1, y1);

        int p = prevZ[ear];
        int n = nextZ[ear];
        while (p != NONE && z[p] >= minZ && n != NONE && z[n] <= maxZ) {
            if (blocks(p, a, c, x0, y0, x1, y1, ax, ay, bx, by, cx, cy))
                return false;
            p = prevZ[p];
            if (blocks(n, a, c, x0, y0, x1, y1, ax, ay, bx, by, cx, cy))
                return false;
            n = nextZ[n];
        }
        while (p != NONE && z[p] >= minZ) {
            if (blocks(p, a, c, x0, y0, x1, y1, ax, ay, bx, by, cx, cy))
                return false;
            p = prevZ[p];
        }
        while (n != NONE && z[n] <= maxZ) {
            if (blocks(n, a, c, x0, y0, x1, y1, ax, ay, bx, by, cx, cy))
                return false;
            n = nextZ[n];
        }
        return true;
    }

    // A reflex point of the ring inside the ear (a, b, c)
    private boolean blocks(int p, int a, int c, double x0, double y0, double x1, double y1, double ax, double ay,
                           double bx, double by, double cx, double cy) {
        return nx[p] >= x0 && nx[p] <= x1 && ny[p] >= y0 && ny[p] <= y1 && p != a && p != c
                && pointInTriangleExceptFirst(ax, ay, bx, by, cx, cy, nx[p], ny[p])
                && area(prev[p], p, next[p]) >= 0;
    }

    private int cureLocalIntersections(int start) {
        int p = start;
        do {
            int a = prev[p];
            int b = next[next[p]];
            if (!equals(a, b) && intersects(a, p, next[p], b) && locallyInside(a, b) && locallyInside(b, a)) {
                addTriangle(index[a], index[p], index[b]);
                removeNode(p);
                removeNode(next[p]);
                p = start = b;
            }
            p = next[p];
        } while (p != start);
        return filterPoints(p, NONE);
    }

    private void splitEarcut(int start) {
        int a = start;
        do {
            int b = next[next[a]];
            while (b != prev[a]) {
                if (index[a] != index[b] && isValidDiagonal(a, b)) {
                    int c = splitPolygon(a, b);
                    a = filterPoints(a, next[a]);
                    c = filterPoints(c, next[c]);
                    earcutLinked(a, 0);
                    earcutLinked(c, 0);
                    return;
                }
                b = next[b];
            }
            a = next[a];
        } while (a != start);
    }

    private int eliminateHoles(double[] data, int count, int[] holeStarts, int holeCount, int outer) {
        if (queue.length < holeCount)
            queue = new int[Math.max(holeCount, queue.length * 2)];
        int queued = 0;
        for (int i = 0; i < holeCount; i++) {
            int start = holeStarts[i];
            int end = i < holeCount - 1 ? holeStarts[i + 1] : count;
            int list = linkedList(data, start, end, false);
            if (list == NONE)
                continue;
            if (list == next[list])
                steiner[list] = true;
            queue[queued++] = leftmost(list);
        }
        // Insertion sort: the holes are few
        for (int i = 1; i < queued; i++) {
            int node = queue[i];
            int j = i - 1;
            while (j >= 0 && compareXYSlope(queue[j], node) > 0) {
                queue[j + 1] = queue[j];
                j--;
            }
            queue[j + 1] = node;
        }
        for (int i = 0; i < queued; i++)
            outer = eliminateHole(queue[i], outer);
        return outer;
    }

    private int compareXYSlope(int a, int b) {
        double result = nx[a] - nx[b];
        if (result == 0) {
            result = ny[a] - ny[b];
            if (result == 0) {
                double aSlope = (ny[next[a]] - ny[a]) / (nx[next[a]] - nx[a]);
                double bSlope = (ny[next[b]] - ny[b]) / (nx[next[b]] - nx[b]);
                result = aSlope - bSlope;
            }
        }
        return result < 0 ? -1 : result > 0 ? 1 : 0;
    }

    private int eliminateHole(int hole, int outer) {
        int bridge = findHoleBridge(hole, outer);
        if (bridge == NONE)
            return outer;
        int bridgeReverse = splitPolygon(bridge, hole);
        filterPoints(bridgeReverse, next[bridgeReverse]);
        return filterPoints(bridge, next[bridge]);
    }

    private int findHoleBridge(int hole, int outer) {
        int p = outer;
        double hx = nx[hole], hy = ny[hole];
        double qx = Double.NEGATIVE_INFINITY;
        int m = NONE;
        if (equals(hole, p))
            return p;
        do {
            int n = next[p];
            if (equals(hole, n))
                return n;
            if (hy <= ny[p] && hy >= ny[n] && ny[n] != ny[p]) {
                double x = nx[p] + (hy - ny[p]) * (nx[n] - nx[p]) / (ny[n] - ny[p]);
                if (x <= hx && x > qx) {
                    qx = x;
                    m = nx[p] < nx[n] ? p : n;
                    if (x == hx)
                        return m;
                }
            }
            p = n;
        } while (p != outer);
        if (m == NONE)
            return NONE;

        int stop = m;
        double mx = nx[m], my = ny[m];
        double tanMin = Double.POSITIVE_INFINITY;
        p = m;
        do {
            if (hx >= nx[p] && nx[p] >= mx && hx != nx[p]
                    && pointInTriangle(hy < my ? hx : qx, hy, mx, my, hy < my ? qx : hx, hy, nx[p], ny[p])) {
                double tan = Math.abs(hy - ny[p]) / (hx - nx[p]);
                if (locallyInside(p, hole) && (tan < tanMin || (tan == tanMin
                        && (nx[p] > nx[m] || (nx[p] == nx[m] && sectorContainsSector(m, p)))))) {
                    m = p;
                    tanMin = tan;
                }
            }
            p = next[p];
        } while (p != stop);
        return m;
    }

    private boolean sectorContainsSector(int m, int p) {
        return area(prev[m], m, prev[p]) < 0 && area(next[p], m, next[m]) < 0;
    }

    private void indexCurve(int start) {
        int p = start;
        do {
            if (z[p] == 0)
                z[p] = zOrder(nx[p], ny[p]);
            prevZ[p] = prev[p];
            nextZ[p] = next[p];
            p = next[p];
        } while (p != start);
        nextZ[prevZ[p]] = NONE;
        prevZ[p] = NONE;
        sortLinked(p);
    }

    // Merge sort of the z-order list (Simon Tatham's algorithm)
    private void sortLinked(int list) {
        int inSize = 1;
        int numMerges;
        do {
            int p = list;
            list = NONE;
            int tail = NONE;
            numMerges = 0;
            while (p != NONE) {
                numMerges++;
                int q = p;
                int pSize = 0;
                for (int i = 0; i < inSize; i++) {
                    pSize++;
                    q = nextZ[q];
                    if (q == NONE)
                        break;
                }
                int qSize = inSize;
                while (pSize > 0 || (qSize > 0 && q != NONE)) {
                    int e;
                    if (pSize != 0 && (qSize == 0 || q == NONE || z[p] <= z[q])) {
                        e = p;
                        p = nextZ[p];
                        pSize--;
                    } else {
                        e = q;
                        q = nextZ[q];
                        qSize--;
                    }
                    if (tail != NONE)
                        nextZ[tail] = e;
                    else
                        list = e;
                    prevZ[e] = tail;
                    tail = e;
                }
                p = q;
            }
            nextZ[tail] = NONE;
            inSize *= 2;
        } while (numMerges > 1);
    }

    private int zOrder(double xIn, double yIn) {
        int x = (int) ((xIn - minX) * invSize);
        int y = (int) ((yIn - minY) * invSize);
        x = (x | (x << 8)) & 0x00FF00FF;
        x = (x | (x << 4)) & 0x0F0F0F0F;
        x = (x | (x << 2)) & 0x33333333;
        x = (x | (x << 1)) & 0x55555555;
        y = (y | (y << 8)) & 0x00FF00FF;
        y = (y | (y << 4)) & 0x0F0F0F0F;
        y = (y | (y << 2)) & 0x33333333;
        y = (y | (y << 1)) & 0x55555555;
        return x | (y << 1);
    }

    private int leftmost(int start) {
        int p = start;
        int leftmost = start;
        do {
            if (nx[p] < nx[leftmost] || (nx[p] == nx[leftmost] && ny[p] < ny[leftmost]))
                leftmost = p;
            p = next[p];
        } while (p != start);
        return leftmost;
    }

    private static boolean pointInTriangle(double ax, double ay, double bx, double by, double cx, double cy,
                                           double px, double py) {
        return (cx - px) * (ay - py) >= (ax - px) * (cy - py)
                && (ax - px) * (by - py) >= (bx - px) * (ay - py)
                && (bx - px) * (cy - py) >= (cx - px) * (by - py);
    }

    private static boolean pointInTriangleExceptFirst(double ax, double ay, double bx, double by, double cx,
                                                      double cy, double px, double py) {
        return !(ax == px && ay == py) && pointInTriangle(ax, ay, bx, by, cx, cy, px, py);
    }

    private boolean isValidDiagonal(int a, int b) {
        return index[next[a]] != index[b] && index[prev[a]] != index[b] && !intersectsPolygon(a, b)
                && ((locallyInside(a, b) && locallyInside(b, a) && middleInside(a, b)
                        && (area(prev[a], a, prev[b]) != 0 || area(a, prev[b], b) != 0))
                    || (equals(a, b) && area(prev[a], a, next[a]) > 0 && area(prev[b], b, next[b]) > 0));
    }

    // Twice the signed area of the triangle, negative when counter-clockwise with y up (the sign of earcut)
    private double area(int p, int q, int r) {
        return (ny[q] - ny[p]) * (nx[r] - nx[q]) - (nx[q] - nx[p]) * (ny[r] - ny[q]);
    }

    private boolean equals(int p1, int p2) {
        return nx[p1] == nx[p2] && ny[p1] == ny[p2];
    }

    private boolean intersects(int p1, int q1, int p2, int q2) {
        int o1 = sign(area(p1, q1, p2));
        int o2 = sign(area(p1, q1, q2));
        int o3 = sign(area(p2, q2, p1));
        int o4 = sign(area(p2, q2, q1));
        if (o1 != o2 && o3 != o4)
            return true;
        if (o1 == 0 && onSegment(p1, p2, q1))
            return true;
        if (o2 == 0 && onSegment(p1, q2, q1))
            return true;
        if (o3 == 0 && onSegment(p2, p1, q2))
            return true;
        return o4 == 0 && onSegment(p2, q1, q2);
    }

    private boolean onSegment(int p, int q, int r) {
        return nx[q] <= Math.max(nx[p], nx[r]) && nx[q] >= Math.min(nx[p], nx[r])
                && ny[q] <= Math.max(ny[p], ny[r]) && ny[q] >= Math.min(ny[p], ny[r]);
    }

    private static int sign(double value) {
        return value > 0 ? 1 : value < 0 ? -1 : 0;
    }

    private boolean intersectsPolygon(int a, int b) {
        int p = a;
        do {
            int n = next[p];
            if (index[p] != index[a] && index[n] != index[a] && index[p] != index[b] && index[n] != index[b]
                    && intersects(p, n, a, b))
                return true;
            p = n;
        } while (p != a);
        return false;
    }

    private boolean locallyInside(int a, int b) {
        return area(prev[a], a, next[a]) < 0
                ? area(a, b, next[a]) >= 0 && area(a, prev[a], b) >= 0
                : area(a, b, prev[a]) < 0 || area(a, next[a], b) < 0;
    }

    private boolean middleInside(int a, int b) {
        int p = a;
        boolean inside = false;
        double px = (nx[a] + nx[b]) / 2, py = (ny[a] + ny[b]) / 2;
        do {
            int n = next[p];
            if (((ny[p] > py) != (ny[n] > py)) && ny[n] != ny[p]
                    && (px < (nx[n] - nx[p]) * (py - ny[p]) / (ny[n] - ny[p]) + nx[p]))
                inside = !inside;
            p = n;
        } while (p != a);
        return inside;
    }

    // Links a to b with a bridge: the ring splits in two (or a hole joins the outer ring); the new node of b
    private int splitPolygon(int a, int b) {
        int a2 = createNode(index[a], nx[a], ny[a]);
        int b2 = createNode(index[b], nx[b], ny[b]);
        int an = next[a];
        int bp = prev[b];
        next[a] = b;
        prev[b] = a;
        next[a2] = an;
        prev[an] = a2;
        next[b2] = a2;
        prev[a2] = b2;
        next[bp] = b2;
        prev[b2] = bp;
        return b2;
    }

    private int insertNode(int i, double x, double y, int last) {
        int p = createNode(i, x, y);
        if (last == NONE) {
            prev[p] = p;
            next[p] = p;
        } else {
            next[p] = next[last];
            prev[p] = last;
            prev[next[last]] = p;
            next[last] = p;
        }
        return p;
    }

    private void removeNode(int p) {
        prev[next[p]] = prev[p];
        next[prev[p]] = next[p];
        if (prevZ[p] != NONE)
            nextZ[prevZ[p]] = nextZ[p];
        if (nextZ[p] != NONE)
            prevZ[nextZ[p]] = prevZ[p];
    }
}
