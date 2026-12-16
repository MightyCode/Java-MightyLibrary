package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArcRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.GridRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.HexagonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RegularPolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.TriangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Each shape of distance (rounded rectangle, circle, ellipse, triangle, two arcs, pentagon, hexagon) in a column:
 * filled with a stroke, stroke only, textured with a stroke; over a background grid of lines one pixel wide.
 */
public final class ShapesZone {
    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();
    private GridRenderer grid;

    // rect = {left, top, width, height} in units of the world
    public ShapesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Smooth edges at every zoom: filled with a stroke, stroke only, textured");

        // Under the shapes: registered first, found last
        grid = new GridRenderer();
        grid.setSizePix(area.width(), area.height());
        grid.setStrokeColor(new Color4f(1f, 1f, 1f, 0.12f));
        grid.setPosition(new Vector2f(area.centerX(), area.centerY()));
        hover.add(style.add(grid));

        List<Supplier<VectorShape2DRenderer>> factories = List.of(
                () -> new RoundedRectangleRenderer().setCornerRadius(20f),
                CircleRenderer::new,
                EllipseRenderer::new,
                TriangleRenderer::new,
                () -> new ArcRenderer().setInnerRatio(0.5f).setAngles((float) Math.PI, (float) (Math.PI * 1.5)),
                () -> new ArcRenderer().setAngles((float) (-Math.PI * 0.25), (float) (Math.PI * 1.5)),
                () -> new RegularPolygonRenderer(5),
                HexagonRenderer::new);

        for (int column = 0; column < factories.size(); ++column) {
            VectorShape2DRenderer filled = add(factories.get(column).get(), column, 0);
            filled.setColorMode(VectorStyle.FILL);
            style.stroke(filled, 5f, 2f, VectorStyle.STROKE);

            VectorShape2DRenderer strokeOnly = add(factories.get(column).get(), column, 1);
            strokeOnly.setColorMode(VectorStyle.NONE);
            style.stroke(strokeOnly, 5f, 2f, VectorStyle.STROKE);

            VectorShape2DRenderer textured = add(factories.get(column).get(), column, 2);
            textured.setMainTextureChannel("painting");
            style.stroke(textured, 3f, 1f, VectorStyle.STROKE);
        }
        for (VectorShape2DRenderer shape : shapes)
            hover.add(shape);
    }

    private VectorShape2DRenderer add(VectorShape2DRenderer shape, int column, int row) {
        shapes.add(VectorCells.place(shape, area, column, row));
        return shape;
    }

    public void display() {
        area.display();
        grid.display();
        for (VectorShape2DRenderer shape : shapes)
            shape.display();
    }

    public void unload() {
        area.unload();
        if (grid != null) {
            grid.unload();
            grid = null;
        }
        for (VectorShape2DRenderer shape : shapes)
            shape.unload();
        shapes.clear();
    }
}
