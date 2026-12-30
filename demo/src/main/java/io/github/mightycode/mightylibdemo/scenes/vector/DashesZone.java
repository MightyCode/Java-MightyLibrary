package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Dashed strokes: moving along a circle, a polyline (dashes and dots, of length 0 under round caps) and a polygon, and
 * an arrow in dashes.
 */
public final class DashesZone {
    // World units per second of the dashes moving along their line
    private static final float DASH_SPEED = 40f;
    // Kept small without a jump: a multiple of the three moving patterns (28, 34 and 20)
    private static final float DASH_PERIOD = 2380f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();
    // Their dashes move along their line
    private PathRenderer movingCircle;
    private PolylineRenderer movingPolyline;
    private PolygonRenderer movingPolygon;
    private float dashOffset;

    // rect = {left, top, width, height} in units of the world
    public DashesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Dashes moving along a circle, a polyline (with dots) and a polygon; a dashed arrow");

        VectorPath.Builder dashedCircle = new VectorPath.Builder();
        PathsZone.Circle(dashedCircle, 50, 50, 50, true);
        movingCircle = PathsZone.Path(dashedCircle.build(), EFillRule.NON_ZERO, area.x() + 30, area.y() + 95,
                110, 110);
        movingCircle.setColorMode(new Color4f(0.25f, 0.55f, 0.9f, 0.35f));
        movingCircle.setCap(EStrokeCap.ROUND);
        movingCircle.setDashes(18, 10);
        style.stroke(movingCircle, 5f, 2f, VectorStyle.STROKE);
        shapes.add(movingCircle);

        movingPolyline = new PolylineRenderer();
        List<Vector2f> points = new ArrayList<>();
        for (int i = 0; i < 6; ++i)
            points.add(new Vector2f(i * 30, (i % 2) * 50));
        movingPolyline.setPoints(points).setCap(EStrokeCap.ROUND);
        movingPolyline.setDashes(16, 9, 0, 9);
        movingPolyline.setPosition(new Vector2f(area.x() + 200, area.y() + 100));
        style.stroke(movingPolyline, 5f, 2f, VectorStyle.STROKE);
        shapes.add(movingPolyline);

        ArrowRenderer arrow = new ArrowRenderer().setLine(new Vector2f(0, 40), new Vector2f(150, -10))
                .setHead(26, 22, true);
        arrow.setDashes(12, 7);
        arrow.setPosition(new Vector2f(area.x() + 420, area.y() + 105));
        style.stroke(arrow, 5f, 2f, VectorStyle.STROKE);
        shapes.add(arrow);

        Polygon pentagon = Polygon.CreateBuilder().addVertex(new Vector2f(0, 30)).addVertex(new Vector2f(50, 0))
                .addVertex(new Vector2f(100, 30)).addVertex(new Vector2f(80, 90)).addVertex(new Vector2f(20, 90))
                .build();
        movingPolygon = new PolygonRenderer(pentagon);
        movingPolygon.setDashes(14, 6);
        movingPolygon.setReferenceDirection(EDirection.LeftUp);
        movingPolygon.setSizePix(110, 100);
        movingPolygon.setPosition(new Vector2f(area.x() + 680, area.y() + 95));
        movingPolygon.setColorMode(VectorStyle.FILL);
        style.stroke(movingPolygon, 4f, 2f, VectorStyle.STROKE);
        shapes.add(movingPolygon);

        for (VectorShape2DRenderer shape : shapes)
            hover.add(shape);
    }

    public void update(float delta) {
        dashOffset = (dashOffset + DASH_SPEED * delta) % DASH_PERIOD;
        movingCircle.setDashOffset(-dashOffset);
        movingPolyline.setDashOffset(-dashOffset);
        movingPolygon.setDashOffset(-dashOffset);
    }

    public void display() {
        area.display();
        for (VectorShape2DRenderer shape : shapes)
            shape.display();
    }

    public void unload() {
        area.unload();
        for (VectorShape2DRenderer shape : shapes)
            shape.unload();
        shapes.clear();
    }
}
