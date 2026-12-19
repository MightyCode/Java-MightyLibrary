package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.graphics.gui.TextureDrawable;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Reference scene of the image tests (ReferenceImagesGLTest): the SVG files of the demo drawn by SVGRenderer. The coin
 * at three sizes, hearts tinted by their currentColor, buttons faded, a turned gear, mirrored and stretched files (the
 * stretched heart faded, its stroke blended once), a dashed outline whose cross keeps its width in pixels, a row of
 * linear and radial gradients, clip paths and semi-transparent strokes crossing themselves, a robot posed by the
 * handles of its elements (an arm raised, a body recolored, a head turned, both copies of an eye looking aside, an eye
 * grown, its hidden alert shown) next to a robot tinted, and the geometry renderers build for themselves: a logo
 * trimmed in sequence, a selection with its dashes moved, a progress bar shown by its clip path slid, an arm turned
 * under the round clip path of a porthole. With the argument texture, every file is drawn through its
 * image in a texture (ESVGDrawMode.TEXTURE). With the argument smil, only the animated files of the demo instead, each
 * one stopped at three times by a seek of its animations (a spinner, a pulse, a pulse also swung by a handle of the
 * game, three dots lit in turn, a ship on its track). With the argument smil-geometry, the files that animate their
 * geometry and their gradients, stopped the same way (dots that bounce, rings that grow from nothing, a ring whose dash
 * grows, a morphed shape, a gradient that turns and changes colors). With the argument gui, the drawings of the GUI
 * (IGUIDrawable.draw, no input): a row by drawing in each state (a rounded color, a pixel art frame in nine-slice, the
 * groups of an SVG button in nine-slice, an SVG row, an SVG icon), then the SVG button and the pixel art frame in
 * nine-slice at three sizes. With the argument exports, the real exports of the editors (icons of Tango from Inkscape and
 * of Fluent Emoji from Figma, copied as they are): a row by file, in vector then in texture, every layer shown. Still:
 * no help text, no animation playing. Do not
 * change it without generating its references again (tools/references.py --update).
 */
public class ReferenceSVG2D extends Scene {
    private final List<SVGRenderer> files = new ArrayList<>();
    // The variant gui: its drawings, null otherwise
    private List<IGUIDrawable> drawings;

    @Override
    protected String[] getInvolvedBatch() {
        // gui for its variant gui only, loaded in every variant: the batches are asked before the arguments are known
        return new String[]{"svg", "gui"};
    }

    // The times the animated files are stopped at (smil), in seconds: none at the end of an interval (rounded either
    // way)
    private static final float[] SMIL_TIMES = {0.3f, 1.0f, 1.7f};
    private static final float[] SMIL_GEOMETRY_TIMES = {0.4f, 1.1f, 1.9f};
    private static final String[] SMIL_FILES = {"smil-spinner", "smil-pulse", "smil-pulse", "smil-dots", "smil-orbit"};
    private static final String[] SMIL_GEOMETRY_FILES = {"smil-bounce", "smil-rings", "smil-dashes", "smil-morph",
            "smil-gradient"};
    private static final String[] EXPORT_FILES = {"tango-document-new", "tango-dialog-error", "tango-face-smile",
            "fluent-gem-stone", "fluent-red-apple"};

    @Override
    public void launch(String[] args) {
        DemoCamera.free(this);
        setClearColor(0.12f, 0.12f, 0.16f, 1f);
        if (args != null && Arrays.asList(args).contains("smil")) {
            launchSMIL(SMIL_FILES, SMIL_TIMES);
            return;
        }
        if (args != null && Arrays.asList(args).contains("smil-geometry")) {
            launchSMIL(SMIL_GEOMETRY_FILES, SMIL_GEOMETRY_TIMES);
            return;
        }
        if (args != null && Arrays.asList(args).contains("exports")) {
            launchExports();
            return;
        }
        if (args != null && Arrays.asList(args).contains("gui")) {
            drawings = new ArrayList<>();
            drawings.add(new ColorDrawable(new Color4f(0.2f, 0.45f, 0.85f, 1f)).setCornerRadius(6f)
                    .setColor(EGUIState.HOVERED, new Color4f(0.35f, 0.6f, 1f, 1f))
                    .setColor(EGUIState.PRESSED, new Color4f(0.1f, 0.3f, 0.65f, 1f)));
            drawings.add(new TextureDrawable("pixelFrame").setNineSlice(4, 4, 4, 4).setCornerScale(2)
                    .setTint(EGUIState.NORMAL, new Color4f(0.85f, 0.85f, 0.85f, 1f))
                    .setTint(EGUIState.PRESSED, new Color4f(0.65f, 0.65f, 0.65f, 1f)));
            drawings.add(new SVGDrawable("gui-button"));
            drawings.add(new SVGDrawable("gui-row"));
            drawings.add(new SVGDrawable("gui-play").setCurrentColor(new Color4f(0.95f, 0.8f, 0.2f, 1f)));
            return;
        }

        file("coin", 20, 20).setSize(32, 32);
        file("coin", 62, 20).setSize(64, 64);
        file("coin", 136, 20).setSize(128, 128);
        file("gear", 340, 80).setSize(110, 110).setReferenceDirection(EDirection.None).setRotationZ(0.3f);
        file("coin", 470, 20).setSize(-80, 80);
        // Its stroke under the opacity of the renderer: blended once
        file("heart", 500, 20).setSize(130, 60).setOpacity(0.5f);
        // Clip paths and semi-transparent strokes crossing themselves
        file("clips", 478, 88).setSize(156, 101);

        Color4f[] tints = {null, new Color4f(0.9f, 0.15f, 0.2f, 1f), new Color4f(0.2f, 0.5f, 1f, 1f)};
        for (int i = 0; i < tints.length; ++i)
            file("heart", 20 + i * 60, 170).setSize(48, 48).setCurrentColor(tints[i]);

        float[] opacities = {1f, 0.5f};
        for (int i = 0; i < opacities.length; ++i)
            file("button", 210 + i * 130, 180).setOpacity(opacities[i]);

        file("outline", 20, 240);
        file("outline", 140, 240).setSize(200, 110);
        file("outline", 360, 240).setSize(120, 72).setAntialiasing(false);
        file("button", 500, 250).setSize(120, 40).setRotationZ(-0.4f);
        file("gradients", 492, 306).setSize(140, 42);

        // Elements changed for one renderer: the same file posed, then tinted
        SVGRenderer posed = file("robot", 20, 305).setSize(40, 47);
        posed.element("arm").setPivot(105, 70).setRotation(-2f);
        posed.element("body").setFillColor(new Color4f(0.3f, 0.75f, 0.35f, 1f));
        posed.element("head").setRotation(-0.2f);
        posed.element("pupil").setPosition(3, -1);
        posed.element("rightEye").setScale(1.6f);
        posed.element("alert").setVisible(true);
        file("robot", 66, 305).setSize(40, 47).element("robot").setTint(new Color4f(1f, 0.85f, 0.4f, 1f));

        // A geometry of their own: trim, dash offset, a clip moved, an element moved under a clip
        file("logo", 274, 140).setSize(36, 36).element("logo").setTrim(0f, 0.6f);
        file("ants", 314, 140).setSize(54, 37).element("selection").setDashOffset(3f);
        file("progress", 372, 149).setSize(66, 18).element("progress").setPosition(-80f, 0f);
        file("porthole", 442, 140).setSize(34, 34).element("arm").setPivot(70, 68).setRotation(0.6f);

        boolean texture = args != null && Arrays.asList(args).contains("texture");
        for (SVGRenderer file : files) {
            if (texture)
                file.setDrawMode(ESVGDrawMode.TEXTURE);
            file.prepare();
        }
    }

    // A row by time, a column by file: each animation paused, then placed at the time of its row
    private void launchSMIL(String[] names, float[] times) {
        for (int row = 0; row < times.length; ++row) {
            for (int column = 0; column < names.length; ++column) {
                SVGRenderer file = file(names[column], 20 + column * 120, 20 + row * 115);
                file.setSize(100, names[column].equals("smil-dots") ? 50 : 100);
                // The second pulse swung by a handle, over its animated scale
                if (column == 2 && names[column].equals("smil-pulse"))
                    file.element("beat").setRotation(0.4f);
                file.animation().pause();
                file.animation().seek(times[row]);
                file.prepare();
            }
        }
    }

    // A row by file: in vector, then in texture
    private void launchExports() {
        for (int row = 0; row < EXPORT_FILES.length; ++row) {
            ESVGDrawMode[] modes = {ESVGDrawMode.VECTOR, ESVGDrawMode.TEXTURE};
            for (int column = 0; column < modes.length; ++column) {
                SVGRenderer file = file(EXPORT_FILES[row], 20 + column * 84, 20 + row * 66);
                file.setSize(60, 60);
                file.setDrawMode(modes[column]);
                file.prepare();
            }
        }
    }

    private SVGRenderer file(String name, float x, float y) {
        SVGRenderer renderer = new SVGRenderer(name);
        renderer.setX(x);
        renderer.setY(y);
        files.add(renderer);
        return renderer;
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE))
            DemoScenes.OpenMenu(sceneManager());
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        for (SVGRenderer file : files)
            file.display();
        if (drawings != null)
            displayDrawings();

        setAndDisplayRealScene();
    }

    // A row by drawing, a column by state (an icon in a square), then the nine-slices at three sizes
    private void displayDrawings() {
        EGUIState[] states = EGUIState.values();
        for (int row = 0; row < drawings.size(); ++row) {
            IGUIDrawable drawing = drawings.get(row);
            boolean icon = row == drawings.size() - 1;
            for (int column = 0; column < states.length; ++column) {
                drawing.draw(camera2D(), 20 + column * 150, 20 + row * 56, icon ? 40 : 130, 40, states[column]);
            }
        }
        float[][] sizes = {{60, 24}, {170, 44}, {290, 68}};
        float x = 20;
        for (float[] size : sizes) {
            drawings.get(2).draw(camera2D(), x, 310, size[0], size[1], EGUIState.NORMAL);
            drawings.get(1).draw(camera2D(), x, 390, size[0], size[1], EGUIState.HOVERED);
            x += size[0] + 20;
        }
    }

    @Override
    public void unload() {
        super.unload();
        for (SVGRenderer file : files)
            file.unload();
        files.clear();
        if (drawings != null) {
            for (IGUIDrawable drawing : drawings)
                drawing.unload();
            drawings = null;
        }
    }
}
