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
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.scenes.screen.IOptionWidget;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.OptionWidgetLook;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylibdemo.scenes.MenuSounds;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/**
 * A screen of options written by a game over the public classes of the engine alone, for another layout than the one of
 * OptionsScreen: every option in a single list, a heading by page, the description beside it. It shows those of the
 * engine and of any plugin too. For a virtual screen of 1280 x 720.
 */
public final class GreenhouseOptionsScreen extends Screen {
    public static final Identifier IDENTIFIER = Identifier.of("greenhouse", "options");

    private static final float LEFT = 40, TOP = 80, WIDTH = 760, HEIGHT = 528, ROW = 44, WIDGET_HEIGHT = 36;
    private static final float WIDGET = LEFT + 340, WIDGET_WIDTH = 392, SLIDER_WIDTH = 280, SIDE = 840, SIDE_WIDTH = 400;
    private static final Color4f FAINT = new Color4f(0.25f, 0.33f, 0.28f, 1f);

    private final List<Row<?>> rows = new ArrayList<>();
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
    private ColorDrawable ground, highlight, checked, unchecked;

    public GreenhouseOptionsScreen() { setHidesBelow(true); }

    // ---- Options ----

    @Override
    protected void launch() {
        options = engine().options();
        draft = options.draft();
        makeLook();
        area = group().scrollArea().setBounds(LEFT, TOP, WIDTH, HEIGHT).setBar(8, FAINT, GreenhouseLook.DIMMED);
        float top = 0;
        for (String page : options.pages()) {
            boolean headed = false;
            for (Option<?> option : options.page(page)) {
                if (option.isHidden())
                    continue;
                if (!headed)
                    top = heading(page, top);
                headed = true;
                rows.add(new Row<>(option, top));
                top += ROW;
            }
        }
        makeButtons();
        show();
    }

    private void show() {
        shownOptions = options.version();
        shownDraft = draft.version();
        rows.forEach(Row::show);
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
                    .add("Defaults", () -> draft.chooseDefaults(shown()))));
        leaving = false;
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

    private List<Option<?>> shown() {
        List<Option<?>> shown = new ArrayList<>();
        rows.forEach(row -> shown.add(row.option));
        return shown;
    }

    private final class Row<T> {
        final Option<T> option;
        final IOptionWidget<T> widget;
        final Text label, value;
        float top;

        Row(Option<T> option, float topInArea) {
            this.option = option;
            widget = widgets.widget(option, chosen -> {
                // Refused, or brought back to the value it had: the widget still shows the other one
                if (!draft.choose(option, chosen))
                    show();
            });
            label = text(0, 0, GreenhouseLook.SMALL).setText(option.label());
            value = widget.showsText() ? null : text(0, 0, GreenhouseLook.SMALL);
            area.add(widget.element(), topInArea, ROW, this::placeAt);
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

        void placeAt(float screenTop) {
            top = screenTop;
            widget.place(WIDGET, top + (ROW - WIDGET_HEIGHT) / 2, value == null ? WIDGET_WIDTH : SLIDER_WIDTH,
                    WIDGET_HEIGHT);
            // What display highlights: the mouse selects the row from its label
            widget.element().setHoverArea(LEFT, top, WIDTH - 12, ROW);
            label.setPosition(new Vector2f(LEFT + 12, top + 14));
            if (value != null)
                value.setPosition(new Vector2f(WIDGET + SLIDER_WIDTH + 16, top + 14));
        }

        void display() {
            boolean selected = group().selected() == widget.element();
            if (!area.isShown(widget.element()))
                return;
            if (selected)
                highlight.draw(screenCamera2D(), LEFT, top, WIDTH - 12, ROW, EGUIState.NORMAL);
            label.display();
            if (value != null)
                value.display();
        }
    }

    // ---- Look ----

    private void makeLook() {
        look = new GreenhouseLook();
        ground = new ColorDrawable(new Color4f(0.11f, 0.16f, 0.13f, 1f));
        highlight = new ColorDrawable(new Color4f(0.2f, 0.32f, 0.25f, 1f));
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
        Button heading = new Button(context(), headingStyle).setText(page).setSize(WIDTH - 12, ROW);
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
        String words = "";
        for (Row<?> row : rows) {
            row.display();
            if (group().selected() == row.widget.element())
                words = row.option.description();
        }
        description.setText(words);
        texts.forEach(Text::display);
    }

    @Override
    protected void unload() {
        for (Row<?> row : rows) {
            row.widget.unload();
            row.label.unload();
            if (row.value != null)
                row.value.unload();
        }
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
        for (ColorDrawable drawable : new ColorDrawable[]{ground, highlight, checked, unchecked}) {
            if (drawable != null)
                drawable.unload();
        }
    }
}
