package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

/**
 * The SVG files of the demo drawn as vectors in the 2D batch (SVGRenderer): the coin at four sizes, a level of detail
 * each (the geometry of a file is built on the workers at the level of its size on screen: a new level at each zoom by
 * 2, the nearest one drawn while it builds; the level of the largest coin is written in the zone), a turning gear,
 * mirrored and stretched files, hearts tinted by their currentColor, buttons faded by the opacity of the renderer, a
 * dashed outline whose cross and ring keep their width in pixels (non-scaling-stroke).
 */
public final class SVGZone {
    private static final Color4f[] TINTS = {null, new Color4f(0.9f, 0.15f, 0.2f, 1f),
            new Color4f(0.2f, 0.5f, 1f, 1f), new Color4f(0.3f, 0.85f, 0.35f, 1f), new Color4f(1f, 1f, 1f, 1f)};
    // Radians per second
    private static final float GEAR_SPEED = 0.6f;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> files = new ArrayList<>();
    // The name of each file, for the tooltip
    private final List<String> names = new ArrayList<>();
    private SVGRenderer largestCoin;
    private SVGRenderer gear;
    private float gearAngle;
    private Text info;
    private int shownAsked = Integer.MIN_VALUE;
    private int shownDrawn = Integer.MIN_VALUE;

    // rect = {left, top, width, height} in units of the world
    public SVGZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22)
                .setText("SVG files: sizes, a turn, mirrors, currentColor, opacity, non-scaling strokes");
        info = area.text(DemoZoneArea.MARGIN, 48, 18);

        // The coin at four sizes: a level of detail each
        float x = 30;
        for (int i = 0; i < 4; ++i) {
            float size = 32 << i;
            largestCoin = add("coin", x, 80).setSize(size, size);
            x += size + 20;
        }

        // A turning gear, mirrored and stretched files
        gear = add("gear", 660, 150);
        gear.setSize(96, 96).setReferenceDirection(EDirection.None);
        add("coin", 800, 120).setSize(-64, 64);
        add("heart", 820, 130).setSize(110, 50);

        // Hearts tinted by their currentColor (the first one keeps the color of the file)
        for (int i = 0; i < TINTS.length; ++i)
            add("heart", 30 + i * 80, 370).setSize(64, 64).setCurrentColor(TINTS[i]);

        // Buttons faded by the opacity of the renderer
        float[] opacities = {1f, 0.6f, 0.3f};
        for (int i = 0; i < opacities.length; ++i)
            add("button", 30 + i * 140, 460).setOpacity(opacities[i]);

        // A dashed outline (user units) whose cross and ring keep their width in pixels: compare when zooming
        add("outline", 500, 370);
        add("outline", 620, 370).setSize(300, 180);

        // The geometries asked at once: the first frame draws them. The sizes of the documents are known: their batch
        // is loaded before the launch
        for (int i = 0; i < files.size(); ++i) {
            SVGRenderer file = files.get(i);
            file.prepare();
            style.add(file);
            if (file == gear)
                hover.addTurning(file, names.get(i));
            else
                hover.add(file, names.get(i));
        }
    }

    // A file, its reference point (left top by default) dx, dy world units from the left top of the zone
    private SVGRenderer add(String name, float dx, float dy) {
        SVGRenderer file = File(name, area.x() + dx, area.y() + dy);
        files.add(file);
        names.add(name);
        return file;
    }

    // A file of the batch svg, its reference point at (x, y)
    static SVGRenderer File(String name, float x, float y) {
        SVGRenderer file = new SVGRenderer(name);
        file.setX(x);
        file.setY(y);
        return file;
    }

    public void update(float delta) {
        gearAngle = (gearAngle + GEAR_SPEED * delta) % (float) (2 * Math.PI);
        gear.setRotationZ(gearAngle);
    }

    public void display() {
        area.display();
        for (SVGRenderer file : files)
            file.display();

        // Written when the level of the largest coin changes: asked by its size on screen, drawn once built
        if (largestCoin.getDetailLevel() != shownAsked || largestCoin.getDrawnDetailLevel() != shownDrawn) {
            shownAsked = largestCoin.getDetailLevel();
            shownDrawn = largestCoin.getDrawnDetailLevel();
            info.setText("Largest coin: level of detail " + shownAsked
                    + (shownDrawn == shownAsked ? "" : " (level " + shownDrawn + " drawn while it builds)"));
        }
    }

    public void unload() {
        area.unload();
        for (SVGRenderer file : files)
            file.unload();
        files.clear();
        names.clear();
    }

    // For the tests: the files of the zone
    public List<SVGRenderer> files() {
        return files;
    }
}
