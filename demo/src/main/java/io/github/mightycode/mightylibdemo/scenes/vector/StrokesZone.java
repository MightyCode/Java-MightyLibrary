package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeAlignment;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EllipseRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.HexagonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

/**
 * The strokes of the shapes: the three alignments of a half transparent stroke, corners of different radii, a turning
 * shape, a stroke of one pixel, sharp edges (no anti-aliasing), a tinted texture.
 */
public final class StrokesZone {
    // Radians per second
    private static final float TURN_SPEED = 0.6f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<VectorShape2DRenderer> shapes = new ArrayList<>();
    private VectorShape2DRenderer turning;

    // rect = {left, top, width, height} in units of the world
    public StrokesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Strokes inside, centered, outside; corners, a turn, one pixel, sharp edges, a tint");

        EStrokeAlignment[] alignments = EStrokeAlignment.values();
        for (int i = 0; i < alignments.length; ++i) {
            VectorShape2DRenderer aligned = add(new RoundedRectangleRenderer().setCornerRadius(14f), i);
            aligned.setColorMode(VectorStyle.FILL);
            style.stroke(aligned, 16f, 4f, VectorStyle.HALF_STROKE);
            aligned.setStrokeAlignment(alignments[i]);
        }

        VectorShape2DRenderer corners = add(new RoundedRectangleRenderer().setCornerRadii(0f, 40f, 10f, 30f), 3);
        corners.setColorMode(VectorStyle.FILL);
        style.stroke(corners, 3f, 1f, VectorStyle.STROKE);

        turning = add(new RoundedRectangleRenderer().setCornerRadius(10f), 4);
        turning.setColorMode(VectorStyle.FILL);
        style.stroke(turning, 5f, 2f, VectorStyle.STROKE);

        VectorShape2DRenderer thin = add(new CircleRenderer(), 5);
        thin.setColorMode(VectorStyle.NONE);
        style.stroke(thin, 1f, 1f, VectorStyle.STROKE);

        // Before it is registered: the switch of the anti-aliasing keeps its sharp edges
        VectorShape2DRenderer sharpEdges = add(new HexagonRenderer(), 6);
        sharpEdges.setColorMode(VectorStyle.FILL);
        sharpEdges.setAntialiasing(false);
        style.stroke(sharpEdges, 4f, 2f, VectorStyle.STROKE);

        VectorShape2DRenderer tinted = add(new EllipseRenderer(), 7);
        tinted.setMainTextureChannel("painting");
        tinted.setColorMode(new Color4f(1f, 0.5f, 0.5f, 0.8f), false);
        style.add(tinted);

        for (VectorShape2DRenderer shape : shapes) {
            if (shape == turning)
                hover.addTurning(shape);
            else
                hover.add(shape);
        }
    }

    private VectorShape2DRenderer add(VectorShape2DRenderer shape, int column) {
        shapes.add(VectorCells.place(shape, area, column, 0));
        return shape;
    }

    public void update(float delta) {
        turning.setRotationZ(turning.getRotationAngle() + delta * TURN_SPEED);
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

    // For the tests: the shapes in the order of their columns
    public List<VectorShape2DRenderer> shapes() {
        return shapes;
    }
}
