package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

/**
 * A row of linear and radial gradients of an SVG file, computed per pixel: pad, reflect, repeat, a focus, turned, a
 * transparent stop, on a stroke, in a faded group.
 */
public final class GradientsZone {
    private static final String FILE = "gradients";

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private SVGRenderer gradients;

    // rect = {left, top, width, height} in units of the world
    public GradientsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22).setText("Gradients: linear and radial, per pixel");

        gradients = SVGZone.File(FILE, area.x() + DemoZoneArea.MARGIN, area.y() + 56);
        gradients.prepare();
        style.add(gradients);
        hover.add(gradients, FILE);
    }

    public void display() {
        area.display();
        gradients.display();
    }

    public void unload() {
        area.unload();
        if (gradients != null) {
            gradients.unload();
            gradients = null;
        }
    }
}
