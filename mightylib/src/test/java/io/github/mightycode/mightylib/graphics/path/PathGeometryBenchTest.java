package io.github.mightycode.mightylib.graphics.path;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.StrokeGeometry;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.Stroker;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.internal.PathStrokes;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/*
 * Bench of the CPU cost of the geometry of a path: a typical icon (the heart and the wheel of the gear of the demo,
 * at four times their size), a path of 10 000 segments that crosses itself, 4 000 separate disks, a polyline cut into
 * a hundred dashes, the heart and the large path clipped by a disk, then their strokes turned into fills, a trim that
 * moves along the heart and the large path.
 * Only with -Dmightylib.bench=true: it measures, it checks nothing. One JSON line per case: ms per operation (median
 * of the passes after a warm-up) and bytes allocated per operation. Indicative bounds: an icon under 0.1 ms, the
 * large path under 20 ms.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
class PathGeometryBenchTest {
    private static final int PASSES = 31;

    private final PathFlattener flattener = new PathFlattener();
    private final PathTessellator tessellator = new PathTessellator();
    private final PathDasher dasher = new PathDasher();
    private final FillGeometry fill = new FillGeometry();
    private final StrokeGeometry.Builder stroke = new StrokeGeometry.Builder();

    private interface Operation {
        void run();
    }

    // The heart and the wheel of the gear of the demo (assets/demo/svg)
    private static final VectorPath HEART = new VectorPath.Builder().moveTo(16, 28).cubicTo(6, 20, 2, 15, 2, 10)
            .arcTo(7, 7, 0, false, true, 16, 7).arcTo(7, 7, 0, false, true, 30, 10).cubicTo(30, 15, 26, 20, 16, 28)
            .close().build();
    private static final VectorPath WHEEL = new VectorPath.Builder().moveTo(0, -36)
            .arcTo(36, 36, 0, true, true, 0, 36).arcTo(36, 36, 0, true, true, 0, -36).close()
            .moveTo(0, -12).arcTo(12, 12, 0, true, false, 0, 12).arcTo(12, 12, 0, true, false, 0, -12).close()
            .build();

    // Flattened at the level of four times its size, filled under the rule, stroked
    private void icon(VectorPath path, EFillRule rule) {
        int level = PathDetail.level(4f);
        float tolerance = PathDetail.tolerance(level);
        Polylines lines = flattener.flatten(path, tolerance);
        tessellator.fill(lines, rule, tolerance, "icon", fill);
        stroke.clear();
        Stroker.stroke(lines, EStrokeJoin.ROUND, EStrokeCap.BUTT, EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT, stroke);
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        return sorted[sorted.length / 2];
    }

    private static void bench(String name, int perPass, int warmUp, Operation operation) {
        for (int i = 0; i < warmUp; ++i)
            operation.run();
        double[] millis = new double[PASSES];
        for (int pass = 0; pass < PASSES; ++pass) {
            long start = System.nanoTime();
            for (int i = 0; i < perPass; ++i)
                operation.run();
            millis[pass] = (System.nanoTime() - start) / 1e6 / perPass;
        }
        double bytes = Allocations.bytesPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                operation.run();
        }, perPass);
        System.out.printf(Locale.ROOT, "{\"bench\":\"paths\",\"case\":\"%s\",\"msPerOperation\":%.4f,"
                + "\"bytesPerOperation\":%.0f}%n", name, median(millis), bytes);
    }

    @Test
    void icon() {
        bench("icon heart", 2000, 20000, () -> icon(HEART, EFillRule.NON_ZERO));
        bench("icon wheel", 2000, 20000, () -> icon(WHEEL, EFillRule.EVEN_ODD));
    }

    // A disk of 64 points around the center of a box, for the clips
    private static Polylines disk(float x, float y, float radius) {
        Polylines disk = new Polylines();
        disk.beginSubpath();
        for (int i = 0; i < 64; ++i) {
            double angle = 2 * Math.PI * i / 64;
            disk.addPoint((float) (x + radius * Math.cos(angle)), (float) (y + radius * Math.sin(angle)), true);
        }
        disk.endSubpath(true);
        return disk;
    }

    // The fills of the other cases intersected with a disk (the clip-path of an SVG)
    @Test
    void clipped() {
        int level = PathDetail.level(4f);
        float tolerance = PathDetail.tolerance(level);
        Polylines heart = new PathFlattener().flatten(HEART, tolerance);
        List<PathRegion> heartClip = Collections.singletonList(new PathRegion(disk(16, 14, 10), EFillRule.NON_ZERO));
        bench("icon heart, clipped by a disk", 2000, 20000, () -> tessellator.fillClipped(heart, EFillRule.NON_ZERO,
                heartClip, tolerance, "icon", fill));

        Polylines curve = new Polylines();
        curve.beginSubpath();
        for (int i = 0; i < 10_000; ++i) {
            double t = 2 * Math.PI * i / 10_000;
            curve.addPoint((float) (500 * Math.sin(3 * t + 0.5)), (float) (500 * Math.sin(4 * t)), false);
        }
        curve.endSubpath(true);
        List<PathRegion> curveClip = Collections.singletonList(new PathRegion(disk(0, 0, 400), EFillRule.NON_ZERO));
        bench("10000 segments, clipped by a disk", 5, 20, () -> tessellator.fillClipped(curve, EFillRule.EVEN_ODD,
                curveClip, 0.25f, "curve", fill));
    }

    // Strokes turned into fills (semi-transparent strokes, strokes of the SVG): the outline of the stroke filled; a
    // wavy line of short segments (a rope) whose width is several of them
    @Test
    void strokesAsFills() {
        PathStrokes strokes = new PathStrokes();
        List<PathRegion> none = Collections.emptyList();
        int level = PathDetail.level(4f);
        float tolerance = PathDetail.tolerance(level);
        Polylines heart = new PathFlattener().flatten(HEART, tolerance);
        bench("icon heart, stroke as a fill", 2000, 20000, () -> strokes.fillStroke(heart, null, 0f,
                EStrokeJoin.ROUND, EStrokeCap.BUTT, EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT, 1, none, tolerance,
                "icon", tessellator, fill));

        for (int points : new int[]{100, 1000}) {
            Polylines rope = new Polylines();
            rope.beginSubpath();
            for (int i = 0; i < points; ++i)
                rope.addPoint(i * 2f, (float) (50 * Math.sin(i * 0.3)), false);
            rope.endSubpath(false);
            bench("rope of " + points + " points, stroke as a fill", points < 1000 ? 200 : 10, 200, () -> strokes.fillStroke(
                    rope, null, 0f, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT,
                    2, none, 0.25f, "rope", tessellator, fill));
        }
    }

    // A Lissajous curve of 10 000 segments: crossings, then filled under both rules and stroked
    @Test
    void largePath() {
        Polylines curve = new Polylines();
        curve.beginSubpath();
        for (int i = 0; i < 10_000; ++i) {
            double t = 2 * Math.PI * i / 10_000;
            curve.addPoint((float) (500 * Math.sin(3 * t + 0.5)), (float) (500 * Math.sin(4 * t)), false);
        }
        curve.endSubpath(true);
        bench("10000 segments, fill NON_ZERO", 5, 20, () -> tessellator.fill(curve, EFillRule.NON_ZERO, 0.25f,
                "curve", fill));
        bench("10000 segments, fill EVEN_ODD", 5, 20, () -> tessellator.fill(curve, EFillRule.EVEN_ODD, 0.25f,
                "curve", fill));
        bench("10000 segments, stroke", 5, 20, () -> {
            stroke.clear();
            Stroker.stroke(curve, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT,
                    stroke);
        });
    }

    // 4 000 separate disks of 32 points (dots of a pattern, glyphs of a text): the winding of each one
    @Test
    void manyDisks() {
        Polylines dots = new Polylines();
        for (int k = 0; k < 4000; ++k) {
            dots.beginSubpath();
            float x = (k % 64) * 10, y = (k / 64) * 10f;
            for (int i = 0; i < 32; ++i) {
                double angle = 2 * Math.PI * i / 32;
                dots.addPoint((float) (x + 3 * Math.cos(angle)), (float) (y + 3 * Math.sin(angle)), true);
            }
            dots.endSubpath(true);
        }
        bench("4000 disks, fill NON_ZERO", 5, 20, () -> tessellator.fill(dots, EFillRule.NON_ZERO, 0.01f, "dots",
                fill));
    }

    // A trim that moves along the heart (flattened at four times its size) and along a path of 10 000 segments, then
    // stroked: the cost of a line that draws itself, rebuilt at each change
    @Test
    void trim() {
        PolylineTrim trim = new PolylineTrim();
        Polylines heart = new Polylines();
        heart.addAll(flattener.flatten(HEART, PathDetail.tolerance(PathDetail.level(4f))));
        Polylines pieces = new Polylines();
        float[] offset = {0};
        bench("trim icon heart, stroke", 2000, 20000, () -> {
            offset[0] += 0.001f;
            trim.trim(heart, 0, 0.6f, offset[0], pieces);
            stroke.clear();
            Stroker.stroke(pieces, EStrokeJoin.ROUND, EStrokeCap.ROUND, EStrokeCap.ROUND,
                    Stroker.DEFAULT_MITER_LIMIT, stroke);
        });
        Polylines curve = new Polylines();
        curve.beginSubpath();
        for (int i = 0; i < 10_000; ++i) {
            double t = 2 * Math.PI * i / 10_000;
            curve.addPoint((float) (500 * Math.sin(3 * t + 0.5)), (float) (500 * Math.sin(4 * t)), false);
        }
        curve.endSubpath(true);
        bench("trim 10000 segments", 200, 2000, () -> {
            offset[0] += 0.001f;
            trim.trim(curve, 0, 0.6f, offset[0], pieces);
        });
        bench("trim 10000 segments, stroke", 5, 20, () -> {
            offset[0] += 0.001f;
            trim.trim(curve, 0, 0.6f, offset[0], pieces);
            stroke.clear();
            Stroker.stroke(pieces, EStrokeJoin.MITER, EStrokeCap.BUTT, EStrokeCap.BUTT, Stroker.DEFAULT_MITER_LIMIT,
                    stroke);
        });
    }

    // A disk of radius 50 at the level 16 (a deep zoom), whole and cropped to a view of 2 000 pixels on its edge:
    // flattened then filled
    @Test
    void croppedToTheView() {
        VectorPath disk = new VectorPath.Builder().moveTo(50, 0).arcTo(50, 50, 0, false, true, -50, 0)
                .arcTo(50, 50, 0, false, true, 50, 0).close().build();
        int level = 16;
        float tolerance = PathDetail.tolerance(level);
        float half = 1000f / (1 << level);
        PathCrop view = new PathCrop(50f - half, -half, 50f + half, half);
        Polylines lines = new Polylines();
        bench("disk at the level 16, whole", 5, 20, () -> {
            flattener.flatten(disk, tolerance, lines);
            tessellator.fill(lines, EFillRule.NON_ZERO, tolerance, "disk", fill);
        });
        bench("disk at the level 16, cropped to 2000 px", 5, 20, () -> {
            flattener.flatten(disk, tolerance, view, lines);
            tessellator.fill(lines, EFillRule.NON_ZERO, tolerance, "disk", fill);
        });
        // A quarter that crosses the view: past the bound of its segments at the level 20
        float fine = PathDetail.tolerance(20);
        float fineHalf = 1000f / (1 << 20);
        PathCrop fineView = new PathCrop(-fineHalf, 50f - fineHalf, fineHalf, 50f + fineHalf);
        bench("disk at the level 20, cropped to 2000 px", 5, 20, () -> {
            flattener.flatten(disk, fine, fineView, lines);
            tessellator.fill(lines, EFillRule.NON_ZERO, fine, "disk", fill);
        });
    }

    // A zigzag of 1 000 units cut into a hundred dashes, then stroked
    @Test
    void hundredDashes() {
        Polylines zigzag = new Polylines();
        zigzag.beginSubpath();
        for (int i = 0; i <= 20; ++i)
            zigzag.addPoint(i * 30, (i % 2) * 40, false);
        zigzag.endSubpath(false);
        float[] pattern = {6, 4};
        Polylines dashes = new Polylines();
        bench("100 dashes", 2000, 20000, () -> {
            dasher.dash(zigzag, pattern, 0, "zigzag", dashes);
            stroke.clear();
            Stroker.stroke(dashes, EStrokeJoin.MITER, EStrokeCap.ROUND, EStrokeCap.ROUND,
                    Stroker.DEFAULT_MITER_LIMIT, stroke);
        });
    }
}
