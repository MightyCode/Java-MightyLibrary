package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.IOptionBlock;
import io.github.mightycode.mightylib.scenes.screen.IOptionRow;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;
import org.joml.Vector2f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * A screen of options written by a game over the public classes of the engine alone, for another layout than the one of
 * OptionsScreen: every option in a single list, a heading by page, the description beside it. It shows those of the
 * engine and of any plugin too, and the inputs of the actions by the block of their type. For a virtual screen of
 * 1280 x 720.
 */
public final class GreenhouseOptionsScreen extends Screen {
    public static final Identifier IDENTIFIER = Identifier.of("greenhouse", "options");

    private static final float LEFT = 40, TOP = 80, WIDTH = 760, HEIGHT = 528, ROW = 44, WIDGET_HEIGHT = 36,
            ROW_WIDTH = WIDTH - 12;
    private static final float WIDGET = LEFT + 340, WIDGET_WIDTH = 392, SLIDER_WIDTH = 280, SIDE = 840, SIDE_WIDTH = 400;
    private static final Color4f FAINT = new Color4f(0.25f, 0.33f, 0.28f, 1f);

    // From top to bottom, the headings of the pages apart; among them, those of the options that have a widget
    private final List<Line> lines = new ArrayList<>();
    private final List<Row<?>> rows = new ArrayList<>();
    // The options shown, by page, and the block of those that have one
    private final Map<String, List<Option<?>>> pages = new LinkedHashMap<>();
    private final Map<Option<?>, IOptionBlock> blockOf = new HashMap<>();
    private final Vector4f bounds = new Vector4f();
    private final List<Text> texts = new ArrayList<>();
    private EngineOptions options;
    private OptionDraft draft;
    private OptionWidgetLook widgets;
    private ScrollArea area;
    private Button apply, defaults, back;
    private Text description, waiting;
    // The values shown
    private int shownOptions, shownDraft;
    private boolean leaving;

    private GreenhouseLook look;
    private ButtonStyle widgetStyle, headingStyle;
    private SliderStyle sliderStyle;
    private ColorDrawable ground, highlight, cell, checked, unchecked;

    public GreenhouseOptionsScreen() { setHidesBelow(true); }

    // ---- Options ----

    @Override
    protected void launch() {
        options = engine().options();
        draft = options.draft();
        makeLook();
        area = group().scrollArea().setBounds(LEFT, TOP, WIDTH, HEIGHT).setBar(8, FAINT, GreenhouseLook.DIMMED);
        for (String page : options.pages()) {
            List<Option<?>> shown = new ArrayList<>(options.page(page));
            shown.removeIf(Option::isHidden);
            pages.put(page, shown);
            blockOf.putAll(widgets.blocks(shown, draft));
        }
        makeRows();
        makeButtons();
        show();
    }

    private void makeRows() {
        float top = 0;
        Set<IOptionBlock> made = new HashSet<>();
        for (Map.Entry<String, List<Option<?>>> page : pages.entrySet()) {
            if (page.getValue().isEmpty())
                continue;

            top = heading(page.getKey(), top);
            String heading = "";
            for (Option<?> option : page.getValue()) {
                IOptionBlock block = blockOf.get(option);
                // Its rows, with their own headings, where the first of its options is
                if (block != null) {
                    if (made.add(block)) {
                        for (IOptionRow row : block.createRows())
                            top = line(row, top);
                        // The next row may be under another heading of the block: its own is written again
                        if (!option.heading().isEmpty())
                            heading = null;
                    }
                    continue;
                }
                if (!option.heading().equals(heading))
                    top = line(widgets.heading(option.heading()), top);
                heading = option.heading();
                Row<?> row = new Row<>(option);
                rows.add(row);
                top = line(row, top);
            }
        }
    }

    private float line(IOptionRow row, float top) {
        Line line = new Line(row);
        lines.add(line);
        line.height = row.height(ROW_WIDTH);
        // The first element places the whole row
        for (GUI element : row.elements())
            area.add(element, top, line.height, element == row.elements().get(0) ? line::placeAt : moved -> { });
        return top + line.height;
    }

    private void clearRows() {
        area.clear();
        lines.forEach(line -> line.row.unload());
        lines.clear();
        rows.clear();
    }

    private Collection<IOptionBlock> blocks() { return new LinkedHashSet<>(blockOf.values()); }

    private String wordsOfBlocks() {
        for (IOptionBlock block : blocks()) {
            if (!block.description().isEmpty())
                return block.description();
        }
        return "";
    }

    private void show() {
        shownOptions = options.version();
        shownDraft = draft.version();
        rows.forEach(Row::show);
        blocks().forEach(IOptionBlock::show);
        apply.setEnabled(!draft.isEmpty());
        waiting.setText(draft.isEmpty() ? "" : "Waiting for Apply: " + labels(draft.options()));
    }

    @Override
    protected void update() {
        GUI activated = group().activated();
        if (leaving || activated == back)
            leave();
        else if (activated == apply)
            apply();
        else if (activated == defaults)
            stack().open(MenuSounds.On(new MenuScreen().setMessage("Set every option to its default?").add("Cancel")
                    .add("Defaults", this::chooseDefaults)));
        leaving = false;
        boolean others = false;
        for (IOptionBlock block : blocks())
            others |= block.update(GameTime.RealDeltaTime());
        if (others)
            showOtherRows();
        // By a widget, a question, a command or the end of a confirmation
        if (shownOptions != options.version() || shownDraft != draft.version())
            show();
    }

    private void apply() {
        draft.apply();
        if (!options.unconfirmed().isEmpty())
            stack().open(MenuSounds.On(new ConfirmOptionsScreen()));
    }

    // Read by update: once, even with a click on the button at the same tick
    @Override
    protected void back() { leaving = true; }

    private void leave() {
        if (draft.isEmpty())
            close();
        else
            stack().open(MenuSounds.On(new MenuScreen().setMessage("Apply the changes?").add("Apply", this::apply)
                    .add("Discard", this::close).add("Stay")));
    }

    private void chooseDefaults() {
        List<Option<?>> withWidget = new ArrayList<>();
        rows.forEach(row -> withWidget.add(row.option));
        draft.chooseDefaults(withWidget);
        blocks().forEach(IOptionBlock::setDefaults);
    }

    private Line lineOf(GUI element) {
        for (Line line : lines) {
            if (line.row.elements().contains(element))
                return line;
        }
        return null;
    }

    // A block has other rows: all of them again, at the same place, what was selected still is
    private void showOtherRows() {
        GUI selected = group().selected();
        Line before = lineOf(selected);
        Object key = before == null ? null : before.row.key();
        int column = before == null ? 0 : before.row.elements().indexOf(selected);
        int first = area.first();
        clearRows();
        makeRows();
        // Tab goes to them after the rows
        for (Button button : new Button[]{defaults, apply, back}) {
            group().remove(button);
            group().add(button);
        }
        show();
        area.setFirst(first);
        if (before == null)
            group().select(selected);
        else if (key != null)
            selectAgain(key, column);
    }

    private void selectAgain(Object key, int column) {
        for (Line line : lines) {
            if (!key.equals(line.row.key()))
                continue;
            for (int i = Math.min(column, line.row.elements().size() - 1); i >= 0; --i) {
                if (group().select(line.row.elements().get(i)))
                    return;
            }
        }
    }

    /** A row at its place of the area: that of an option, or one of a block. */
    private static final class Line {
        final IOptionRow row;
        float top, height;

        Line(IOptionRow row) { this.row = row; }

        void placeAt(float screenTop) {
            top = screenTop;
            row.place(LEFT, top, ROW_WIDTH, height);
        }
    }

    private final class Row<T> implements IOptionRow {
        final Option<T> option;
        final IOptionWidget<T> widget;
        final Text label, value;

        Row(Option<T> option) {
            this.option = option;
            widget = widgets.widget(option, chosen -> {
                // Refused, or brought back to the value it had: the widget still shows the other one
                if (!draft.choose(option, chosen))
                    show();
            });
            label = text(0, 0, GreenhouseLook.SMALL).setText(option.label());
            value = widget.showsText() ? null : text(0, 0, GreenhouseLook.SMALL);
        }

        void show() {
            T chosen = draft.get(option);
            boolean enabled = option.isEnabled(draft);
            widget.show(chosen, draft);
            widget.element().setEnabled(enabled && !widget.isReadOnly());
            label.setColor(enabled ? ColorList.White() : FAINT);
            if (value != null)
                value.setText(option.text(chosen));
        }

        @Override
        public List<GUI> elements() { return List.of(widget.element()); }

        @Override
        public float height(float width) { return ROW; }

        @Override
        public void place(float x, float y, float width, float height) {
            widget.place(WIDGET, y + (ROW - WIDGET_HEIGHT) / 2, value == null ? WIDGET_WIDTH : SLIDER_WIDTH,
                    WIDGET_HEIGHT);
            // What display highlights: the mouse selects the row from its label
            widget.element().setHoverArea(x, y, width, height);
            label.setPosition(new Vector2f(x + 12, y + 14));
            if (value != null)
                value.setPosition(new Vector2f(WIDGET + SLIDER_WIDTH + 16, y + 14));
        }

        @Override
        public void display() {
            label.display();
            if (value != null)
                value.display();
        }

        @Override
        public String description(GUI element) { return option.description(); }

        @Override
        public Object key() { return option; }

        @Override
        public void unload() {
            widget.unload();
            label.unload();
            if (value != null)
                value.unload();
        }
    }

    // ---- Look ----

    private void makeLook() {
        look = new GreenhouseLook();
        ground = new ColorDrawable(new Color4f(0.11f, 0.16f, 0.13f, 1f));
        highlight = new ColorDrawable(new Color4f(0.2f, 0.32f, 0.25f, 1f));
        cell = new ColorDrawable(new Color4f(0.3f, 0.48f, 0.37f, 1f));
        checked = new ColorDrawable(new Color4f(0.45f, 0.85f, 0.5f, 1f));
        unchecked = new ColorDrawable(FAINT);
        // The row shows which one is selected
        widgetStyle = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, ColorList.White())
                .setTextColor(EGUIState.HOVERED, null).setTextColor(EGUIState.PRESSED, null)
                .setTextColor(EGUIState.DISABLED, FAINT).setIconSize(20, 20);
        headingStyle = ButtonStyle.textOnly().setTextColor(EGUIState.DISABLED, GreenhouseLook.DIMMED)
                .setTextAlign(ETextAlignment.Left);
        sliderStyle = new SliderStyle().setBar(new ColorDrawable(FAINT)).setFill(new ColorDrawable(FAINT))
                .setHandle(new ColorDrawable(ColorList.White()).setColor(EGUIState.DISABLED, FAINT));
        widgets = new OptionWidgetLook(context(), widgetStyle, sliderStyle, checked, unchecked)
                .setFont(EngineResources.PIXEL_FONT).setFontSize(GreenhouseLook.SMALL);
        text(LEFT, 24, GreenhouseLook.LARGE).setText("Options");
        description = text(SIDE, TOP + 12, GreenhouseLook.SMALL).setMaxWidth(SIDE_WIDTH);
        waiting = text(SIDE, TOP + 160, GreenhouseLook.SMALL).setMaxWidth(SIDE_WIDTH);
    }

    private Text text(float x, float y, int size) {
        Text text = GreenhouseLook.text(screenCamera2D(), x, y, size, ColorList.White());
        // Those of the rows are drawn by them, where the area is scrolled
        if (y > 0)
            texts.add(text);
        return text;
    }

    // A line of the area that can't be selected
    private float heading(String page, float top) {
        Button heading = new Button(context(), headingStyle).setText(page).setSize(ROW_WIDTH, ROW);
        heading.text().setFont(EngineResources.PIXEL_FONT).setFontSize(GreenhouseLook.SMALL);
        heading.setEnabled(false);
        area.add(heading, top, ROW, screenTop -> heading.setPosition(LEFT, screenTop));
        return top + ROW;
    }

    // Under the widgets: down from the last one goes to the middle one
    private void makeButtons() {
        defaults = button("Defaults", 0);
        apply = button("Apply", 1);
        back = button("Back", 2);
    }

    private Button button(String label, int index) {
        return group().add(look.button(context(), label, WIDGET + index * 134, TOP + HEIGHT + 24, 124, 40));
    }

    private static String labels(List<Option<?>> options) {
        List<String> labels = new ArrayList<>();
        options.forEach(option -> labels.add(option.label()));
        return String.join(", ", labels);
    }

    @Override
    protected void display() {
        ground.draw(screenCamera2D(), 0, 0, screenCamera2D().getViewWidth(), screenCamera2D().getViewHeight(),
                EGUIState.NORMAL);
        GUI selected = group().selected();
        Line selectedLine = lineOf(selected);
        for (Line line : lines) {
            if (!area.isShown(line.row.elements().get(0)))
                continue;
            if (line == selectedLine)
                highlight(line, selected);
            line.row.display();
        }
        description.setText(selectedLine == null ? wordsOfBlocks() : selectedLine.row.description(selected));
        texts.forEach(Text::display);
    }

    // The row, and which one of its elements when there are several
    private void highlight(Line line, GUI element) {
        highlight.draw(screenCamera2D(), LEFT, line.top, ROW_WIDTH, line.height, EGUIState.NORMAL);
        if (line.row.elements().size() == 1)
            return;
        element.bounds(bounds);
        cell.draw(screenCamera2D(), bounds.x, bounds.y, bounds.z - bounds.x, bounds.w - bounds.y, EGUIState.NORMAL);
    }

    @Override
    protected void unload() {
        // The group unloaded the elements
        lines.forEach(line -> line.row.unload());
        blocks().forEach(IOptionBlock::unload);
        texts.forEach(Text::unload);
        // Its launch may have failed on the way
        if (look != null)
            look.unload();
        for (ButtonStyle style : new ButtonStyle[]{widgetStyle, headingStyle}) {
            if (style != null)
                style.unload();
        }
        if (sliderStyle != null)
            sliderStyle.unload();
        for (ColorDrawable drawable : new ColorDrawable[]{ground, highlight, cell, checked, unchecked}) {
            if (drawable != null)
                drawable.unload();
        }
    }
}
