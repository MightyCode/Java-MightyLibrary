package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylib.utils.math.geometry.Polygon;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * Filled vector paths (PathRenderer) and their fill rules: the letters O and B with their holes (EVEN_ODD), a ring (two
 * circles of opposite directions, NON_ZERO), the same five-pointed star under NON_ZERO (full) and EVEN_ODD (hollow
 * center), three circles overlapping (NON_ZERO: their union), a polygon whose edges cross (NON_ZERO).
 */
public final class PathsZone {
    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public PathsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Paths: holes, a ring, a star under both fill rules, a union of circles, crossed edges");

        add(letterO(), EFillRule.EVEN_ODD, 30, 100, 120);
        add(letterB(), EFillRule.EVEN_ODD, 160, 90, 120);
        VectorPath.Builder ring = new VectorPath.Builder();
        Circle(ring, 50, 50, 50, true);
        Circle(ring, 50, 50, 28, false);
        add(ring.build(), EFillRule.NON_ZERO, 290, 110, 110);
        add(star(), EFillRule.NON_ZERO, 440, 120, 120);
        add(star(), EFillRule.EVEN_ODD, 580, 120, 120);
        VectorPath.Builder overlapping = new VectorPath.Builder();
        Circle(overlapping, 40, 40, 40, true);
        Circle(overlapping, 90, 40, 40, true);
        Circle(overlapping, 65, 85, 40, true);
        add(overlapping.build(), EFillRule.NON_ZERO, 740, 130, 125);

        // A polygon whose edges cross: filled under NON_ZERO
        Polygon crossing = Polygon.CreateBuilder().addVertex(new Vector2f(0, 0)).addVertex(new Vector2f(100, 80))
                .addVertex(new Vector2f(100, 0)).addVertex(new Vector2f(0, 80)).addVertex(new Vector2f(50, 100))
                .build();
        PolygonRenderer polygon = new PolygonRenderer(crossing);
        polygon.setReferenceDirection(EDirection.LeftUp);
        polygon.setSizePix(110, 100);
        polygon.setPosition(new Vector2f(area.x() + 900, area.y() + 70));
        polygon.setColorMode(VectorStyle.FILL);
        style.stroke(polygon, 4f, 2f, VectorStyle.STROKE);
        shapes.add(polygon);

        for (VectorShape2DRenderer shape : shapes)
            hover.add(shape);
    }

    // A path of the row, its left top corner dx world units from the left of the zone
    private void add(VectorPath path, EFillRule rule, float dx, float width, float height) {
        PathRenderer renderer = Path(path, rule, area.x() + dx, area.y() + 70, width, height);
        style.stroke(renderer, 2f, 1f, VectorStyle.STROKE);
        shapes.add(renderer);
    }

    // A filled path, its left top corner at (x, y), stretched to the size: the stroke is registered by the caller
    static PathRenderer Path(VectorPath path, EFillRule rule, float x, float y, float width, float height) {
        PathRenderer renderer = new PathRenderer(path).setFillRule(rule);
        renderer.setReferenceDirection(EDirection.LeftUp);
        renderer.setSizePix(width, height);
        renderer.setPosition(new Vector2f(x, y));
        renderer.setColorMode(VectorStyle.FILL);
        return renderer;
    }

    // A circle of two arcs, in the direction of the sweep flag
    static void Circle(VectorPath.Builder builder, float x, float y, float radius, boolean sweep) {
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
