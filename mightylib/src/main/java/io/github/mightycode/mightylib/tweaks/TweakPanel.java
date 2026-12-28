package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.graphics.gui.TextField;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.tweaks.TweakInspectorModel.EntryRow;
import io.github.mightycode.mightylib.tweaks.TweakInspectorModel.NodeRow;
import io.github.mightycode.mightylib.tweaks.TweakPanelModel.EControl;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

/*
 * The content of the debug window of the tweaks, in two zones under a search field: the hierarchy (the nodes of the
 * tree, a fold arrow, the name, the number of values changed under it) and the inspector of the node chosen (its title
 * and reset, its entries, then a section by node under it, folded or not, with its reset). A value: its name (marked
 * when changed), its reset, its control (a checkbox, a slider for bounded numbers, arrows for an enum, fields for the
 * others), its description and place of declaration; a monitor: its value read at each refresh; a button: pressed by a
 * click. A zone with more rows than it holds has a scroll bar (wheel, thumb dragged, click on its track). The result of
 * the last action at the bottom. Driven by the raw mouse and keyboard of its window (an engine
 * window has no action of the project), drawn with the screen camera of the view current at its creation; only the
 * rows visible are made. Every change is written as text, the path of the command tweak set: the file of the changes
 * follows it. The state of the model (node chosen, folds, search, separator) is written by the store at each change.
 */
final class TweakPanel {
    static final float PADDING = 10f;
    static final float SEARCH_HEIGHT = 30f;
    static final float ZONES_TOP = PADDING + SEARCH_HEIGHT + PADDING;
    static final float STATUS_HEIGHT = 30f;
    static final float NODE_HEIGHT = 24f;
    static final float INDENT = 14f;
    static final float FOLD_WIDTH = 16f;
    static final float TITLE_HEIGHT = 30f;
    static final float SECTION_HEIGHT = 28f;
    static final float VALUE_HEIGHT = 72f;
    static final float MONITOR_HEIGHT = 46f;
    static final float BUTTON_HEIGHT = 50f;
    static final float CONTROL_TOP = 24f;
    static final float CONTROL_HEIGHT = 24f;
    static final float RESET_WIDTH = 50f;
    static final float ARROW_WIDTH = 34f;
    static final float KNOB_WIDTH = 10f;
    static final float BUTTON_WIDTH = 160f;
    static final float SEPARATOR_GRAB = 5f;
    static final float SCROLL_BAR_WIDTH = 10f;
    private static final float SCROLL_BAR_GAP = 6f;
    private static final float FIELD_GAP = 8f;
    private static final float SLIDER_FIELD_WIDTH = 90f;

    // The width of the bar of a slider in a row of this width: the rest is its field and the half knobs
    static float SliderBarWidth(float rowWidth) {
        return rowWidth - SLIDER_FIELD_WIDTH - FIELD_GAP - KNOB_WIDTH;
    }
    private static final float LABEL_SIZE = 16f;
    private static final float INFO_SIZE = 12f;
    // The values and monitors shown are read again this often (ticks), and at once after a change of the window
    private static final int REFRESH_TICKS = 10;

    private static final Color4f LABEL = new Color4f(0.8f, 0.8f, 0.85f, 1f);
    private static final Color4f DIM = new Color4f(0.5f, 0.5f, 0.56f, 1f);
    private static final Color4f CHANGED = new Color4f(1f, 0.7f, 0.25f, 1f);
    private static final Color4f ERROR = new Color4f(1f, 0.4f, 0.4f, 1f);
    private static final Color4f CONTROL = new Color4f(0.25f, 0.26f, 0.32f, 1f);
    private static final Color4f MARK = new Color4f(0.9f, 0.9f, 0.95f, 1f);
    private static final Color4f CHOSEN = new Color4f(0.2f, 0.28f, 0.42f, 1f);
    private static final Color4f SEPARATOR = new Color4f(0.2f, 0.2f, 0.25f, 1f);
    private static final Color4f SCROLL_TRACK = new Color4f(0.16f, 0.17f, 0.21f, 1f);
    private static final Color4f SCROLL_THUMB = new Color4f(0.55f, 0.62f, 0.8f, 1f);
    private static final Color4f BUTTON = new Color4f(0.3f, 0.36f, 0.52f, 1f);

    private final WindowContext context;
    private final Camera2D camera;
    private final float width;
    private final float height;
    private final TweakInspectorModel model;
    // Null: the state is not kept (release, tests)
    private final TweakWindowState store;

    private final TextField search;
    private final Text status;
    private final Text title;
    private final Text titleReset;
    private final RectangleRenderer chosenBack;
    private final RectangleRenderer separator;
    private final ScrollBar nodesBar;
    private final ScrollBar entriesBar;
    private final List<NodeLine> nodeLines = new ArrayList<>();
    private final List<EntryLine> entryLines = new ArrayList<>();
    private int builtLayout = -1;
    private float builtSplit = -1;
    private boolean chosenVisible;
    private int ticksToRefresh;
    private boolean draggingSplit;

    /**
     * @param width, height the size of the panel in virtual pixels, from (0, 0)
     * @param store where the state of the model is written at each change, null for none
     */
    TweakPanel(WindowContext context, float width, float height, TweakInspectorModel model, TweakWindowState store) {
        this.context = context;
        this.camera = Views.current().screenCamera2D();
        this.width = width;
        this.height = height;
        this.model = model;
        this.store = store;

        search = new TextField(context, PADDING, PADDING, width - 2 * PADDING, SEARCH_HEIGHT,
                EngineResources.DEFAULT_FONT, LABEL_SIZE);
        search.setHint("Search: a part of the identifier or of the description");
        if (!model.search().isEmpty())
            search.setText(model.search());

        status = text(PADDING, height - STATUS_HEIGHT + 6f, LABEL, LABEL_SIZE);
        status.setText(" ");
        title = text(0, ZONES_TOP + 4f, LABEL, LABEL_SIZE);
        titleReset = text(0, ZONES_TOP + 4f, CHANGED, LABEL_SIZE);
        titleReset.setText("reset");
        chosenBack = rectangle(0, 0, 1, NODE_HEIGHT, CHOSEN);
        separator = rectangle(0, ZONES_TOP, 2f, zonesBottom() - ZONES_TOP, SEPARATOR);
        nodesBar = new ScrollBar();
        entriesBar = new ScrollBar();

        refresh();
    }

    // ---- Geometry ----

    float zonesBottom() {
        return height - STATUS_HEIGHT;
    }

    // The x of the separator between the hierarchy and the inspector
    float splitX() {
        return Math.round(width * model.split());
    }

    float inspectorLeft() {
        return splitX() + PADDING;
    }

    // The room of the scroll bar is always kept: the rows do not move when it appears
    float inspectorRight() {
        return width - SCROLL_BAR_WIDTH - SCROLL_BAR_GAP;
    }

    // The x of the scroll bar of the hierarchy, out of the grab of the separator
    float nodesBarX() {
        return splitX() - SEPARATOR_GRAB - 1f - SCROLL_BAR_WIDTH;
    }

    // Against the right edge of the window
    float entriesBarX() {
        return width - SCROLL_BAR_WIDTH;
    }

    boolean hasNodesBar() {
        return nodesBar.isShown();
    }

    boolean hasEntriesBar() {
        return entriesBar.isShown();
    }

    float entriesTop() {
        return ZONES_TOP + TITLE_HEIGHT;
    }

    // The rows of the hierarchy a zone holds
    int visibleNodes() {
        return Math.max(1, (int) ((zonesBottom() - ZONES_TOP) / NODE_HEIGHT));
    }

    static float NodeTop(int place) {
        return ZONES_TOP + place * NODE_HEIGHT;
    }

    static float HeightOf(EntryRow row) {
        if (row.isSection())
            return SECTION_HEIGHT;
        switch (row.entry.kind()) {
            case MONITOR:
                return MONITOR_HEIGHT;
            case BUTTON:
                return BUTTON_HEIGHT;
            case VALUE:
            default:
                return VALUE_HEIGHT;
        }
    }

    // The last rows of the inspector that fill its zone: the scroll keeps them in it
    private int lastEntriesFitting() {
        List<EntryRow> rows = model.entryRows();
        float room = zonesBottom() - entriesTop();
        int count = 0;
        for (int i = rows.size() - 1; i >= 0; --i) {
            room -= HeightOf(rows.get(i));
            if (room < 0)
                break;
            ++count;
        }
        return Math.max(1, count);
    }

    // The top of the row of the hierarchy of this path, NaN when it is not shown
    float nodeTop(String path) {
        for (NodeLine line : nodeLines) {
            if (line.row.node.path().equals(path))
                return line.top;
        }
        return Float.NaN;
    }

    // The top of the row of the inspector of this entry (its identifier) or section (its path), NaN when not shown
    float entryTop(String idOrPath) {
        for (EntryLine line : entryLines) {
            String key = line.row.isSection() ? line.row.section.path() : line.row.entry.id();
            if (key.equals(idOrPath))
                return line.top;
        }
        return Float.NaN;
    }

    // The left of the row of the inspector of this entry or section, NaN when not shown
    float entryLeft(String idOrPath) {
        for (EntryLine line : entryLines) {
            String key = line.row.isSection() ? line.row.section.path() : line.row.entry.id();
            if (key.equals(idOrPath))
                return line.left;
        }
        return Float.NaN;
    }

    // The label of the row of the inspector of this entry or section, null when not shown
    String labelOf(String idOrPath) {
        for (EntryLine line : entryLines) {
            String key = line.row.isSection() ? line.row.section.path() : line.row.entry.id();
            if (key.equals(idOrPath))
                return line.label.text();
        }
        return null;
    }

    float width() {
        return width;
    }

    float height() {
        return height;
    }

    TweakInspectorModel model() {
        return model;
    }

    String status() {
        return status.text();
    }

    // ---- Update ----

    void update() {
        search.update();
        if (search.isChanged()) {
            model.setSearch(search.getText());
            stateChanged();
        }

        MouseManager mouse = context.getMouseManager();
        Vector2f cursor = camera.transformPosition(mouse.getRawVirtualPos());
        boolean pressed = mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT);
        boolean held = mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT);
        boolean inZones = cursor.y >= ZONES_TOP && cursor.y < zonesBottom();

        if (updateSeparator(cursor, pressed, held, inZones) || updateScrollBars(cursor, pressed, held))
            return;

        float scroll = mouse.getRawMouseScroll().y;
        if (scroll != 0 && inZones) {
            int delta = scroll > 0 ? -1 : 1;
            if (cursor.x < splitX())
                model.scrollNodes(delta, visibleNodes());
            else
                model.scrollEntries(delta, lastEntriesFitting());
        }

        boolean changed = false;
        if (pressed && inZones && cursor.x < splitX())
            changed = clickNode(cursor);
        else if (pressed && Inside(cursor, inspectorRight() - RESET_WIDTH, ZONES_TOP, RESET_WIDTH, TITLE_HEIGHT)
                && model.shown().changed() > 0)
            changed = resetNode(model.shown());

        if (builtLayout != model.layout())
            rebuild();
        for (int i = 0; i < entryLines.size() && !changed; ++i)
            changed = entryLines.get(i).update(cursor, pressed, held);

        if (changed || --ticksToRefresh <= 0)
            refresh();
    }

    // The separator dragged: the zones change their width. True while dragged
    private boolean updateSeparator(Vector2f cursor, boolean pressed, boolean held, boolean inZones) {
        if (pressed && inZones && Math.abs(cursor.x - splitX()) <= SEPARATOR_GRAB)
            draggingSplit = true;
        if (!draggingSplit)
            return false;
        if (!held) {
            draggingSplit = false;
            stateChanged();
            return false;
        }
        model.setSplit(cursor.x / width);
        if (builtSplit != model.split())
            rebuild();
        return true;
    }

    // The thumb of a zone dragged, or its track pressed: its rows follow. True while dragged
    private boolean updateScrollBars(Vector2f cursor, boolean pressed, boolean held) {
        if (nodesBar.update(cursor, pressed, held))
            model.scrollNodes(nodesBar.firstRow(cursor) - model.firstNode(), visibleNodes());
        else if (entriesBar.update(cursor, pressed, held))
            model.scrollEntries(entriesBar.firstRow(cursor) - model.firstEntry(), lastEntriesFitting());
        else
            return false;
        if (builtLayout != model.layout())
            rebuild();
        return true;
    }

    // A click in the hierarchy: its arrow folds or unfolds, elsewhere chooses the node
    private boolean clickNode(Vector2f cursor) {
        for (NodeLine line : nodeLines) {
            if (cursor.y < line.top || cursor.y >= line.top + NODE_HEIGHT)
                continue;
            float arrow = PADDING + line.row.depth * INDENT;
            if (line.row.hasChildren() && cursor.x >= arrow - 2f && cursor.x < arrow + FOLD_WIDTH)
                model.toggleNode(line.row.node.path());
            else
                model.choose(line.row.node.path());
            stateChanged();
            return true;
        }
        return false;
    }

    // Every value under the node back to its default, as the command tweak reset of a node
    private boolean resetNode(TweakTree.Node node) {
        int count = 0;
        for (ITweakEntry entry : model.tree().entriesUnder(node)) {
            if (entry instanceof Tweak && ((Tweak<?>) entry).isChanged()) {
                ((Tweak<?>) entry).reset();
                ++count;
            }
        }
        status.setColor(LABEL);
        status.setText(node.path() + ": " + count + (count == 1 ? " value reset" : " values reset"));
        return true;
    }

    private void stateChanged() {
        if (store != null)
            store.save(model);
    }

    // The set of the entries and the values read again: the rows made again when others are shown
    private void refresh() {
        ticksToRefresh = REFRESH_TICKS;
        model.refresh();
        model.clampScroll(visibleNodes(), lastEntriesFitting());
        if (builtLayout != model.layout() || builtSplit != model.split())
            rebuild();
        else
            sync();
    }

    // The lines made again, with their texts at once: new lines are blank until synchronized, which showed as a flicker
    // while scrolling
    private void rebuild() {
        unloadLines();
        builtLayout = model.layout();
        builtSplit = model.split();

        List<NodeRow> nodes = model.nodeRows();
        float bottom = zonesBottom();
        chosenVisible = false;
        for (int i = model.firstNode(); i < nodes.size(); ++i) {
            float top = NodeTop(i - model.firstNode());
            if (top + NODE_HEIGHT > bottom)
                break;
            NodeLine line = new NodeLine(nodes.get(i), top);
            nodeLines.add(line);
            if (line.row.node == model.shown()) {
                chosenVisible = true;
                chosenBack.setPosition(new Vector2f(0, top));
                chosenBack.setSizePix(splitX(), NODE_HEIGHT);
            }
        }

        title.setPosition(new Vector2f(inspectorLeft(), ZONES_TOP + 4f));
        titleReset.setPosition(new Vector2f(inspectorRight() - RESET_WIDTH, ZONES_TOP + 4f));
        separator.setPosition(new Vector2f(splitX() - 1f, ZONES_TOP));

        List<EntryRow> entries = model.entryRows();
        float top = entriesTop();
        for (int i = model.firstEntry(); i < entries.size(); ++i) {
            EntryRow row = entries.get(i);
            float rowHeight = HeightOf(row);
            if (top + rowHeight > bottom)
                break;
            entryLines.add(new EntryLine(row, top));
            top += rowHeight;
        }

        nodesBar.place(nodesBarX(), ZONES_TOP, model.firstNode(), nodes.size(), visibleNodes());
        entriesBar.place(entriesBarX(), entriesTop(), model.firstEntry(), entries.size(), lastEntriesFitting());
        sync();
    }

    // The texts and controls shown again from the values
    private void sync() {
        TweakTree.Node shown = model.shown();
        String titleText = fit(title, shown.isSection() ? shown.name() : shown.path(),
                inspectorRight() - inspectorLeft() - RESET_WIDTH - PADDING);
        if (!titleText.equals(title.text()))
            title.setText(titleText);
        title.setColor(shown.changed() > 0 ? CHANGED : LABEL);
        for (NodeLine line : nodeLines)
            line.sync();
        for (EntryLine line : entryLines)
            line.sync();
    }

    // Writes a value as the command does; the result (or the reason of a refusal) in the status line
    private boolean write(Tweak<?> tweak, String text) {
        try {
            tweak.setText(text);
            status.setColor(LABEL);
            status.setText(tweak.id() + " = " + tweak.text());
            return true;
        } catch (IllegalArgumentException | IllegalStateException e) {
            status.setColor(ERROR);
            status.setText(tweak.id() + ": " + e.getMessage());
            return false;
        }
    }

    private boolean press(TweakButton button) {
        if (button.press()) {
            status.setColor(LABEL);
            status.setText(button.id() + " pressed");
        } else {
            status.setColor(ERROR);
            status.setText(button.lastFailure() == null ? button.id() + ": its group is closed"
                    : button.id() + " failed: " + button.lastFailure());
        }
        return true;
    }

    // ---- Display ----

    void display() {
        search.display();
        if (chosenVisible)
            chosenBack.display();
        for (NodeLine line : nodeLines)
            line.display();
        nodesBar.display();
        separator.display();
        title.display();
        if (model.shown().changed() > 0)
            titleReset.display();
        for (EntryLine line : entryLines)
            line.display();
        entriesBar.display();
        status.display();
    }

    void unload() {
        unloadLines();
        search.unload();
        status.unload();
        title.unload();
        titleReset.unload();
        chosenBack.unload();
        separator.unload();
        nodesBar.unload();
        entriesBar.unload();
    }

    private void unloadLines() {
        for (NodeLine line : nodeLines)
            line.unload();
        nodeLines.clear();
        for (EntryLine line : entryLines)
            line.unload();
        entryLines.clear();
    }

    private Text text(float x, float y, Color4f color, float size) {
        Text text = new Text();
        text.setReferenceCamera(camera);
        text.setFont(EngineResources.DEFAULT_FONT)
                .setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setColor(color)
                .setPosition(new Vector2f(x, y));
        return text;
    }

    private RectangleRenderer rectangle(float x, float y, float w, float h, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setReferenceCamera(camera);
        rectangle.setColorMode(color);
        rectangle.setPosition(new Vector2f(x, y));
        rectangle.setSizePix(w, h);
        return rectangle;
    }

    // The text cut with ".." to fit the width with the font of the given text
    private static String fit(Text with, String text, float maxWidth) {
        if (maxWidth <= 0 || with.measureWidth(text) <= maxWidth)
            return text;
        for (int length = text.length() - 1; length > 0; --length) {
            String cut = text.substring(0, length) + "..";
            if (with.measureWidth(cut) <= maxWidth)
                return cut;
        }
        return "..";
    }

    private static boolean Inside(Vector2f point, float x, float y, float w, float h) {
        return point.x >= x && point.x <= x + w && point.y >= y && point.y <= y + h;
    }

    // ---- Scroll bars ----

    // The scroll bar of a zone, from its top to the bottom of the zones: only when some of its rows are hidden
    private final class ScrollBar {
        final RectangleRenderer track = rectangle(0, 0, SCROLL_BAR_WIDTH, 1, SCROLL_TRACK);
        final RectangleRenderer thumb = rectangle(0, 0, SCROLL_BAR_WIDTH, 1, SCROLL_THUMB);
        float left;
        float top;
        int rows;
        int visibleRows;
        float thumbTop;
        boolean dragging;
        // Where the thumb is held, from its top
        float grab;

        void place(float left, float top, int first, int rows, int visibleRows) {
            this.left = left;
            this.top = top;
            this.rows = rows;
            this.visibleRows = visibleRows;
            thumbTop = TweakPanelModel.ThumbTop(trackHeight(), first, rows, visibleRows);
            track.setPosition(new Vector2f(left, top));
            track.setSizePix(SCROLL_BAR_WIDTH, trackHeight());
            thumb.setPosition(new Vector2f(left, top + thumbTop));
            thumb.setSizePix(SCROLL_BAR_WIDTH, thumbHeight());
        }

        boolean isShown() {
            return rows > visibleRows;
        }

        float trackHeight() {
            return zonesBottom() - top;
        }

        float thumbHeight() {
            return TweakPanelModel.ThumbHeight(trackHeight(), rows, visibleRows);
        }

        // Pressed on the thumb: held there; elsewhere on the track: the thumb comes under the cursor. True while dragged
        boolean update(Vector2f cursor, boolean pressed, boolean held) {
            if (pressed && isShown() && Inside(cursor, left, top, SCROLL_BAR_WIDTH, trackHeight())) {
                dragging = true;
                float place = cursor.y - top - thumbTop;
                grab = place >= 0 && place <= thumbHeight() ? place : thumbHeight() / 2f;
            }
            dragging &= held && isShown();
            return dragging;
        }

        // The first row shown with the thumb held by the cursor
        int firstRow(Vector2f cursor) {
            return TweakPanelModel.FirstRowAt(trackHeight(), cursor.y - top - grab, rows, visibleRows);
        }

        void display() {
            if (!isShown())
                return;
            track.display();
            thumb.display();
        }

        void unload() {
            track.unload();
            thumb.unload();
        }
    }

    // ---- Rows ----

    // A node of the hierarchy: its fold arrow, its name, the number of values changed under it
    private final class NodeLine {
        final NodeRow row;
        final float top;
        final Text arrow;
        final Text name;
        final Text count;
        int shownCount = -1;

        NodeLine(NodeRow row, float top) {
            this.row = row;
            this.top = top;
            float left = PADDING + row.depth * INDENT;
            arrow = text(left, top + 3f, DIM, LABEL_SIZE);
            arrow.setText(row.hasChildren() ? (row.unfolded ? "v" : ">") : " ");
            name = text(left + FOLD_WIDTH, top + 3f, row.node.isSection() ? MARK : LABEL, LABEL_SIZE);
            name.setText(fit(name, row.node.name(), countRight() - left - FOLD_WIDTH - 30f));
            count = text(countRight(), top + 3f, CHANGED, LABEL_SIZE);
            count.setReference(EDirection.RightUp);
            count.setPosition(new Vector2f(countRight(), top + 3f));
            count.setText(" ");
        }

        private float countRight() {
            return nodesBarX() - 4f;
        }

        void sync() {
            int changed = row.node.changed();
            if (changed != shownCount) {
                shownCount = changed;
                count.setText(changed > 0 ? Integer.toString(changed) : " ");
            }
        }

        void display() {
            arrow.display();
            name.display();
            if (shownCount > 0)
                count.display();
        }

        void unload() {
            arrow.unload();
            name.unload();
            count.unload();
        }
    }

    // A row of the inspector: the header of a section, a value with its control, a monitor or a button
    private final class EntryLine {
        final EntryRow row;
        final float top;
        final float left;
        final float rowWidth;
        final Text label;
        final Text reset;
        // Description and place of the declaration, in small
        Text info;
        String shownLabel = "";
        boolean changed;

        // A value: its control. Checkbox: box and mark; slider: bar and knob; choice: the two arrows; button: its box
        Tweak<?> tweak;
        EControl control;
        float controlTop;
        RectangleRenderer back;
        RectangleRenderer front;
        RectangleRenderer back2;
        Text leftArrow;
        Text rightArrow;
        boolean dragging;
        TextField[] fields;

        EntryLine(EntryRow row, float top) {
            this.row = row;
            this.top = top;
            this.left = inspectorLeft() + Math.max(0, row.depth - (row.isSection() ? 1 : 0)) * INDENT;
            this.rowWidth = inspectorRight() - left;

            label = text(left, top + 3f, LABEL, LABEL_SIZE);
            reset = text(inspectorRight() - RESET_WIDTH, top + 3f, CHANGED, LABEL_SIZE);
            reset.setText("reset");
            if (row.isSection())
                return;

            ITweakEntry entry = row.entry;
            String details = entry.description();
            if (entry.site() != null)
                details = details.isEmpty() ? entry.site() : details + "  -  " + entry.site();
            if (!details.isEmpty()) {
                float infoTop = top + HeightOf(row) - INFO_SIZE - 8f;
                info = text(left, infoTop, DIM, INFO_SIZE);
                info.setText(fit(info, details, rowWidth));
            }

            if (entry instanceof TweakButton) {
                back = rectangle(left, top + 4f, BUTTON_WIDTH, CONTROL_HEIGHT, BUTTON);
                label.setPosition(new Vector2f(left + 8f, top + 6f));
                label.setText(fit(label, entry.name(), BUTTON_WIDTH - 16f));
                return;
            }
            if (!(entry instanceof Tweak))
                return;

            tweak = (Tweak<?>) entry;
            control = TweakPanelModel.ControlOf(tweak);
            controlTop = top + CONTROL_TOP;
            switch (control) {
                case CHECKBOX:
                    back = rectangle(left, controlTop, CONTROL_HEIGHT, CONTROL_HEIGHT, CONTROL);
                    front = rectangle(left + 5f, controlTop + 5f, CONTROL_HEIGHT - 10f, CONTROL_HEIGHT - 10f, MARK);
                    break;
                case SLIDER:
                    back = rectangle(left, controlTop + CONTROL_HEIGHT / 2f - 3f, barWidth(), 6f, CONTROL);
                    front = rectangle(left, controlTop, KNOB_WIDTH, CONTROL_HEIGHT, MARK);
                    // The value can also be typed, next to the bar
                    fields = new TextField[]{ new TextField(context, left + barWidth() + FIELD_GAP + KNOB_WIDTH,
                            controlTop, SLIDER_FIELD_WIDTH, CONTROL_HEIGHT, EngineResources.DEFAULT_FONT, LABEL_SIZE) };
                    break;
                case CHOICE:
                    back = rectangle(left, controlTop, ARROW_WIDTH, CONTROL_HEIGHT, CONTROL);
                    back2 = rectangle(arrowRightX(), controlTop, ARROW_WIDTH, CONTROL_HEIGHT, CONTROL);
                    leftArrow = text(left + 12f, controlTop + 2f, MARK, LABEL_SIZE);
                    leftArrow.setText("<");
                    rightArrow = text(arrowRightX() + 12f, controlTop + 2f, MARK, LABEL_SIZE);
                    rightArrow.setText(">");
                    break;
                case FIELDS:
                default:
                    int count = TweakPanelModel.FieldCount(tweak);
                    float fieldWidth = (rowWidth - (count - 1) * FIELD_GAP) / count;
                    fields = new TextField[count];
                    for (int i = 0; i < count; ++i) {
                        fields[i] = new TextField(context, left + i * (fieldWidth + FIELD_GAP), controlTop,
                                fieldWidth, CONTROL_HEIGHT, EngineResources.DEFAULT_FONT, LABEL_SIZE);
                    }
                    break;
            }
        }

        // The bar of a slider leaves room for its field and the half knob at each end
        float barWidth() {
            return SliderBarWidth(rowWidth);
        }

        // The fields submitted by Enter: the value they hold as the text of the tweak, written
        private boolean submitFields() {
            boolean submitted = false;
            for (TextField field : fields) {
                field.update();
                submitted |= field.isSubmitted();
            }
            if (!submitted)
                return false;
            String[] texts = new String[fields.length];
            for (int i = 0; i < fields.length; ++i)
                texts[i] = fields[i].getText();
            // Refused: the fields keep what was typed, to be corrected
            return write(tweak, tweak.type() == ETweakType.STRING ? texts[0] : TweakPanelModel.JoinFields(texts));
        }

        float arrowRightX() {
            return left + rowWidth - ARROW_WIDTH;
        }

        // True when the row changed a value, the folds or pressed a button
        boolean update(Vector2f cursor, boolean pressed, boolean held) {
            if (row.isSection())
                return updateSection(cursor, pressed);
            if (row.entry instanceof TweakButton)
                return pressed && Inside(cursor, left, top + 4f, BUTTON_WIDTH, CONTROL_HEIGHT)
                        && press((TweakButton) row.entry);
            if (tweak == null)
                return false;

            if (pressed && changed && Inside(cursor, inspectorRight() - RESET_WIDTH, top, RESET_WIDTH, CONTROL_TOP)) {
                tweak.reset();
                status.setColor(LABEL);
                status.setText(tweak.id() + " = " + tweak.text() + " (default)");
                return true;
            }

            switch (control) {
                case CHECKBOX:
                    if (pressed && Inside(cursor, left, controlTop, CONTROL_HEIGHT, CONTROL_HEIGHT))
                        return write(tweak, Boolean.toString(!((BoolTweak) tweak).get()));
                    return false;
                case SLIDER:
                    boolean typed = submitFields();
                    if (pressed && Inside(cursor, left - KNOB_WIDTH, controlTop, barWidth() + 2 * KNOB_WIDTH,
                            CONTROL_HEIGHT))
                        dragging = true;
                    else if (!held)
                        dragging = false;
                    if (!dragging)
                        return typed;
                    String value = TweakPanelModel.SliderText(tweak, (cursor.x - left) / barWidth());
                    return (!value.equals(tweak.text()) && write(tweak, value)) || typed;
                case CHOICE:
                    if (pressed && Inside(cursor, left, controlTop, ARROW_WIDTH, CONTROL_HEIGHT))
                        return write(tweak, TweakPanelModel.NextChoice(tweak, -1));
                    if (pressed && Inside(cursor, arrowRightX(), controlTop, ARROW_WIDTH, CONTROL_HEIGHT))
                        return write(tweak, TweakPanelModel.NextChoice(tweak, 1));
                    return false;
                case FIELDS:
                default:
                    return submitFields();
            }
        }

        // The header: its reset, else a click folds or unfolds the section
        private boolean updateSection(Vector2f cursor, boolean pressed) {
            if (!pressed || !Inside(cursor, left, top, rowWidth, SECTION_HEIGHT))
                return false;
            if (row.section.changed() > 0 && cursor.x >= inspectorRight() - RESET_WIDTH)
                return resetNode(row.section);
            model.toggleSection(row.section.path());
            stateChanged();
            return true;
        }

        // The value shown again: label, mark, knob, fields not being edited, monitor read
        void sync() {
            String text;
            if (row.isSection()) {
                changed = row.section.changed() > 0;
                text = (row.folded ? "> " : "v ") + row.section.name();
            } else if (row.entry instanceof TweakMonitor) {
                text = row.entry.name() + "  ->  " + ((TweakMonitor) row.entry).text();
            } else if (tweak != null) {
                changed = tweak.isChanged();
                text = row.entry.name() + " = " + tweak.text();
            } else {
                return;
            }
            if (!text.equals(shownLabel)) {
                shownLabel = text;
                label.setText(fit(label, text, rowWidth - RESET_WIDTH - PADDING));
            }
            label.setColor(changed ? CHANGED : row.isSection() ? MARK : LABEL);

            if (control == EControl.SLIDER) {
                float x = left + TweakPanelModel.SliderFraction(tweak) * barWidth() - KNOB_WIDTH / 2f;
                front.setPosition(new Vector2f(x, controlTop));
            }
            if (fields != null && !anyFocused()) {
                String[] texts = TweakPanelModel.FieldTexts(tweak);
                for (int i = 0; i < fields.length; ++i) {
                    if (!fields[i].getText().equals(texts[i]))
                        fields[i].setText(texts[i]);
                }
            }
        }

        private boolean anyFocused() {
            for (TextField field : fields) {
                if (field.hasFocus())
                    return true;
            }
            return false;
        }

        boolean isOn() {
            return control == EControl.CHECKBOX && ((BoolTweak) tweak).get();
        }

        void display() {
            if (back != null)
                back.display();
            if (back2 != null)
                back2.display();
            if (control == EControl.SLIDER || isOn())
                front.display();
            label.display();
            if (changed)
                reset.display();
            if (info != null)
                info.display();
            if (leftArrow != null) {
                leftArrow.display();
                rightArrow.display();
            }
            if (fields != null) {
                for (TextField field : fields)
                    field.display();
            }
        }

        void unload() {
            label.unload();
            reset.unload();
            if (info != null)
                info.unload();
            if (back != null)
                back.unload();
            if (front != null)
                front.unload();
            if (back2 != null)
                back2.unload();
            if (leftArrow != null) {
                leftArrow.unload();
                rightArrow.unload();
            }
            if (fields != null) {
                for (TextField field : fields)
                    field.unload();
            }
        }
    }
}
