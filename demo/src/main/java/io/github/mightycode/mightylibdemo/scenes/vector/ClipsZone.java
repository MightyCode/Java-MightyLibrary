package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

/**
 * Clip paths of an SVG file (turned, on a heart, nested, evenodd, objectBoundingBox, on a gradient stroke and a
 * non-scaling stroke) and semi-transparent strokes crossing themselves, blended once; the same file and a coin faded by
 * the opacity of the renderer.
 */
public final class ClipsZone {
    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> files = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world
    public ClipsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("Clip paths, strokes blended once, faded by the renderer");

        register("clips", add("clips", DemoZoneArea.MARGIN, 56));
        register("clips", add("clips", 436, 56).setSize(200, 130).setOpacity(0.5f));
        register("coin", add("coin", 436, 206).setSize(96, 96).setOpacity(0.5f));
    }

    // A file, its left top corner dx, dy world units from the left top of the zone
    private SVGRenderer add(String name, float dx, float dy) {
        SVGRenderer file = SVGZone.File(name, area.x() + dx, area.y() + dy);
        files.add(file);
        return file;
    }

    // Its size set: its geometry asked at once (the first frame draws it), its rectangle under the mouse
    private void register(String name, SVGRenderer file) {
        file.prepare();
        style.add(file);
        hover.add(file, name);
    }

    public void display() {
        area.display();
        for (SVGRenderer file : files)
            file.display();
    }

    public void unload() {
        area.unload();
        for (SVGRenderer file : files)
            file.unload();
        files.clear();
    }
}
