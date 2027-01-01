package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.DemoZones;
import io.github.mightycode.mightylibdemo.scenes.vector.ClipsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.CurvesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.DashesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.ElementsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.ExportsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.GradientsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.InstancesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.LinesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.PathsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.PointsZone;
import io.github.mightycode.mightylibdemo.scenes.vector.SMILZone;
import io.github.mightycode.mightylibdemo.scenes.vector.SVGZone;
import io.github.mightycode.mightylibdemo.scenes.vector.ShapesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.StrokesZone;
import io.github.mightycode.mightylibdemo.scenes.vector.TextureZone;
import io.github.mightycode.mightylibdemo.scenes.vector.VectorHover;
import io.github.mightycode.mightylibdemo.scenes.vector.VectorStyle;

/**
 * The vector drawing of the engine, zones of one world (DemoZones), a class each in scenes/vector: the shapes of
 * distance, their strokes, points, lines and polygons, filled paths and their fill rules, curves and dashes, then the
 * SVG files of the demo, their gradients, their clip paths, their elements changed by the game, files drawn into
 * textures next to the vector ones (T switches the textured column) and the geometry a renderer builds for itself (a
 * trim, a dash offset, a clip path that moves or stays), files that animate themselves (SMIL: P pauses them, V changes
 * their speed, B rings the alarm), real exports of Inkscape and Figma in both modes (H shows or hides a layer). X
 * switches the unit
 * of the strokes of the shapes of the whole scene (world units or virtual pixels), W the anti-aliasing of the shapes
 * and the files (VectorStyle); the mouse over a drawing names its renderer (VectorHover). The camera is the free camera of the demo, turned by the command
 * camera main2D rotation. ESCAPE goes back to the menu.
 * Check: python tools/scenario.py "scene Vector2D" wait-loaded "zone svg" "camera main2D zoom 3" "input key Z"
 */
public class Vector2D extends Scene {
    // The rectangles of the zones in the world: {left, top, width, height}; the zones of cells are 8 cells of 150 wide
    // and 110 high, under a text of 56 (VectorCells)
    private static final float[] SHAPES = {40, 90, 1232, 402};
    private static final float[] STROKES = {40, 552, 1232, 182};
    private static final float[] POINTS = {40, 794, 1232, 170};
    private static final float[] LINES = {40, 1024, 1232, 402};
    private static final float[] PATHS = {1320, 90, 1040, 230};
    private static final float[] CURVES = {1320, 380, 560, 330};
    private static final float[] DASHES = {1320, 770, 840, 230};
    private static final float[] SVG = {2420, 90, 960, 580};
    private static final float[] GRADIENTS = {2420, 730, 560, 200};
    private static final float[] CLIPS = {2420, 990, 660, 340};
    private static final float[] ELEMENTS = {3140, 730, 580, 340};
    private static final float[] INSTANCES = {3440, 90, 900, 300};
    private static final float[] TEXTURE = {3140, 1130, 720, 340};
    private static final float[] SMIL = {3780, 450, 860, 310};
    private static final float[] EXPORTS = {3920, 820, 560, 780};

    private VectorHover hover;
    private VectorStyle style;
    private ShapesZone shapes;
    private StrokesZone strokes;
    private PointsZone points;
    private LinesZone lines;
    private PathsZone paths;
    private CurvesZone curves;
    private DashesZone dashes;
    private SVGZone svg;
    private GradientsZone gradients;
    private ClipsZone clips;
    private ElementsZone elements;
    private InstancesZone instances;
    private TextureZone texture;
    private SMILZone smil;
    private ExportsZone exports;

    private DemoHelp demoHelp;
    private DemoZones zones;

    // The SVG files of the demo (assets/demo/svg)
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"svg"};
    }

    @Override
    public void launch(String[] args) {
        zones = DemoZones.of(this, DemoCamera.free(this));
        demoHelp = DemoHelp.of(this);
        demoHelp.keys("ESCAPE goes back to the menu",
                        demoHelp.key(VectorStyle.STROKE_UNIT_KEY)
                                + " switches the unit of the strokes (world units or virtual pixels)",
                        demoHelp.key(VectorStyle.ANTIALIASING_KEY) + " switches the anti-aliasing",
                        demoHelp.key(ElementsZone.ALERT_KEY) + " shows or hides the alert of the robots",
                        demoHelp.key(TextureZone.MODE_KEY) + " draws the right column of svg-texture in texture or in"
                                + " vector",
                        demoHelp.key(SMILZone.PAUSE_KEY) + " pauses or plays the animations of smil, "
                                + demoHelp.key(SMILZone.SPEED_KEY) + " changes their speed, "
                                + demoHelp.key(SMILZone.BEGIN_KEY) + " rings the alarm",
                        demoHelp.key(ExportsZone.LAYER_KEY) + " shows or hides the layer \"new\" of exports",
                        "The mouse over a drawing names its renderer")
                .commands("camera main2D rotation 25 turns the camera");
        setClearColor(225, 225, 232, 1f);

        hover = new VectorHover(this);
        style = new VectorStyle();
        hover.launch();
        style.launch(screenCamera2D());

        shapes = new ShapesZone(SHAPES, hover, style);
        strokes = new StrokesZone(STROKES, hover, style);
        points = new PointsZone(POINTS, hover, style);
        lines = new LinesZone(LINES, hover, style);
        paths = new PathsZone(PATHS, hover, style);
        curves = new CurvesZone(CURVES, hover, style);
        dashes = new DashesZone(DASHES, hover, style);
        svg = new SVGZone(SVG, hover, style);
        gradients = new GradientsZone(GRADIENTS, hover, style);
        clips = new ClipsZone(CLIPS, hover, style);
        elements = new ElementsZone(ELEMENTS, hover, style);
        instances = new InstancesZone(INSTANCES, hover, style);
        texture = new TextureZone(TEXTURE, hover, style);
        smil = new SMILZone(SMIL, hover, style);
        exports = new ExportsZone(EXPORTS, hover, style);
        place("shapes", SHAPES);
        place("strokes", STROKES);
        place("points", POINTS);
        place("lines", LINES);
        place("paths", PATHS);
        place("curves", CURVES);
        place("dashes", DASHES);
        place("svg", SVG);
        place("gradients", GRADIENTS);
        place("clips", CLIPS);
        place("elements", ELEMENTS);
        place("svg-texture", TEXTURE);
        place("instances", INSTANCES);
        place("smil", SMIL);
        place("exports", EXPORTS);

        shapes.launch();
        strokes.launch();
        points.launch();
        lines.launch();
        paths.launch();
        curves.launch();
        dashes.launch();
        svg.launch();
        gradients.launch();
        clips.launch();
        elements.launch();
        instances.launch();
        texture.launch();
        smil.launch();
        exports.launch();
    }

    private void place(String name, float[] rect) {
        zones.place(name, rect[0], rect[1], rect[2], rect[3]);
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            DemoScenes.OpenMenu(sceneManager());
            return;
        }

        style.update(context().getKeyboardManager());
        float delta = GameTime.DeltaTime();
        strokes.update(delta);
        points.update(delta);
        dashes.update(delta);
        svg.update(delta);
        hover.update();
        elements.update(delta, context().getKeyboardManager());
        instances.update(delta);
        texture.update(delta, context().getKeyboardManager());
        smil.update(delta, context().getKeyboardManager());
        exports.update(context().getKeyboardManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        shapes.display();
        strokes.display();
        points.display();
        lines.display();
        paths.display();
        curves.display();
        dashes.display();
        svg.display();
        gradients.display();
        clips.display();
        elements.display();
        instances.display();
        texture.display();
        smil.display();
        exports.display();
        zones.display();

        style.display();
        hover.display();

        super.display();
        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (shapes != null) {
            shapes.unload();
            strokes.unload();
            points.unload();
            lines.unload();
            paths.unload();
            curves.unload();
            dashes.unload();
            svg.unload();
            gradients.unload();
            clips.unload();
            elements.unload();
            instances.unload();
            texture.unload();
            smil.unload();
            exports.unload();
        }
        // Launched before the zones: unloaded even if a zone failed to be made
        if (style != null)
            style.unload();
        if (hover != null)
            hover.unload();
    }

    // For the tests
    VectorHover hover() {
        return hover;
    }

    VectorStyle style() {
        return style;
    }

    StrokesZone strokes() {
        return strokes;
    }

    LinesZone lines() {
        return lines;
    }

    ElementsZone elements() {
        return elements;
    }

    SVGZone svg() {
        return svg;
    }

    InstancesZone instances() {
        return instances;
    }

    TextureZone texture() {
        return texture;
    }

    SMILZone smil() {
        return smil;
    }

    ExportsZone exports() {
        return exports;
    }
}
