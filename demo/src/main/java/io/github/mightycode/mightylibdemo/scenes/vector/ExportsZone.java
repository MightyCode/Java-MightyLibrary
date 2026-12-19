package io.github.mightycode.mightylibdemo.scenes.vector;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_H;

/**
 * Real exports of the editors, copied as they are (assets/demo/svg/exports): icons of the Tango Desktop Project
 * (Inkscape) and of Fluent Emoji (Figma), a row each, small and large in vector then the same in texture. H shows or
 * hides the layer "new" of the Inkscape file in both modes; the blurs of the apple (filters) are left out, with the
 * WARNING of the loader.
 */
public final class ExportsZone {
    public static final int LAYER_KEY = GLFW_KEY_H;
    // The file whose layer H shows or hides, and the id of that layer (inkscape:groupmode="layer")
    public static final String LAYER_FILE = "tango-document-new";
    public static final String LAYER_ID = "layer4";
    private static final String[] FILES = {
            LAYER_FILE, "tango-dialog-error", "tango-face-smile", "fluent-gem-stone", "fluent-red-apple"};
    private static final String[] NOTES = {
            "Inkscape, 3 layers", "Inkscape, 4 layers", "Inkscape, circles of sodipodi",
            "Figma, gradients", "Figma, 2 blurs left out (WARNING)"};
    private static final float SMALL = 48, LARGE = 96;
    private static final float TOP = 80, ROW = 132;
    private static final float COLUMN = 270;

    private final DemoZoneArea area;
    private final VectorHover hover;
    private final VectorStyle style;
    private final List<SVGRenderer> vector = new ArrayList<>();
    private final List<SVGRenderer> textured = new ArrayList<>();
    private final List<SVGRenderer> layered = new ArrayList<>();
    private Text layerText;
    private boolean layerShown = true;

    // rect = {left, top, width, height} in units of the world
    public ExportsZone(float[] rect, VectorHover hover, VectorStyle style) {
        area = new DemoZoneArea(rect);
        this.hover = hover;
        this.style = style;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 22).setText("Real exports | the same in texture");
        area.text(DemoZoneArea.MARGIN, 46, 16).setText("Tango (Inkscape) and Fluent Emoji (Figma), as exported");
        for (int i = 0; i < FILES.length; ++i) {
            float y = area.y() + TOP + i * ROW;
            for (int column = 0; column < 2; ++column) {
                ESVGDrawMode mode = column == 0 ? ESVGDrawMode.VECTOR : ESVGDrawMode.TEXTURE;
                float x = area.x() + DemoZoneArea.MARGIN + column * COLUMN;
                add(FILES[i], x, y, SMALL, mode);
                add(FILES[i], x + SMALL + 10, y, LARGE, mode);
            }
            area.text(DemoZoneArea.MARGIN, TOP + i * ROW + LARGE + 4, 15).setText(FILES[i] + ": " + NOTES[i]);
        }
        layerText = area.text(DemoZoneArea.MARGIN, TOP + FILES.length * ROW, 18);
        showLayer();
    }

    private void add(String name, float x, float y, float size, ESVGDrawMode drawMode) {
        SVGRenderer file = SVGZone.File(name, x, y);
        file.setSize(size, size);
        file.setDrawMode(drawMode);
        file.prepare();
        style.add(file);
        hover.add(file, name + " " + (int) size + (drawMode == ESVGDrawMode.TEXTURE ? " (texture)" : " (vector)"));
        (drawMode == ESVGDrawMode.TEXTURE ? textured : vector).add(file);
        if (name.equals(LAYER_FILE))
            layered.add(file);
    }

    // Shown: the visibility of the file back (the layer is shown in the file), so the renderers draw the file as it is
    // and its copies in texture share the image of the file
    private void showLayer() {
        for (SVGRenderer file : layered) {
            if (layerShown)
                file.element(LAYER_ID).clearVisible();
            else
                file.element(LAYER_ID).setVisible(false);
        }
        layerText.setText("Layer \"new\" of " + LAYER_FILE + ": " + (layerShown ? "shown" : "hidden")
                + " (H switches)");
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(LAYER_KEY)) {
            layerShown = !layerShown;
            showLayer();
        }
    }

    public void display() {
        area.display();
        for (SVGRenderer file : vector)
            file.display();
        for (SVGRenderer file : textured)
            file.display();
    }

    public void unload() {
        area.unload();
        for (SVGRenderer file : vector)
            file.unload();
        for (SVGRenderer file : textured)
            file.unload();
        vector.clear();
        textured.clear();
        layered.clear();
    }

    // For the tests: the files in vector and in texture, the renderers of the file with the layer
    public List<SVGRenderer> vectorFiles() {
        return vector;
    }

    public List<SVGRenderer> texturedFiles() {
        return textured;
    }

    public List<SVGRenderer> layeredFiles() {
        return layered;
    }

    public boolean layerShown() {
        return layerShown;
    }
}
