package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArcRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.ArrowRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.CircleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.HexagonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PolylineRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RegularPolygonRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.VectorShape2DRenderer;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

// The cells of the zones of shapes, lines and points of Vector2D: rows of cells under the text of the zone, a shape
// centered in each one with the size of its kind
final class VectorCells {
    static final float WIDTH = 150f;
    static final float HEIGHT = 110f;
    // From the top of the zone to the top of the first row, under its text
    static final float TOP = 56f;

    private VectorCells() {}

    // The center of the cell, in units of the world (a column or a row between two cells is possible)
    static float x(DemoZoneArea area, float column) {
        return area.x() + DemoZoneArea.MARGIN + (column + 0.5f) * WIDTH;
    }

    static float y(DemoZoneArea area, float row) {
        return area.y() + TOP + (row + 0.5f) * HEIGHT;
    }

    // The shape centered in the cell (column, row); a line keeps its points around its position
    static <T extends VectorShape2DRenderer> T place(T shape, DemoZoneArea area, int column, int row) {
        shape.setReferenceDirection(EDirection.None);
        if (shape instanceof PolylineRenderer || shape instanceof ArrowRenderer)
            shape.setSizePix(1, 1);
        else if (shape instanceof HexagonRenderer)
            shape.setSizePix(100, 100 * HexagonRenderer.STRETCH_RATIO);
        else if (shape instanceof CircleRenderer || shape instanceof ArcRenderer
                || shape instanceof RegularPolygonRenderer)
            shape.setSizePix(85, 85);
        else
            shape.setSizePix(120, 85);
        shape.setPosition(new Vector2f(x(area, column), y(area, row)));
        return shape;
    }
}
