package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.path.EFillRule;
import io.github.mightycode.mightylib.graphics.path.VectorPath;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.EStrokeCap;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.PathRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

/**
 * A spiral of cubic curves, flattened finer at each zoom by 2: its level of detail and its triangles are written in
 * the zone once it is built at the level of the current zoom.
 */
public final class CurvesZone {
    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private PathRenderer spiral;
    private Text info;
    private int shownLevel = Integer.MIN_VALUE;
    private int shownTriangles = -1;

    // rect = {left, top, width, height} in units of the world
    public CurvesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22).setText("Curves: flattened finer at each zoom");
        info = area.text(DemoZoneArea.MARGIN, 50, 18);

        spiral = PathsZone.Path(spiral(), EFillRule.NON_ZERO, area.x() + 30, area.y() + 90, 220, 220);
        spiral.setColorMode(VectorStyle.NONE);
        spiral.setCap(EStrokeCap.ROUND);
        style.stroke(spiral, 4f, 2f, VectorStyle.STROKE);
        hover.add(spiral);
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

    public void display() {
        area.display();
        spiral.display();

        // Written once the spiral is built at the level of the current zoom: shown at the next frame
        if (spiral.getDetailLevel() != shownLevel || spiral.getFillTriangleCount() != shownTriangles) {
            shownLevel = spiral.getDetailLevel();
            shownTriangles = spiral.getFillTriangleCount();
            info.setText("Level of detail " + shownLevel + ", " + shownTriangles + " triangles of fill");
        }
    }

    public void unload() {
        area.unload();
        if (spiral != null) {
            spiral.unload();
            spiral = null;
        }
    }
}
