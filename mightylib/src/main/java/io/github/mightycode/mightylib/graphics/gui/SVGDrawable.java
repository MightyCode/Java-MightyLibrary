package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.svg.ESVGDrawMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.resources.svg.ESVGAlign;
import io.github.mightycode.mightylib.resources.svg.SVGData;
import io.github.mightycode.mightylib.resources.svg.SVGDocument;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * An SVG file drawn in the rectangle, its states taken from the same file by ids: the groups {@code normal},
 * {@code hover}, {@code pressed} and {@code disabled} by default, the one of the state shown and the others hidden. A
 * state whose id is not in the file shows {@code normal} (DISABLED: {@code normal} faded, half its opacity); a file
 * without these ids is drawn whole in every state. In nine-slice when margins are given (user units of the viewBox),
 * else when the file has a {@code <rect id="slice">} (hidden), else scaled uniformly and placed by its alignment. In
 * texture mode by default (a nine-slice is drawn in texture only).
 *
 * <p>One SVGRenderer by look (by look and by size drawn without nine-slice), shared by the elements of the style: in
 * texture, renderers of the same look and size share one image; in nine-slice, the image is at the size of the
 * document whatever the size drawn. States given the same id share their look.
 */
public final class SVGDrawable implements IGUIDrawable {
    /** Default ids of the groups of the states in the file. */
    public static final String NORMAL_ID = "normal", HOVERED_ID = "hover", PRESSED_ID = "pressed",
            DISABLED_ID = "disabled";

    // The looks: a state shown by its group, or NORMAL faded (DISABLED without its group)
    static final int FADED = EGUIState.values().length;

    private final String svgName;
    private final String[] stateIds = {NORMAL_ID, HOVERED_ID, PRESSED_ID, DISABLED_ID};
    private String sliceId = SVGDocument.NINE_SLICE_ID;
    private boolean marginsGiven;
    private final Vector4f givenMargins = new Vector4f();
    private ESVGAlign align = ESVGAlign.X_MID_Y_MID;
    private ESVGDrawMode drawMode = ESVGDrawMode.TEXTURE;
    private Color4f currentColor;

    // What the file holds, read from its document once it is loaded (again when it changes)
    private SVGDocument resolvedFor;
    private final boolean[] present = new boolean[EGUIState.values().length];
    private boolean slicePresent;
    private boolean sliced;
    private final Vector4f margins = new Vector4f();
    private float documentWidth, documentHeight;

    // The renderers by look (and size without nine-slice), created at their first draw (main thread)
    private final List<Entry> entries = new ArrayList<>();
    // Reads the document before the first look is known
    private SVGRenderer probe;
    // Told once that nothing loads the file
    private boolean warnedNotLoaded;

    private static final class Entry {
        final int look;
        final float width, height;
        final SVGRenderer renderer;
        Camera2D camera;
        SVGDocument configuredFor;

        Entry(int look, float width, float height, SVGRenderer renderer) {
            this.look = look;
            this.width = width;
            this.height = height;
            this.renderer = renderer;
        }
    }

    /** The SVG file of this name (svg.json), loaded by a batch of the scene; else nothing is drawn, with a WARNING. */
    public SVGDrawable(String svgName) {
        this.svgName = Objects.requireNonNull(svgName, "svgName");
    }

    /** The name of the SVG file drawn. */
    public String svgName() {
        return svgName;
    }

    /**
     * The id of the group shown in a state (null: the state shows NORMAL, or NORMAL faded for DISABLED; NORMAL null:
     * the file drawn whole in every state). States given the same id show the same group.
     */
    public SVGDrawable setStateId(EGUIState state, String id) {
        stateIds[state.ordinal()] = id;
        forget();
        return this;
    }

    public String stateId(EGUIState state) {
        return stateIds[state.ordinal()];
    }

    /**
     * The id of the {@code <rect>} whose box gives the nine-slice margins when none is given; "slice" by default,
     * null: no margins read from the file.
     */
    public SVGDrawable setSliceId(String id) {
        sliceId = id;
        forget();
        return this;
    }

    /** Nine-slice margins in user units of the viewBox, from its sides; they win over those of the file. */
    public SVGDrawable setNineSlice(float left, float top, float right, float bottom) {
        marginsGiven = true;
        givenMargins.set(Math.max(0, left), Math.max(0, top), Math.max(0, right), Math.max(0, bottom));
        forget();
        return this;
    }

    /** No margins of its own: those of the {@code <rect>} of the file, else no nine-slice. */
    public SVGDrawable clearNineSlice() {
        marginsGiven = false;
        forget();
        return this;
    }

    /**
     * Where the file scaled uniformly goes in the rectangle (without nine-slice), the center by default; NONE: the
     * size of the rectangle, the file placed in it by its own preserveAspectRatio.
     */
    public SVGDrawable setAlign(ESVGAlign align) {
        this.align = Objects.requireNonNull(align, "align");
        // The sizes drawn change: the renderers of the sizes before let go
        forget();
        return this;
    }

    public ESVGAlign getAlign() {
        return align;
    }

    /** Texture (the default) or vector, for every renderer of the drawing. */
    public SVGDrawable setDrawMode(ESVGDrawMode mode) {
        drawMode = Objects.requireNonNull(mode, "mode");
        for (Entry entry : entries)
            entry.renderer.setDrawMode(mode);
        return this;
    }

    public ESVGDrawMode getDrawMode() {
        return drawMode;
    }

    /** The currentColor of the file (copied); null for the color of the file. */
    public SVGDrawable setCurrentColor(Color4f color) {
        currentColor = color == null ? null : color.copy();
        for (Entry entry : entries)
            entry.renderer.setCurrentColor(currentColor);
        return this;
    }

    @Override
    public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
        if (width <= 0 || height <= 0)
            return;

        SVGDocument document = document();
        if (document == null)
            return;
        if (resolvedFor != document)
            resolve(document);

        int look = look(state);
        float drawnWidth = width, drawnHeight = height, drawnX = x, drawnY = y;
        if (!sliced && align != ESVGAlign.NONE && documentWidth > 0 && documentHeight > 0) {
            float fit = Math.min(width / documentWidth, height / documentHeight);
            drawnWidth = documentWidth * fit;
            drawnHeight = documentHeight * fit;
            drawnX = x + (width - drawnWidth) * align.x();
            drawnY = y + (height - drawnHeight) * align.y();
        }

        Entry entry = entry(look, drawnWidth, drawnHeight);
        if (entry.configuredFor != document)
            configure(entry, document);
        // In nine-slice, one renderer for every size: its parts laid out at each draw, its image at the document size
        if (sliced)
            entry.renderer.setSize(drawnWidth, drawnHeight);
        if (entry.camera != camera) {
            entry.camera = camera;
            entry.renderer.setReferenceCamera(camera);
        }
        entry.renderer.setX(drawnX);
        entry.renderer.setY(drawnY);
        entry.renderer.display();
    }

    // The document of the file, null while it loads (a renderer holds the file meanwhile)
    private SVGDocument document() {
        SVGRenderer reader = !entries.isEmpty() ? entries.get(0).renderer : probe;
        if (reader == null) {
            probe = new SVGRenderer(svgName);
            reader = probe;
        }
        SVGData data = reader.getSVG();
        if (data == null)
            return null;

        SVGDocument document = data.document();
        if (document == null && !warnedNotLoaded)
            warnedNotLoaded = DrawableFiles.WarnIfNotLoaded(data, SVGDrawable.class);
        return document;
    }

    // What the file holds: the groups of the states, the rectangle of the slice, the margins
    void resolve(SVGDocument document) {
        resolvedFor = document;
        for (EGUIState state : EGUIState.values()) {
            String id = stateIds[state.ordinal()];
            present[state.ordinal()] = id != null && !document.findAll(id).isEmpty();
        }
        // NORMAL absent: no group of a state is told apart, the file is drawn whole
        if (!present[EGUIState.NORMAL.ordinal()]) {
            for (int i = 0; i < present.length; ++i)
                present[i] = false;
        }
        slicePresent = sliceId != null && document.nineSliceMargins(sliceId, margins) != null;
        if (marginsGiven)
            margins.set(givenMargins);
        sliced = marginsGiven || slicePresent;
        documentWidth = document.width();
        documentHeight = document.height();
    }

    // The look drawn in a state (after resolve): its group (the first state of the same id), else NORMAL, DISABLED
    // without group NORMAL faded
    int look(EGUIState state) {
        if (present[state.ordinal()]) {
            for (EGUIState first : EGUIState.values()) {
                if (stateIds[state.ordinal()].equals(stateIds[first.ordinal()]))
                    return first.ordinal();
            }
        }
        return state == EGUIState.DISABLED ? FADED : EGUIState.NORMAL.ordinal();
    }

    boolean isSliced() {
        return sliced;
    }

    // The nine-slice margins after resolve (read only)
    Vector4f margins() {
        return margins;
    }

    private Entry entry(int look, float width, float height) {
        for (Entry entry : entries) {
            if (entry.look == look && (sliced || entry.width == width && entry.height == height))
                return entry;
        }

        SVGRenderer renderer;
        if (probe != null) {
            renderer = probe;
            probe = null;
        } else {
            renderer = new SVGRenderer(svgName);
        }
        renderer.setDrawMode(drawMode);
        renderer.setSize(width, height);
        if (currentColor != null)
            renderer.setCurrentColor(currentColor);
        Entry entry = new Entry(look, width, height, renderer);
        entries.add(entry);
        return entry;
    }

    // The handles of the look: its group shown, those of the other states hidden, the rectangle of the slice hidden
    private void configure(Entry entry, SVGDocument document) {
        entry.configuredFor = document;
        SVGRenderer renderer = entry.renderer;
        String shownId = stateIds[entry.look == FADED ? EGUIState.NORMAL.ordinal() : entry.look];
        // By id: a group given to several states shown when one of them is the look
        for (EGUIState state : EGUIState.values()) {
            String id = stateIds[state.ordinal()];
            if (present[state.ordinal()])
                renderer.element(id).setVisible(id.equals(shownId));
        }
        if (slicePresent)
            renderer.element(sliceId).setVisible(false);
        renderer.setOpacity(entry.look == FADED ? StateColors.DISABLED_FADE : 1f);
        if (sliced)
            renderer.setNineSlice(margins.x, margins.y, margins.z, margins.w);
        else
            renderer.clearNineSlice();
    }

    /** Number of renderers made: one by look (and size drawn without nine-slice). */
    public int rendererCount() {
        return entries.size();
    }

    @Override
    public void unload() {
        forget();
        warnedNotLoaded = false;
        if (probe != null) {
            probe.unload();
            probe = null;
        }
    }

    // The ids or the margins changed: the renderers made again at their next draw, the file read again
    private void forget() {
        for (Entry entry : entries)
            entry.renderer.unload();
        entries.clear();
        resolvedFor = null;
    }
}
