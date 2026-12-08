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
import io.github.mightycode.mightylib.tweaks.TweakPanelModel.EControl;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT;

/*
 * The content of the debug window of the tweaks: a filter at the top, one row by tweak (its identifier and value, a
 * reset button when changed, its control below: a checkbox, a slider for bounded numbers, arrows for an enum, fields
 * for the others), the result of the last change at the bottom. Driven by the raw mouse and keyboard of its window
 * (an engine window has no action of the project), drawn with the screen camera of the view current at its creation.
 * Every change is written as text, the path of the command tweak set: the file of the changes follows it.
 */
final class TweakPanel {
    static final float PADDING = 10f;
    static final float FILTER_HEIGHT = 30f;
    static final float ROWS_TOP = PADDING + FILTER_HEIGHT + PADDING;
    static final float ROW_HEIGHT = 58f;
    static final float CONTROL_TOP = 26f;
    static final float CONTROL_HEIGHT = 24f;
    static final float STATUS_HEIGHT = 30f;
    static final float RESET_WIDTH = 50f;
    static final float ARROW_WIDTH = 34f;
    static final float KNOB_WIDTH = 10f;
    private static final float FIELD_GAP = 8f;
    private static final float LABEL_SIZE = 16f;
    // The values shown are read again this often (ticks), and at once after a change of the window
    private static final int REFRESH_TICKS = 10;

    private static final Color4f LABEL = new Color4f(0.8f, 0.8f, 0.85f, 1f);
    private static final Color4f CHANGED = new Color4f(1f, 0.7f, 0.25f, 1f);
    private static final Color4f ERROR = new Color4f(1f, 0.4f, 0.4f, 1f);
    private static final Color4f CONTROL = new Color4f(0.25f, 0.26f, 0.32f, 1f);
    private static final Color4f MARK = new Color4f(0.9f, 0.9f, 0.95f, 1f);

    private final WindowContext context;
    private final Camera2D camera;
    private final float width;
    private final float height;
    private final Supplier<List<Tweak<?>>> source;
    private final TweakPanelModel model = new TweakPanelModel();

    private final TextField filter;
    private final Text status;
    private final List<Row> rows = new ArrayList<>();
    private int ticksToRefresh;

    /**
     * @param width, height the size of the panel in virtual pixels, from (0, 0)
     * @param source the tweaks the panel can show, read at each refresh
     */
    TweakPanel(WindowContext context, float width, float height, Supplier<List<Tweak<?>>> source) {
        this.context = context;
        this.camera = Views.current().screenCamera2D();
        this.width = width;
        this.height = height;
        this.source = source;

        filter = new TextField(context, PADDING, PADDING, width - 2 * PADDING, FILTER_HEIGHT,
                EngineResources.DEFAULT_FONT, LABEL_SIZE);
        filter.setHint("Filter: a part of the identifier or of the description");

        status = text(PADDING, height - STATUS_HEIGHT + 6f, LABEL);
        status.setText(" ");

        refresh();
    }

    int visibleRows() {
        return Math.max(1, (int) ((height - ROWS_TOP - STATUS_HEIGHT) / ROW_HEIGHT));
    }

    // The top of the row shown at this place (0 = first shown)
    static float RowTop(int place) {
        return ROWS_TOP + place * ROW_HEIGHT;
    }

    TweakPanelModel model() {
        return model;
    }

    String status() {
        return status.text();
    }

    void update() {
        filter.update();
        if (filter.isChanged()) {
            model.setFilter(filter.getText());
            refresh();
        }

        MouseManager mouse = context.getMouseManager();
        Vector2f cursor = camera.transformPosition(mouse.getRawVirtualPos());
        boolean pressed = mouse.rawButtonPressed(GLFW_MOUSE_BUTTON_LEFT);
        boolean held = mouse.getRawButton(GLFW_MOUSE_BUTTON_LEFT);

        float scroll = mouse.getRawMouseScroll().y;
        if (scroll != 0 && cursor.y >= ROWS_TOP && model.scroll(scroll > 0 ? -1 : 1, visibleRows()))
            rebuild();

        boolean edited = false;
        for (Row row : rows)
            edited |= row.update(cursor, pressed, held);

        if (edited || --ticksToRefresh <= 0)
            refresh();
    }

    // The tweaks read again: the rows built again when others are shown, their values shown again
    private void refresh() {
        ticksToRefresh = REFRESH_TICKS;
        if (model.refresh(source.get(), visibleRows()))
            rebuild();
        for (Row row : rows)
            row.sync();
    }

    private void rebuild() {
        for (Row row : rows)
            row.unload();
        rows.clear();

        List<Tweak<?>> shown = model.rows();
        int end = Math.min(shown.size(), model.first() + visibleRows());
        for (int i = model.first(); i < end; ++i)
            rows.add(new Row(shown.get(i), RowTop(i - model.first())));
        for (Row row : rows)
            row.sync();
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

    void display() {
        filter.display();
        for (Row row : rows)
            row.display();
        status.display();
    }

    void unload() {
        for (Row row : rows)
            row.unload();
        rows.clear();
        filter.unload();
        status.unload();
    }

    private Text text(float x, float y, Color4f color) {
        Text text = new Text();
        text.setReferenceCamera(camera);
        text.setFont(EngineResources.DEFAULT_FONT)
                .setFontSize(LABEL_SIZE)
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

    private static boolean Inside(Vector2f point, float x, float y, float w, float h) {
        return point.x >= x && point.x <= x + w && point.y >= y && point.y <= y + h;
    }

    // One tweak: its label, its reset button and its control
    private final class Row {
        final Tweak<?> tweak;
        final EControl control;
        final float top;
        final float controlTop;
        final float controlWidth;

        final Text label;
        final Text reset;
        String shownLabel = "";
        boolean changed;

        // Checkbox: box and mark; slider: bar and knob; choice: the two arrows
        RectangleRenderer back;
        RectangleRenderer front;
        RectangleRenderer back2;
        Text leftArrow;
        Text rightArrow;
        boolean dragging;
        TextField[] fields;

        Row(Tweak<?> tweak, float top) {
            this.tweak = tweak;
            this.control = TweakPanelModel.ControlOf(tweak);
            this.top = top;
            this.controlTop = top + CONTROL_TOP;
            this.controlWidth = width - 2 * PADDING;

            label = text(PADDING, top + 2f, LABEL);
            reset = text(width - PADDING - RESET_WIDTH, top + 2f, CHANGED);
            reset.setText("reset");

            switch (control) {
                case CHECKBOX:
                    back = rectangle(PADDING, controlTop, CONTROL_HEIGHT, CONTROL_HEIGHT, CONTROL);
                    front = rectangle(PADDING + 5f, controlTop + 5f, CONTROL_HEIGHT - 10f, CONTROL_HEIGHT - 10f,
                            MARK);
                    break;
                case SLIDER:
                    back = rectangle(PADDING, controlTop + CONTROL_HEIGHT / 2f - 3f, controlWidth, 6f, CONTROL);
                    front = rectangle(PADDING, controlTop, KNOB_WIDTH, CONTROL_HEIGHT, MARK);
                    break;
                case CHOICE:
                    back = rectangle(PADDING, controlTop, ARROW_WIDTH, CONTROL_HEIGHT, CONTROL);
                    back2 = rectangle(PADDING + controlWidth - ARROW_WIDTH, controlTop, ARROW_WIDTH, CONTROL_HEIGHT,
                            CONTROL);
                    leftArrow = text(PADDING + 12f, controlTop + 2f, MARK);
                    leftArrow.setText("<");
                    rightArrow = text(arrowRightX() + 12f, controlTop + 2f, MARK);
                    rightArrow.setText(">");
                    break;
                case FIELDS:
                default:
                    int count = TweakPanelModel.FieldCount(tweak);
                    float fieldWidth = (controlWidth - (count - 1) * FIELD_GAP) / count;
                    fields = new TextField[count];
                    for (int i = 0; i < count; ++i) {
                        fields[i] = new TextField(context, PADDING + i * (fieldWidth + FIELD_GAP), controlTop,
                                fieldWidth, CONTROL_HEIGHT, EngineResources.DEFAULT_FONT, LABEL_SIZE);
                    }
                    break;
            }
        }

        float arrowRightX() {
            return PADDING + controlWidth - ARROW_WIDTH;
        }

        // True when the value was changed by the row
        boolean update(Vector2f cursor, boolean pressed, boolean held) {
            if (pressed && changed && Inside(cursor, width - PADDING - RESET_WIDTH, top, RESET_WIDTH, CONTROL_TOP)) {
                tweak.reset();
                status.setColor(LABEL);
                status.setText(tweak.id() + " = " + tweak.text() + " (default)");
                return true;
            }

            switch (control) {
                case CHECKBOX:
                    if (pressed && Inside(cursor, PADDING, controlTop, CONTROL_HEIGHT, CONTROL_HEIGHT))
                        return write(tweak, Boolean.toString(!((BoolTweak) tweak).get()));
                    return false;
                case SLIDER:
                    if (pressed && Inside(cursor, PADDING - KNOB_WIDTH, controlTop, controlWidth + 2 * KNOB_WIDTH,
                            CONTROL_HEIGHT))
                        dragging = true;
                    else if (!held)
                        dragging = false;
                    if (!dragging)
                        return false;
                    String value = TweakPanelModel.SliderText(tweak, (cursor.x - PADDING) / controlWidth);
                    return !value.equals(tweak.text()) && write(tweak, value);
                case CHOICE:
                    if (pressed && Inside(cursor, PADDING, controlTop, ARROW_WIDTH, CONTROL_HEIGHT))
                        return write(tweak, TweakPanelModel.NextChoice(tweak, -1));
                    if (pressed && Inside(cursor, arrowRightX(), controlTop, ARROW_WIDTH, CONTROL_HEIGHT))
                        return write(tweak, TweakPanelModel.NextChoice(tweak, 1));
                    return false;
                case FIELDS:
                default:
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
                    return write(tweak, tweak.type() == ETweakType.STRING ? texts[0]
                            : TweakPanelModel.JoinFields(texts));
            }
        }

        // The value shown again: label, mark, knob, fields not being edited
        void sync() {
            changed = tweak.isChanged();
            String text = tweak.id() + " = " + tweak.text();
            if (!text.equals(shownLabel)) {
                shownLabel = text;
                label.setText(text);
            }
            label.setColor(changed ? CHANGED : LABEL);

            if (control == EControl.SLIDER) {
                float x = PADDING + TweakPanelModel.SliderFraction(tweak) * controlWidth - KNOB_WIDTH / 2f;
                front.setPosition(new Vector2f(x, controlTop));
            } else if (fields != null && !anyFocused()) {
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
            label.display();
            if (changed)
                reset.display();

            if (back != null)
                back.display();
            if (back2 != null)
                back2.display();
            if (control == EControl.SLIDER || isOn())
                front.display();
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
