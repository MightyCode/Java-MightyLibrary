package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeJoin;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeUnit;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Lines and polygons: a zigzag per join (row: miter, round, bevel) and cap (column: butt, round, square), a closed half
 * transparent star, a line of one screen pixel at every zoom, a filled and an open arrow, a concave polygon with a
 * stroke and a textured one.
 */
public final class LinesZone {
    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();
    private VectorShape2DRenderer hairline;

    // rect = {left, top, width, height} in units of the world
    public LinesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Lines: a join per row, a cap per column; a star, a hairline, arrows, polygons");

        EStrokeJoin[] joins = {EStrokeJoin.MITER, EStrokeJoin.ROUND, EStrokeJoin.BEVEL};
        EStrokeCap[] caps = EStrokeCap.values();
        for (int row = 0; row < joins.length; ++row) {
            for (int column = 0; column < caps.length; ++column) {
                PolylineRenderer zigzag = new PolylineRenderer();
                zigzag.setPoints(List.of(new Vector2f(-45, 25), new Vector2f(-15, -25), new Vector2f(10, 25),
                        new Vector2f(45, -10)));
                zigzag.setJoin(joins[row]);
                zigzag.setCap(caps[column]);
                add(zigzag, column, row);
                style.stroke(zigzag, 12f, 5f, VectorStyle.STROKE);
            }
        }

        // A closed star, half transparent: no overlap at its joins
        PolylineRenderer star = new PolylineRenderer();
        List<Vector2f> starPoints = new ArrayList<>();
        for (int i = 0; i < 10; ++i) {
            double angle = -Math.PI / 2 + i * Math.PI / 5;
            float radius = i % 2 == 0 ? 45f : 20f;
            starPoints.add(new Vector2f((float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius));
        }
        star.setPoints(starPoints).setClosed(true);
        star.setJoin(EStrokeJoin.ROUND);
        add(star, 3, 0);
        style.stroke(star, 8f, 3f, VectorStyle.HALF_STROKE);

        ArrowRenderer filled = new ArrowRenderer();
        filled.setLine(new Vector2f(-50, 20), new Vector2f(50, -20));
        add(filled, 5, 0);
        style.stroke(filled, 5f, 2f, VectorStyle.STROKE);

        ArrowRenderer open = new ArrowRenderer();
        open.setPoints(List.of(new Vector2f(-50, 25), new Vector2f(-10, -25), new Vector2f(20, 20),
                new Vector2f(50, -20)));
        open.setHead(18f, 20f, false);
        open.setJoin(EStrokeJoin.ROUND);
        open.setCap(EStrokeCap.ROUND);
        add(open, 6, 0);
        style.stroke(open, 5f, 2f, VectorStyle.STROKE);

        Polygon concave = Polygon.CreateBuilder()
                .addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(1, 0.4f)).addVertex(new Vector2f(2, 0))
                .addVertex(new Vector2f(1.6f, 1)).addVertex(new Vector2f(2, 2)).addVertex(new Vector2f(0.2f, 1.6f))
                .build();
        VectorShape2DRenderer concaveRenderer = add(new PolygonRenderer(concave), 7, 0);
        concaveRenderer.setColorMode(VectorStyle.FILL);
        style.stroke(concaveRenderer, 5f, 2f, VectorStyle.STROKE);

        // A concave polygon, textured
        Polygon texturedConcave = Polygon.CreateBuilder()
                .addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(0.5f, -0.5f))
                .addVertex(new Vector2f(0.5f, 0.5f)).addVertex(new Vector2f(1.5f, 0.5f))
                .addVertex(new Vector2f(1f, 1f)).addVertex(new Vector2f(0f, 1f))
                .build();
        VectorShape2DRenderer textured = add(new PolygonRenderer(texturedConcave), 7, 1);
        textured.setMainTextureChannel("painting");
        style.stroke(textured, 3f, 1f, VectorStyle.STROKE);

        // One pixel of the screen at every zoom, whatever the unit of the other strokes: drawn last
        PolylineRenderer line = new PolylineRenderer();
        line.setPoints(List.of(new Vector2f(-50, 30), new Vector2f(0, -30), new Vector2f(50, 30)));
        line.setStrokeUnit(EStrokeUnit.SCREEN_PIXELS);
        line.setStrokeWidth(1f);
        line.setStrokeColor(VectorStyle.STROKE);
        hairline = add(line, 4, 0);
        style.add(line);

        for (VectorShape2DRenderer shape : shapes)
            hover.add(shape);
    }

    private VectorShape2DRenderer add(VectorShape2DRenderer shape, int column, int row) {
        shapes.add(VectorCells.place(shape, area, column, row));
        return shape;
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
        hairline = null;
    }

    // For the tests: the line of one pixel of the screen, its stroke its own (not switched by the key of the unit)
    public VectorShape2DRenderer hairline() {
        return hairline;
    }
}
