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
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * The vector paths (PathRenderer) and the dashes of the shapes. Top: the letters O and B with their holes (EVEN_ODD),
 * a ring (two circles of opposite directions, NON_ZERO), the same five-pointed star drawn in one go under NON_ZERO
 * (full) and EVEN_ODD (hollow center), three circles overlapping (NON_ZERO: their union). Middle: a spiral of cubic
 * curves, flattened finer at each zoom by 2 (level of detail and triangles shown at the top left), thick strokes with
 * each join. Bottom: dashes moving along a circle, a polyline, an arrow and a polygon in dashes, a polygon whose edges
 * cross. Camera: Z Q S D or the arrows move, Shift doubles the speed, the right button drags, the wheel zooms.
 */
public class VectorPaths2D extends Scene {
    private static final Color4f FILL = new Color4f(0.25f, 0.55f, 0.9f, 1f);
    private static final Color4f STROKE = new Color4f(0.95f, 0.85f, 0.3f, 1f);
    private static final Color4f NONE = new Color4f(0f, 0f, 0f, 0f);
    // World units per second of the dashes moving along their line
    private static final float DASH_SPEED = 40f;

    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();
    // Their dashes move along their line
    private PathRenderer movingCircle;
    private PolylineRenderer movingPolyline;
    private PolygonRenderer movingPolygon;
    private PathRenderer spiral;
    private Text info;
    private float dashOffset;
    private int shownLevel = Integer.MIN_VALUE;
    private int shownTriangles = -1;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this);

        Camera2D hudCamera = screenCamera2D();
        DemoCamera.free(this);
        setClearColor(0.12f, 0.12f, 0.16f, 1f);

        // Letters and rings: holes and fill rules
        path(letterO(), EFillRule.EVEN_ODD, 90, 110, 100, 120);
        path(letterB(), EFillRule.EVEN_ODD, 220, 110, 90, 120);
        VectorPath.Builder ring = new VectorPath.Builder();
        circle(ring, 50, 50, 50, true);
        circle(ring, 50, 50, 28, false);
        path(ring.build(), EFillRule.NON_ZERO, 350, 110, 110, 110);
        path(star(), EFillRule.NON_ZERO, 500, 110, 120, 120);
        path(star(), EFillRule.EVEN_ODD, 640, 110, 120, 120);
        VectorPath.Builder overlapping = new VectorPath.Builder();
        circle(overlapping, 40, 40, 40, true);
        circle(overlapping, 90, 40, 40, true);
        circle(overlapping, 65, 85, 40, true);
        path(overlapping.build(), EFillRule.NON_ZERO, 800, 110, 130, 125);

        // Curves: the level of detail follows the zoom
        spiral = path(spiral(), EFillRule.NON_ZERO, 150, 330, 220, 220);
        spiral.setColorMode(NONE);
        spiral.setStrokeWidth(4f);
        spiral.setCap(EStrokeCap.ROUND);

        // Thick strokes, one join each
        EStrokeJoin[] joins = EStrokeJoin.values();
        for (int i = 0; i < joins.length; ++i) {
            PathRenderer zigzag = path(new VectorPath.Builder().moveTo(0, 60).lineTo(30, 0).lineTo(60, 60)
                    .lineTo(90, 10).build(), EFillRule.NON_ZERO, 360 + i * 130, 330, 90, 60);
            zigzag.setColorMode(NONE);
            zigzag.setStrokeWidth(16f);
            zigzag.setJoin(joins[i]);
            zigzag.setCap(EStrokeCap.values()[i]);
        }

        // Dashes: moving along a circle, on a polyline, an arrow and a polygon
        VectorPath.Builder dashedCircle = new VectorPath.Builder();
        circle(dashedCircle, 50, 50, 50, true);
        movingCircle = path(dashedCircle.build(), EFillRule.NON_ZERO, 100, 540, 110, 110);
        movingCircle.setColorMode(new Color4f(0.25f, 0.55f, 0.9f, 0.35f));
        movingCircle.setStrokeWidth(5f);
        movingCircle.setCap(EStrokeCap.ROUND);
        movingCircle.setDashes(18, 10);

        PolylineRenderer polyline = new PolylineRenderer();
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < 6; ++i)
            points.add(new Vector2f(i * 30, (i % 2) * 50));
        polyline.setPoints(points).setCap(EStrokeCap.ROUND);
        polyline.setDashes(16, 8, 2, 8);
        polyline.setPosition(new Vector2f(210, 515));
        polyline.setStrokeWidth(5f);
        polyline.setStrokeColor(STROKE);
        shapes.add(polyline);
        movingPolyline = polyline;

        ArrowRenderer arrow = new ArrowRenderer().setLine(new Vector2f(0, 40), new Vector2f(150, -10))
                .setHead(26, 22, true);
        arrow.setDashes(12, 7);
        arrow.setPosition(new Vector2f(430, 520));
        arrow.setStrokeWidth(5f);
        arrow.setStrokeColor(STROKE);
        shapes.add(arrow);

        Polygon pentagon = Polygon.CreateBuilder().addVertex(new Vector2f(0, 30)).addVertex(new Vector2f(50, 0))
                .addVertex(new Vector2f(100, 30)).addVertex(new Vector2f(80, 90)).addVertex(new Vector2f(20, 90))
                .build();
        PolygonRenderer dashedPolygon = new PolygonRenderer(pentagon);
        dashedPolygon.setDashes(14, 6);
        polygon(dashedPolygon, 710, 540, 110, 100);
        movingPolygon = dashedPolygon;

        // A polygon whose edges cross: filled under NON_ZERO
        Polygon crossing = Polygon.CreateBuilder().addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(100, 80))
                .addVertex(new Vector2f(100, 0)).addVertex(new Vector2f(0, 80)).addVertex(new Vector2f(50, 100))
                .build();
        polygon(new PolygonRenderer(crossing), 870, 540, 110, 100);

        info = new Text();
        info.setReferenceCamera(hudCamera);
        info.setFontSize(18).setReference(EDirection.LeftUp).setColor(new Color4f(1, 1, 1, 1))
                .setPosition(new Vector2f(10, 10));
        info.setText("");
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
        polygon.setStrokeWidth(4f);
        shapes.add(polygon);
    }

    // A circle of two arcs, in the direction of the sweep flag
    private static void circle(VectorPath.Builder builder, float x, float y, float radius, boolean sweep) {
        builder.moveTo(x + radius, y).arcTo(radius, radius, 0, false, sweep, x - radius, y)
                .arcTo(radius, radius, 0, false, sweep, x + radius, y).close();
    }

    private static VectorPath letterO() {
        VectorPath.Builder builder = new VectorPath.Builder();
        builder.moveTo(100, 60).arcTo(50, 60, 0, false, true, 0, 60).arcTo(50, 60, 0, false, true, 100, 60).close();
        builder.moveTo(78, 60).arcTo(28, 40, 0, false, true, 22, 60).arcTo(28, 40, 0, false, true, 78, 60).close();
        return builder.build();
    }

    // A stem and two bowls, a hole in each bowl
    private static VectorPath letterB() {
        return new VectorPath.Builder()
                .moveTo(0, 0).lineTo(50, 0).cubicTo(85, 0, 85, 55, 52, 57).cubicTo(95, 60, 95, 120, 50, 120)
                .lineTo(0, 120).close()
                .moveTo(22, 20).lineTo(45, 20).cubicTo(62, 20, 62, 47, 45, 47).lineTo(22, 47).close()
                .moveTo(22, 67).lineTo(48, 67).cubicTo(70, 67, 70, 100, 48, 100).lineTo(22, 100).close()
                .build();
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

    // Turns of cubic curves growing away from the center
    private static VectorPath spiral() {
        VectorPath.Builder builder = new VectorPath.Builder().moveTo(0, 0);
        float radius = 4f;
        for (int quarter = 0; quarter < 16; ++quarter) {
            double from = quarter * Math.PI / 2, to = from + Math.PI / 2;
            float next = radius * 1.25f;
            // A quarter of a circle by a cubic: control points along the tangents
            float k = 0.5523f;
            float x0 = radius * (float) Math.cos(from), y0 = radius * (float) Math.sin(from);
            float x3 = next * (float) Math.cos(to), y3 = next * (float) Math.sin(to);
            float x1 = x0 - k * radius * (float) Math.sin(from), y1 = y0 + k * radius * (float) Math.cos(from);
            float x2 = x3 + k * next * (float) Math.sin(to), y2 = y3 - k * next * (float) Math.cos(to);
            if (quarter == 0)
                builder.moveTo(x0, y0);
            builder.cubicTo(x1, y1, x2, y2, x3, y3);
            radius = next;
        }
        return builder.build();
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[]{});

        // Kept small without a jump: a multiple of the three patterns (28, 34 and 20)
        dashOffset = (dashOffset + DASH_SPEED * GameTime.DeltaTime()) % 2380f;
        movingCircle.setDashOffset(-dashOffset);
        movingPolyline.setDashOffset(-dashOffset);
        movingPolygon.setDashOffset(-dashOffset);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (VectorShape2DRenderer shape : shapes)
            shape.display();

        // Shown once the spiral is built at the level of the current zoom
        if (spiral.getDetailLevel() != shownLevel || spiral.getFillTriangleCount() != shownTriangles) {
            shownLevel = spiral.getDetailLevel();
            shownTriangles = spiral.getFillTriangleCount();
            info.setText("Spiral: level of detail " + shownLevel + ", " + shownTriangles + " triangles of fill");
        }
        info.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        for (VectorShape2DRenderer shape : shapes)
            shape.unload();
        shapes.clear();
        if (info != null)
            info.unload();
    }
}
