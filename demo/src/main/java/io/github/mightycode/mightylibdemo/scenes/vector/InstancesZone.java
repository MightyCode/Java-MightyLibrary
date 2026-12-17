package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

/**
 * What an SVG renderer draws from a geometry of its own, built again by the engine when it changes: a logo drawing
 * itself (a trim of its group, one stroke after the other, in a loop), marching ants (the dash offset of a selection),
 * a progress bar shown by its clip path slid by the game, an arm swinging under the round clip path of a porthole that
 * keeps cutting it where the file has it.
 */
public final class InstancesZone {
    // The pivot of the arm of the porthole, its swing, the width of the progress bar, in user units of the files
    private static final float ARM_PIVOT_X = 70, ARM_PIVOT_Y = 68;
    private static final float ARM_SWING = 0.9f;
    private static final float BAR_WIDTH = 200;
    // The logo drawn, then held whole a moment before it starts again: a loop of LOGO_LOOP for a drawing of 1
    private static final float LOGO_LOOP = 1.4f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> files = new ArrayList<>();
    private SVGRenderer logo;
    private SVGRenderer ants;
    private SVGRenderer progress;
    private SVGRenderer porthole;
    private float time;

    // rect = {left, top, width, height} in units of the world
    public InstancesZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("SVG geometry of a renderer: trim, dash offset, clips that move or stay");

        logo = add("logo", 30, 80, 160, 160);
        ants = add("ants", 230, 94, 192, 132);
        progress = add("progress", 450, 130, 220, 60);
        porthole = add("porthole", 710, 80, 160, 160);
        porthole.element("arm").setPivot(ARM_PIVOT_X, ARM_PIVOT_Y);
        pose(0f);

        for (SVGRenderer file : files) {
            file.prepare();
            style.add(file);
        }
        hover.add(logo, "logo");
        hover.add(ants, "ants");
        hover.add(progress, "progress");
        hover.add(porthole, "porthole");
    }

    // A file, its left top corner dx, dy world units from the left top of the zone
    private SVGRenderer add(String name, float dx, float dy, float width, float height) {
        SVGRenderer file = SVGZone.File(name, area.x() + dx, area.y() + dy);
        file.setSize(width, height);
        files.add(file);
        return file;
    }

    public void update(float delta) {
        time += delta;
        pose(time);
    }

    // The four files at this time in seconds: each handle given its value (the geometry built again only when one
    // changes what it is built from)
    private void pose(float seconds) {
        logo.element("logo").setTrim(0f, Math.min(1f, (seconds * 0.4f) % LOGO_LOOP));
        ants.element("selection").setDashOffset(-seconds * 12f);
        float shown = (seconds * 0.25f) % 1f;
        progress.element("progress").setPosition(-BAR_WIDTH * (1f - shown), 0f);
        porthole.element("arm").setRotation(ARM_SWING * (float) Math.sin(seconds * 1.5f));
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

    // For the tests: the logo, the ants, the progress bar and the porthole
    public List<SVGRenderer> files() {
        return files;
    }
}
