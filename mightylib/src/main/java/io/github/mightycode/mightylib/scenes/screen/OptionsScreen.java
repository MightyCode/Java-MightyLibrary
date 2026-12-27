package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.graphics.gui.GUIGroup;
import io.github.mightycode.mightylib.graphics.gui.IGUIDrawable;
import io.github.mightycode.mightylib.graphics.gui.ScrollArea;
import io.github.mightycode.mightylib.graphics.gui.SliderStyle;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.options.OptionDraft;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.screen.internal.EngineOptionWidgets;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The options of the player ({@link EngineOptions}), those of the engine, of the game and of its mods: a tab by page,
 * then a line by option, with the widget of its type ({@link IOptionWidgetFactory}). A value changes at once, but the
 * one of an option to confirm ({@link Option#needsConfirmation}): it waits for a button that applies them together, then
 * opens the screen that confirms them. Used by the keyboard, the mouse or a gamepad alone;
 * {@link MenuActions#PREVIOUS_PAGE} and {@link MenuActions#NEXT_PAGE} change the page from anywhere. Its texts and its
 * look are given before the opening; for another layout, extend {@link Screen}.
 *
 * <pre>{@code
 * scene.screens().setPauseScreen(() -> new MenuScreen().add("Resume")
 *         .addKeepingOpen("Options", () -> scene.screens().open(OptionsScreen.IDENTIFIER)));
 * }</pre>
 *
 * <p>The screens below it are not drawn, unless {@link #setHidesBelow} says otherwise.</p>
 */
public final class OptionsScreen extends Screen {
    /** The screen with its English texts, that a game replaces by its own ({@code registry.screens().replace}). */
    public static final Identifier IDENTIFIER = Identifier.of(Identifier.ENGINE_NAMESPACE, "options");

    private static final float VEIL_OPACITY = 0.8f;
    // Font size by default: the virtual height divided by this
    private static final float LINES_PER_SCREEN = 24;
    private static final float TITLE_SCALE = 2;
    // Of the virtual size
    private static final float CONTENT_WIDTH = 0.9f, MARGIN = 0.04f;
    // Of the width of a line: its label, and the text of the value beside a slider
    private static final float LABEL_PART = 0.42f, TEXT_PART = 0.16f;
    // Of the height of a line of text: a row of the screen, and the space between its parts
    private static final float ROW = 1.4f, GAP = 0.4f;
    // Of the opacity of the texts
    private static final float DIMMED = 0.4f, FAINT = 0.15f, SOFT = 0.3f;
    private static final String NOTHING = "";

    private String title = "Options";
    private String defaultsLabel = "Defaults", backLabel = "Back", cancelLabel = "Cancel";
    private String defaultsQuestion = "Set this page to its defaults?";
    private String applyLabel = "Apply", leaveQuestion = "Apply the changes?";
    private String discardLabel = "Discard", stayLabel = "Stay";
    // Null: that of the engine, with the look of this one
    private Supplier<? extends Screen> confirmScreen;
    private List<String> firstPages = List.of();
    private final Color4f textColor = ColorList.White();
    // null: the font of the interface of the engine; 0: by the virtual height
    private String fontName;
    private float fontSize;
    // null: white texts, the tab or the button selected between ">" and "<"
    private ButtonStyle style;
    private SliderStyle sliderStyle;
    private IGUIDrawable checked, unchecked;

    // ---- Null before launch ----

    private EngineOptions options;
    // What the widgets show: the values that wait for apply, over those of the engine
    private OptionDraft draft;
    private OptionWidgetLook look;
    // Those the game did not give, unloaded by the screen
    private ButtonStyle ownButtonStyle, ownWidgetStyle;
    private SliderStyle ownSliderStyle;
    private IGUIDrawable ownChecked, ownUnchecked;
    private Text titleText, descriptionText, moreBefore, moreAfter;
    // Behind the row selected, and under the tab of the page shown
    private ColorDrawable highlight, underline;
    private Button defaults, apply, back;
    private ScrollArea area;

    private final List<String> pages = new ArrayList<>();
    private final List<Button> tabs = new ArrayList<>();
    private final List<Row<?>> rows = new ArrayList<>();
    // -1: no option at all
    private int page = -1;

    // The size everything was laid out for, and the version of the values shown
    private float laidWidth, laidHeight, laidLine;
    private int shownOptions, shownDraft;
    private GUI described;
    // A question is about to cover the screen, or does, or the screen is about to close
    private boolean asked;

    // The layout, in units of the camera
    private float size, line, left, width, tabsTop, areaTop, areaHeight, descriptionTop, buttonsTop;
    // The first tab shown when they do not fit, the one they slid to, and whether it came from one after it
    private int firstTab, slidTo;
    private boolean slidBack;
    private final Vector2f place = new Vector2f();

    /** The screen with its English texts. */
    public OptionsScreen() {
        setVeil(new Color4f(0, 0, 0, VEIL_OPACITY));
        setHidesBelow(true);
    }

    // ---- Texts: before the opening ----

    /** The text at the top, twice the size of the others; empty for none. */
    public OptionsScreen setTitle(String title) {
        this.title = Objects.requireNonNull(title, "title");
        return this;
    }

    /** The button that gives their defaults to the options of the page, after a question. */
    public OptionsScreen setDefaultsLabel(String label) {
        defaultsLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** What is asked before the defaults, answered by the label of their button or by the one that cancels. */
    public OptionsScreen setDefaultsQuestion(String question) {
        defaultsQuestion = Objects.requireNonNull(question, "question");
        return this;
    }

    /** The answer that leaves the options of the page as they are. */
    public OptionsScreen setCancelLabel(String label) {
        cancelLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /**
     * The button that applies the values that wait, shown when an option of the screen is to confirm; also an answer
     * to the question of who leaves without it.
     */
    public OptionsScreen setApplyLabel(String label) {
        applyLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** What is asked to who leaves the screen while values wait to be applied. */
    public OptionsScreen setLeaveQuestion(String question) {
        leaveQuestion = Objects.requireNonNull(question, "question");
        return this;
    }

    /** The answer that forgets the values that wait, and leaves the screen. */
    public OptionsScreen setDiscardLabel(String label) {
        discardLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /** The answer that goes back to the options, with the values that wait. */
    public OptionsScreen setStayLabel(String label) {
        stayLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /**
     * Makes the screen opened once options to confirm are applied: it calls {@link EngineOptions#confirm} or
     * {@link EngineOptions#revert}. A {@link ConfirmOptionsScreen} with the look of this one by default.
     */
    public OptionsScreen setConfirmScreen(Supplier<? extends Screen> factory) {
        confirmScreen = Objects.requireNonNull(factory, "factory");
        return this;
    }

    /** The button that closes the screen. */
    public OptionsScreen setBackLabel(String label) {
        backLabel = Objects.requireNonNull(label, "label");
        return this;
    }

    /**
     * The pages shown first, in this order; the others follow, in the order of their first option: those of a mod too.
     * A page without option to show is left out.
     */
    public OptionsScreen setPages(String... pages) {
        firstPages = List.of(pages);
        return this;
    }

    // ---- Look: before the opening ----

    /** The font of every text, loaded by a batch of the scene; that of the interface of the engine by default. */
    public OptionsScreen setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        return this;
    }

    /**
     * The font size of the texts, in virtual pixels, half the one of the title; a 24th of the height of the virtual
     * screen by default. The lines follow it.
     */
    public OptionsScreen setFontSize(float size) {
        if (!(size > 0))
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        return this;
    }

    /**
     * The color of the texts (copied), white by default; the one of the buttons and of the widgets is in their style if
     * one is given.
     */
    public OptionsScreen setTextColor(Color4f color) {
        textColor.set(color);
        return this;
    }

    /**
     * The style of the tabs, of the buttons, of the widgets and of the questions: shared, unloaded by its owner. The
     * size of its icon is the one of the check boxes.
     */
    public OptionsScreen setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        return this;
    }

    /** The style of the numbers: shared, unloaded by its owner. */
    public OptionsScreen setSliderStyle(SliderStyle style) {
        sliderStyle = Objects.requireNonNull(style, "style");
        return this;
    }

    /** The box of an option that is on, and of one that is off: shared, unloaded by their owner. */
    public OptionsScreen setCheckBoxes(IGUIDrawable checked, IGUIDrawable unchecked) {
        this.checked = Objects.requireNonNull(checked, "checked");
        this.unchecked = Objects.requireNonNull(unchecked, "unchecked");
        return this;
    }

    /** The page shown; null before the screen is launched, or without any option. */
    public String page() { return page < 0 ? null : pages.get(page); }

    // ---- Opening ----

    @Override
    protected void launch() {
        options = engine().options();
        draft = options.draft();
        makeStyles();
        titleText = text(EDirection.Up, ETextAlignment.Center).setText(title);
        descriptionText = text(EDirection.Up, ETextAlignment.Center);
        moreBefore = text(EDirection.Left, ETextAlignment.Left).setText("<");
        moreAfter = text(EDirection.Right, ETextAlignment.Right).setText(">");
        highlight = new ColorDrawable(faded(FAINT));
        underline = new ColorDrawable(textColor);

        findPages();
        // A single page is not to be chosen
        if (pages.size() > 1) {
            for (String name : pages)
                tabs.add(group().add(button(name)));
            group().setNeighbor(tabs.get(0), EDirection.Left, null);
            group().setNeighbor(tabs.get(tabs.size() - 1), EDirection.Right, null);
        }
        area = group().scrollArea();
        // In the group at once, which unloads them if a page can't be made
        defaults = group().add(button(defaultsLabel));
        defaults.setVisible(!pages.isEmpty());
        apply = group().add(button(applyLabel));
        apply.setVisible(asksToConfirm());
        back = group().add(button(backLabel));
        page = pages.isEmpty() ? -1 : 0;
        layout();
        if (!selectFirstRow())
            group().select(back);
    }

    private void makeStyles() {
        if (style == null) {
            ownButtonStyle = plainStyle().setTextDecoration(EGUIState.HOVERED, "> ", " <");
            // Its row shows that a widget is selected
            ownWidgetStyle = plainStyle();
        }
        if (sliderStyle == null) {
            ownSliderStyle = new SliderStyle().setBar(new ColorDrawable(faded(SOFT)))
                    .setFill(new ColorDrawable(faded(SOFT)))
                    .setHandle(new ColorDrawable(textColor).setColor(EGUIState.DISABLED, faded(DIMMED)));
        }
        if (checked == null) {
            ownChecked = new Box(true);
            ownUnchecked = new Box(false);
        }
        look = new OptionWidgetLook(context(), style != null ? style : ownWidgetStyle,
                sliderStyle != null ? sliderStyle : ownSliderStyle, checked != null ? checked : ownChecked,
                unchecked != null ? unchecked : ownUnchecked).setFont(fontName).setTextColor(textColor);
    }

    private ButtonStyle plainStyle() {
        return new ButtonStyle().setPadding(0, 0, 0, 0).setTextColor(EGUIState.NORMAL, textColor)
                .setTextColor(EGUIState.DISABLED, faded(DIMMED));
    }

    private Color4f faded(float opacity) {
        Color4f color = textColor.copy();
        color.setA(color.getA() * opacity);
        return color;
    }

    private Text text(EDirection reference, ETextAlignment alignment) {
        Text text = new Text();
        text.setReferenceCamera(screenCamera2D());
        if (fontName != null)
            text.setFont(fontName);
        return text.setColor(textColor).setAlignment(alignment).setReference(reference);
    }

    private Button button(String label) {
        Button button = new Button(context(), style != null ? style : ownButtonStyle).setText(label);
        if (fontName != null)
            button.text().setFont(fontName);
        return button;
    }

    private void findPages() {
        List<String> all = options.pages();
        Set<String> ordered = new LinkedHashSet<>();
        for (String name : firstPages) {
            if (all.contains(name))
                ordered.add(name);
            else
                Logger.Warn(Logger.CATEGORY_CONFIG, "Screen of the options: no option in the page \"" + name
                        + "\", one of " + all);
        }
        ordered.addAll(all);
        for (String name : ordered) {
            if (!optionsOf(name).isEmpty())
                pages.add(name);
        }
    }

    private boolean asksToConfirm() {
        for (Option<?> option : options.list()) {
            if (option.needsConfirmation() && !option.isHidden())
                return true;
        }
        return false;
    }

    private List<Option<?>> optionsOf(String name) {
        List<Option<?>> shown = new ArrayList<>(options.page(name));
        shown.removeIf(Option::isHidden);
        return shown;
    }

    // ---- Layout ----

    // The virtual size changes with the display, and a font may come late: everything again then
    private void follow() {
        if (laidWidth != screenCamera2D().getViewWidth() || laidHeight != screenCamera2D().getViewHeight()
                || laidLine != titleText.lineHeight())
            layout();
        else if (shownOptions != options.version() || shownDraft != draft.version())
            showValues();
    }

    private float fontSizeNow() {
        return fontSize > 0 ? fontSize : screenCamera2D().getViewHeight() / LINES_PER_SCREEN;
    }

    private void layout() {
        size = fontSizeNow();
        laidWidth = screenCamera2D().getViewWidth();
        laidHeight = screenCamera2D().getViewHeight();
        titleText.setFontSize(size * TITLE_SCALE);
        laidLine = titleText.lineHeight();

        look.setFontSize(size);
        if (ownWidgetStyle != null)
            ownWidgetStyle.setIconSize(size, size);
        descriptionText.setFontSize(size);
        moreBefore.setFontSize(size);
        moreAfter.setFontSize(size);
        for (Button tab : tabs)
            tab.text().setFontSize(size);
        defaults.text().setFontSize(size);
        apply.text().setFontSize(size);
        back.text().setFontSize(size);

        line = descriptionText.lineHeight();
        width = laidWidth * CONTENT_WIDTH;
        left = (laidWidth - width) * 0.5f;
        float margin = laidHeight * MARGIN;
        titleText.setPosition(place.set(laidWidth * 0.5f, margin));
        tabsTop = title.isEmpty() ? margin : margin + titleText.size().y + line * GAP;
        areaTop = tabs.isEmpty() ? tabsTop : tabsTop + line * (ROW + GAP);
        buttonsTop = laidHeight - margin - line * ROW;
        placeButtons();
        showTab(page);
        showPage();
    }

    private void placeButtons() {
        float gap = size * 2, total = -gap;
        List<Button> shown = shownButtons();
        for (Button button : shown)
            total += widthOf(button) + gap;
        float x = (laidWidth - total) * 0.5f;
        for (Button button : shown) {
            button.setPosition(x, buttonsTop).setSize(widthOf(button), line * ROW);
            x += widthOf(button) + gap;
        }
    }

    private List<Button> shownButtons() {
        List<Button> shown = new ArrayList<>();
        for (Button button : new Button[]{ defaults, apply, back }) {
            if (button.isVisible())
                shown.add(button);
        }
        return shown;
    }

    // With what the style writes around the label while it is selected
    private static float widthOf(Button button) {
        ButtonStyle style = button.style();
        return button.text().measureWidth(style.textPrefix(EGUIState.HOVERED) + button.label()
                + style.textSuffix(EGUIState.HOVERED)) + style.paddingLeft() + style.paddingRight();
    }

    // The tabs in a line, which slides when they do not fit: this one with a neighbor on each side, else with the one
    // further the same way, so that a player can go through all of them both ways
    private void showTab(int shown) {
        if (tabs.isEmpty())
            return;

        if (shown != slidTo)
            slidBack = shown < slidTo;
        slidTo = shown;

        float room = width;
        boolean fit = widthOfTabs(0, tabs.size() - 1) <= room;
        if (fit) {
            firstTab = 0;
        } else {
            // The marks of the other tabs
            room -= size * 2;
            int next = Math.min(shown + 1, tabs.size() - 1);
            firstTab = Math.min(firstTab, Math.max(0, shown - 1));
            int kept = slidBack ? Math.max(0, shown - 1) : shown;
            while (firstTab < kept && widthOfTabs(firstTab, next) > room)
                ++firstTab;
            while (firstTab < shown && widthOfTabs(firstTab, shown) > room)
                ++firstTab;
        }

        float x = fit ? left + (width - widthOfTabs(0, tabs.size() - 1)) * 0.5f : left + size;
        float end = x + room;
        boolean full = false;
        for (int i = 0; i < tabs.size(); ++i) {
            Button tab = tabs.get(i);
            float tabWidth = widthOf(tab);
            // The first one is shown even wider than the line
            full = full || i > firstTab && x + tabWidth > end + 0.01f;
            tab.setVisible(i >= firstTab && !full);
            if (!tab.isVisible())
                continue;
            tab.setPosition(x, tabsTop).setSize(tabWidth, line * ROW);
            x += tabWidth + size;
        }
        moreBefore.setPosition(place.set(left, tabsTop + line * ROW * 0.5f));
        moreAfter.setPosition(place.set(left + width, tabsTop + line * ROW * 0.5f));
    }

    private float widthOfTabs(int first, int last) {
        float total = 0;
        for (int i = first; i <= last; ++i)
            total += widthOf(tabs.get(i)) + (i > first ? size : 0);
        return total;
    }

    // ---- Page ----

    // The rows again: another page, or another size. What was selected still is, if it is still there
    private void showPage() {
        GUI selected = group().selected();
        Row<?> before = rowOf(selected);
        clearRows();
        List<Option<?>> shown = page < 0 ? List.of() : optionsOf(pages.get(page));

        float descriptionHeight = 0;
        descriptionText.setMaxWidth(width);
        for (Option<?> option : shown) {
            if (!option.description().isEmpty())
                descriptionHeight = Math.max(descriptionHeight, descriptionText.setText(option.description()).size().y);
        }
        descriptionText.setText(NOTHING);
        described = null;
        descriptionTop = buttonsTop - line * GAP - descriptionHeight;
        areaHeight = Math.max(line * ROW, descriptionTop - line * GAP - areaTop);
        area.setBounds(left, areaTop, width, areaHeight)
                .setBar(size * SOFT, faded(FAINT), faded(DIMMED));

        float top = 0;
        for (Option<?> option : shown) {
            Row<?> row = new Row<>(option);
            rows.add(row);
            row.add(top);
            top += row.height;
            // Beside a widget that does not take them, a tab or a button would be the nearest
            group().setNeighbor(row.widget.element(), EDirection.Left, null);
            group().setNeighbor(row.widget.element(), EDirection.Right, null);
        }
        // Tab goes to them after the rows
        for (Button button : new Button[]{ defaults, apply, back }) {
            group().remove(button);
            group().add(button);
        }
        group().setNeighbor(defaults, EDirection.Left, null);
        group().setNeighbor(back, EDirection.Right, null);
        showValues();

        if (before != null) {
            for (Row<?> row : rows) {
                if (row.option.equals(before.option))
                    group().select(row.widget.element());
            }
        } else if (group().elements().contains(selected)) {
            group().select(selected);
        }
    }

    private void clearRows() {
        // Their elements with it
        area.clear();
        unloadRows();
    }

    private void unloadRows() {
        for (Row<?> row : rows)
            row.unload();
        rows.clear();
    }

    private Row<?> rowOf(GUI element) {
        for (Row<?> row : rows) {
            if (row.widget.element() == element)
                return row;
        }
        return null;
    }

    private void choosePage(int chosen) {
        if (chosen == page)
            return;
        page = chosen;
        showTab(page);
        showPage();
    }

    private boolean selectFirstRow() {
        for (Row<?> row : rows) {
            if (group().select(row.widget.element()))
                return true;
        }
        return false;
    }

    // ---- Values ----

    // Read again when one changed only, by this screen, a command or the end of the delay of a confirmation
    private void showValues() {
        shownOptions = options.version();
        shownDraft = draft.version();
        apply.setEnabled(!draft.isEmpty());
        for (Row<?> row : rows)
            row.show();
        linkRows();
    }

    // By the places, the tabs and the buttons above or below the label of a row would be nearer than the next row
    private void linkRows() {
        GUIGroup group = group();
        GUI above = tabs.isEmpty() ? null : tabs.get(page), first = null, last = null;
        for (Row<?> row : rows) {
            GUI element = row.widget.element();
            if (!element.isEnabled())
                continue;
            group.setNeighbor(element, EDirection.Up, above);
            if (last == null)
                first = element;
            else
                group.setNeighbor(last, EDirection.Down, element);
            above = element;
            last = element;
        }
        if (last == null)
            return;
        group.setNeighbor(last, EDirection.Down, defaults);
        for (Button tab : tabs)
            group.setNeighbor(tab, EDirection.Down, first);
        group.setNeighbor(defaults, EDirection.Up, last);
        group.setNeighbor(apply, EDirection.Up, last);
        group.setNeighbor(back, EDirection.Up, last);
    }

    private <T> void choose(Option<T> option, T value) {
        if (!allows(draft, option, value)) {
            // Its list changed since it was shown (a screen unplugged): read again
            showValues();
            return;
        }
        // One that is only possible with the values that wait does too
        if (option.needsConfirmation() || !allows(options, option, value)) {
            draft.set(option, value);
        } else {
            options.set(option, value);
            // It may have waited before
            draft.discard(option);
        }
        // Brought to the nearest one allowed, maybe the one it had: no version moves then
        if (!draft.get(option).equals(value))
            showValues();
    }

    private static <T> boolean allows(IOptionValues values, Option<T> option, T value) {
        return option.type().constrain(value, values) != null;
    }

    private void setDefaults() {
        List<Option<?>> shown = optionsOf(pages.get(page)), atOnce = new ArrayList<>(shown);
        // One already at its default has nothing to confirm: its value that was refused in the file is forgotten
        atOnce.removeIf(option -> option.needsConfirmation() && !options.isDefault(option));
        options.reset(atOnce);
        for (Option<?> option : shown)
            draft.reset(option);
    }

    private void applyDraft() {
        draft.apply();
        if (!options.unconfirmed().isEmpty())
            stack().open(confirmScreen != null ? confirmScreen.get() : ownConfirmScreen());
    }

    private Screen ownConfirmScreen() {
        ConfirmOptionsScreen confirm = new ConfirmOptionsScreen().setTextColor(textColor);
        if (fontName != null)
            confirm.setFont(fontName);
        if (fontSize > 0)
            confirm.setFontSize(fontSize);
        if (style != null)
            confirm.setStyle(style);
        return confirm.setInputs(drivers());
    }

    private void goBack() {
        if (!draft.isEmpty()) {
            ask(question(leaveQuestion).add(applyLabel, this::applyDraft).add(discardLabel, this::close)
                    .add(stayLabel));
            return;
        }
        // Open until the end of the tick: no question over a screen that closes
        asked = true;
        close();
    }

    /** Asks what to do of the values that wait to be applied, if any, then closes the screen. */
    @Override
    protected void back() {
        if (isClosingOnBack())
            goBack();
    }

    private void askDefaults() {
        // A player who sees nothing validates nothing by mistake
        ask(question(defaultsQuestion).add(defaultsLabel, this::setDefaults).add(cancelLabel)
                .setupMenu(menu -> menu.select(menu.entries().get(1))));
    }

    private void ask(MenuScreen question) {
        // Two ways to go back at the same tick, before the first question covers the screen
        if (!asked)
            stack().open(question);
        asked = true;
    }

    @Override
    protected void onUncovered() { asked = false; }

    private MenuScreen question(String words) {
        MenuScreen question = new MenuScreen().setMessage(words).setTextColor(textColor);
        question.setInputs(drivers());
        if (fontName != null)
            question.setFont(fontName);
        if (fontSize > 0)
            question.setFontSize(fontSize);
        if (style != null)
            question.setStyle(style);
        return question;
    }

    // ---- Tick ----

    @Override
    protected void update() {
        // The group went back at this tick
        if (!isOpen() || asked || !group().isActive())
            return;

        // What an answer of the group changed is under the mouse at the next tick
        GUI validated = group().activated();
        if (validated == back) {
            goBack();
            return;
        }
        if (validated == defaults)
            askDefaults();
        else if (validated == apply)
            applyDraft();
        else if (tabs.contains(validated))
            choosePage(tabs.indexOf(validated));
        else
            turnPages();
        follow();
        followSelection();
    }

    private void turnPages() {
        if (tabs.isEmpty())
            return;

        int way = 0;
        if (drivers().inputPressed(MenuActions.NEXT_PAGE))
            way = 1;
        else if (drivers().inputPressed(MenuActions.PREVIOUS_PAGE))
            way = -1;
        if (way == 0)
            return;
        choosePage(Math.floorMod(page + way, pages.size()));
        if (!selectFirstRow())
            group().select(tabs.get(page));
    }

    private void followSelection() {
        GUI selected = group().selected();
        if (selected == described)
            return;

        described = selected;
        Row<?> row = rowOf(selected);
        descriptionText.setText(row == null ? NOTHING : row.option.description());
        // A tab that slides from under the mouse would not be the one clicked
        MouseManager mouse = context().getMouseManager();
        if (!tabs.isEmpty() && mouse.posX() == mouse.oldPosX() && mouse.posY() == mouse.oldPosY())
            showTab(selected instanceof Button && tabs.contains(selected) ? tabs.indexOf(selected) : page);
    }

    @Override
    protected void display() {
        // Also under the confirmation, which changes the display and its options
        follow();
        titleText.display();
        if (!tabs.isEmpty())
            displayTabs();

        Row<?> selected = group().isActive() ? rowOf(group().selected()) : null;
        for (Row<?> row : rows) {
            if (area.isShown(row.widget.element()))
                row.display(row == selected);
        }
        descriptionText.setPosition(place.set(laidWidth * 0.5f, descriptionTop));
        descriptionText.display();
    }

    private void displayTabs() {
        Button shown = tabs.get(page);
        if (shown.isVisible())
            underline.draw(screenCamera2D(), shown.getX(), shown.getY() + shown.getHeight(), shown.getWidth(),
                    Math.max(1, size * 0.1f), EGUIState.NORMAL);
        if (!tabs.get(0).isVisible())
            moreBefore.display();
        if (!tabs.get(tabs.size() - 1).isVisible())
            moreAfter.display();
    }

    @Override
    protected void unload() {
        // Its launch may have failed on the way. The group unloaded the elements
        unloadRows();
        for (Text text : new Text[]{ titleText, descriptionText, moreBefore, moreAfter }) {
            if (text != null)
                text.unload();
        }
        for (IGUIDrawable drawable : new IGUIDrawable[]{ highlight, underline, ownChecked, ownUnchecked }) {
            if (drawable != null)
                drawable.unload();
        }
        if (ownSliderStyle != null)
            ownSliderStyle.unload();
        if (ownButtonStyle != null) {
            ownButtonStyle.unload();
            ownWidgetStyle.unload();
        }
    }

    // An option: its label, its widget, and the text of its value beside a slider
    private final class Row<T> {
        final Option<T> option;
        final IOptionWidget<T> widget;
        // Nothing changes the value: no widget for its type
        final boolean fixed;
        final Text label;
        // Null when the widget writes the value itself
        final Text text;
        final float height;
        // Where the area is scrolled now
        private float drawnTop;

        Row(Option<T> option) {
            this.option = option;
            IOptionWidgetFactory<T> factory = engine().registrations().optionWidget(option.type());
            fixed = factory == null;
            widget = fixed ? EngineOptionWidgets.Fixed(option, look)
                    : factory.create(option, look, value -> choose(option, value));
            label = text(EDirection.Left, ETextAlignment.Left).setFontSize(size)
                    .setMaxWidth(rowWidth() * LABEL_PART).setText(option.label());
            text = widget.showsText() ? null : text(EDirection.Right, ETextAlignment.Right).setFontSize(size);
            height = Math.max(line, label.size().y) + line * (ROW - 1);
        }

        // The bar of the area at its right
        private float rowWidth() { return width - size; }

        void add(float top) { area.add(widget.element(), top, height, this::placeAt); }

        private void placeAt(float top) {
            float middle = top + height * 0.5f, start = left + size * GAP, end = left + rowWidth();
            float widgetStart = start + rowWidth() * LABEL_PART + size;
            label.setPosition(place.set(start, middle));
            if (text != null) {
                text.setPosition(place.set(end - size * GAP, middle));
                end -= rowWidth() * TEXT_PART;
            }
            widget.place(widgetStart, top, end - widgetStart, height);
            drawnTop = top;
        }

        void show() {
            T value = draft.get(option);
            widget.show(value, draft);
            boolean enabled = option.isEnabled(draft);
            widget.element().setEnabled(enabled && !fixed);
            label.setColor(enabled ? textColor : faded(DIMMED));
            if (text != null)
                text.setText(option.text(value)).setColor(enabled ? textColor : faded(DIMMED));
        }

        void display(boolean selected) {
            if (selected)
                highlight.draw(screenCamera2D(), left, drawnTop, rowWidth(), height, EGUIState.NORMAL);
            label.display();
            if (text != null)
                text.display();
        }

        void unload() {
            widget.unload();
            label.unload();
            if (text != null)
                text.unload();
        }
    }

    // A box in the color of the texts, with a smaller one in it while the option is on
    private final class Box implements IGUIDrawable {
        private static final float MARK = 0.6f;

        private final ColorDrawable box = new ColorDrawable(faded(SOFT)).setColor(EGUIState.DISABLED, faded(FAINT));
        // Null while it is off
        private final ColorDrawable mark;

        Box(boolean checked) {
            mark = checked ? new ColorDrawable(textColor).setColor(EGUIState.DISABLED, faded(DIMMED)) : null;
        }

        @Override
        public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
            box.draw(camera, x, y, width, height, state);
            if (mark != null)
                mark.draw(camera, x + width * (1 - MARK) * 0.5f, y + height * (1 - MARK) * 0.5f, width * MARK,
                        height * MARK, state);
        }

        @Override
        public void unload() {
            box.unload();
            if (mark != null)
                mark.unload();
        }
    }
}
