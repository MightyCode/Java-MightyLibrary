package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Reference scene of the image tests (ReferenceImagesGLTest): vector paths and dashes. A letter O and a ring (holes),
 * a star under NON_ZERO then EVEN_ODD, overlapping circles, a polygon whose edges cross; curves; thick strokes with
 * each join and cap; dashes with an offset on a path, a polyline, an arrow and a polygon; a semi-transparent polyline
 * that crosses itself and a semi-transparent arrow, blended once. Still: no help text, no animation. Do not change it
 * without generating its references again (tools/references.py --update).
 */
public class ReferencePaths2D extends Scene {
    private static final Color4f FILL = new Color4f(0.25f, 0.55f, 0.9f, 1f);
    private static final Color4f STROKE = new Color4f(0.95f, 0.85f, 0.3f, 1f);
    private static final Color4f NONE = new Color4f(0f, 0f, 0f, 0f);

    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(0.12f, 0.12f, 0.16f, 1f);

        // Holes, fill rules, crossings
        VectorPath.Builder letter = new VectorPath.Builder();
        ellipse(letter, 50, 60, 50, 60, true);
        ellipse(letter, 50, 60, 28, 40, true);
        path(letter.build(), EFillRule.EVEN_ODD, 45, 60, 60, 80);
        VectorPath.Builder ring = new VectorPath.Builder();
        ellipse(ring, 50, 50, 50, 50, true);
        ellipse(ring, 50, 50, 28, 28, false);
        path(ring.build(), EFillRule.NON_ZERO, 130, 60, 80, 80);
        path(star(), EFillRule.NON_ZERO, 225, 60, 90, 90);
        path(star(), EFillRule.EVEN_ODD, 325, 60, 90, 90);
        VectorPath.Builder overlapping = new VectorPath.Builder();
        ellipse(overlapping, 40, 40, 40, 40, true);
        ellipse(overlapping, 90, 40, 40, 40, true);
        ellipse(overlapping, 65, 85, 40, 40, true);
        path(overlapping.build(), EFillRule.NON_ZERO, 435, 60, 100, 96);
        Polygon crossing = Polygon.CreateBuilder().addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(100, 80))
                .addVertex(new Vector2f(100, 0)).addVertex(new Vector2f(0, 80)).addVertex(new Vector2f(50, 100))
                .build();
        PolygonRenderer crossingRenderer = new PolygonRenderer(crossing);
        polygon(crossingRenderer, 565, 60, 90, 80);

        // Curves (a cubic and a quadratic, a hole made by an arc) and thick strokes
        PathRenderer curves = path(new VectorPath.Builder().moveTo(0, 40).cubicTo(0, -10, 90, -15, 100, 30)
                .quadTo(110, 90, 40, 85).cubicTo(10, 82, 0, 70, 0, 40).close()
                .moveTo(70, 45).arcTo(20, 20, 0, true, false, 69, 44).close().build(), EFillRule.NON_ZERO,
                65, 180, 110, 90);
        curves.setStrokeWidth(3f);
        EStrokeJoin[] joins = EStrokeJoin.values();
        EStrokeCap[] caps = EStrokeCap.values();
        for (int i = 0; i < joins.length; ++i) {
            PathRenderer zigzag = path(new VectorPath.Builder().moveTo(0, 60).lineTo(30, 0).lineTo(60, 60)
                    .lineTo(90, 10).build(), EFillRule.NON_ZERO, 200 + i * 105, 180, 80, 54);
            zigzag.setColorMode(NONE);
            zigzag.setStrokeWidth(12f);
            zigzag.setJoin(joins[i]);
            zigzag.setCap(caps[i]);
        }
        PathRenderer wave = path(new VectorPath.Builder().moveTo(0, 0).cubicTo(30, -40, 60, 40, 90, 0)
                .build(), EFillRule.NON_ZERO, 565, 180, 90, 50);
        wave.setColorMode(NONE);
        wave.setStrokeWidth(5f);
        wave.setCap(EStrokeCap.ROUND);

        // Dashes, with an offset
        VectorPath.Builder circle = new VectorPath.Builder();
        ellipse(circle, 50, 50, 50, 50, true);
        PathRenderer dashedCircle = path(circle.build(), EFillRule.NON_ZERO, 60, 300, 80, 80);
        dashedCircle.setColorMode(new Color4f(0.25f, 0.55f, 0.9f, 0.35f));
        dashedCircle.setStrokeWidth(4f);
        dashedCircle.setCap(EStrokeCap.ROUND);
        dashedCircle.setDashes(14, 8);
        dashedCircle.setDashOffset(5);

        PolylineRenderer polyline = new PolylineRenderer();
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < 6; ++i)
            points.add(new Vector2f(i * 26, (i % 2) * 44));
        polyline.setPoints(points).setCap(EStrokeCap.SQUARE);
        polyline.setDashes(12, 6, 3, 6);
        polyline.setDashOffset(-4);
        polyline.setPosition(new Vector2f(140, 278));
        polyline.setStrokeWidth(4f);
        polyline.setStrokeColor(STROKE);
        shapes.add(polyline);

        ArrowRenderer arrow = new ArrowRenderer().setLine(new Vector2f(0, 36), new Vector2f(130, -6))
                .setHead(22, 18, true);
        arrow.setDashes(10, 6);
        arrow.setPosition(new Vector2f(330, 282));
        arrow.setStrokeWidth(4f);
        arrow.setStrokeColor(STROKE);
        shapes.add(arrow);

        Polygon pentagon = Polygon.CreateBuilder().addVertex(new Vector2f(0, 30)).addVertex(new Vector2f(50, 0))
                .addVertex(new Vector2f(100, 30)).addVertex(new Vector2f(80, 90)).addVertex(new Vector2f(20, 90))
                .build();
        PolygonRenderer dashedPolygon = new PolygonRenderer(pentagon);
        dashedPolygon.setDashes(12, 5);
        dashedPolygon.setDashOffset(3);
        polygon(dashedPolygon, 560, 300, 90, 80);

        // Semi-transparent: a line that crosses itself and an arrow whose filled head meets its line, each blended
        // once
        Color4f halfStroke = new Color4f(1f, 1f, 1f, 0.5f);
        PolylineRenderer halfLine = new PolylineRenderer();
        halfLine.setPoints(List.of(new Vector2f(0, 0), new Vector2f(40, 50), new Vector2f(40, 0),
                new Vector2f(0, 50)));
        halfLine.setPosition(new Vector2f(468, 105));
        halfLine.setStrokeWidth(7f);
        halfLine.setStrokeColor(halfStroke);
        shapes.add(halfLine);
        ArrowRenderer halfArrow = new ArrowRenderer().setLine(new Vector2f(0, 22), new Vector2f(140, 0))
                .setHead(20, 18, true);
        halfArrow.setPosition(new Vector2f(485, 212));
        halfArrow.setStrokeWidth(6f);
        halfArrow.setStrokeColor(halfStroke);
        shapes.add(halfArrow);
    }

    private PathRenderer path(VectorPath path, EFillRule rule, float x, float y, float width, float height) {
        PathRenderer renderer = new PathRenderer(path).setFillRule(rule);
        renderer.setSizePix(width, height);
        renderer.setPosition(new Vector2f(x, y));
        renderer.setColorMode(FILL);
        renderer.setStrokeColor(STROKE);
        renderer.setStrokeWidth(2f);
        shapes.add(renderer);
        return renderer;
    }

    private void polygon(PolygonRenderer polygon, float x, float y, float width, float height) {
        polygon.setSizePix(width, height);
        polygon.setPosition(new Vector2f(x, y));
        polygon.setColorMode(FILL);
        polygon.setStrokeColor(STROKE);
        polygon.setStrokeWidth(3f);
        shapes.add(polygon);
    }

    // An ellipse of two arcs, in the direction of the sweep flag
    private static void ellipse(VectorPath.Builder builder, float x, float y, float radiusX, float radiusY,
                                boolean sweep) {
        builder.moveTo(x + radiusX, y).arcTo(radiusX, radiusY, 0, false, sweep, x - radiusX, y)
                .arcTo(radiusX, radiusY, 0, false, sweep, x + radiusX, y).close();
    }

    private static VectorPath star() {
        VectorPath.Builder builder = new VectorPath.Builder();
        for (int k = 0; k < 5; ++k) {
            double angle = -Math.PI / 2 + k * 4 * Math.PI / 5;
            float x = 50 + 50 * (float) Math.cos(angle), y = 50 + 50 * (float) Math.sin(angle);
            if (k == 0)
                builder.moveTo(x, y);
            else
                builder.lineTo(x, y);
        }
        return builder.close().build();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (VectorShape2DRenderer shape : shapes)
            shape.display();

        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        for (VectorShape2DRenderer shape : shapes)
            shape.unload();
        shapes.clear();
    }
}
