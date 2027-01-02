package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.KeyRepeat;
import io.github.mightycode.mightylib.inputs.MenuActions;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A column of texts to choose from: a title menu, a pause menu. One entry is always selected as long as one is visible
 * and enabled; Up and Down ({@link MenuActions}, or setupActions), or the mouse moving over a row, move the selection,
 * and the mouse leaving the menu keeps it. An entry validated runs its action at the end of update. By default the
 * selected entry is written "&gt; label &lt;" (style()). Left and Right change the value an entry shows
 * ({@link TextMenuEntry#onSide}). For rows of sliders or choices, or buttons in a grid: {@link GUIGroup}.
 *
 * <p>The scene calls update once a tick, then display, and unload at its end. Main thread of the engine. Setters
 * return this menu.
 */
public final class TextMenu {
    // The rows by default, in lines of the font
    private static final float DEFAULT_SPACING = 1.5f;
    // Left and Right by default, in seconds: slow enough to read each value
    private static final float SIDE_DELAY = 0.5f, SIDE_INTERVAL = 0.3f;

    private final WindowContext context;
    private final Camera2D camera;
    // The buttons of the entries, in the same order
    private final GUIGroup group;
    private final List<TextMenuEntry> entries = new ArrayList<>();
    private InputAction leftAction = MenuActions.LEFT, rightAction = MenuActions.RIGHT;

    // The style by default, unloaded by the menu; null once another one is given
    private ButtonStyle ownStyle;
    private ButtonStyle style;
    // null: the font of the interface of the engine; 0: the size of a Text
    private String fontName;
    private float fontSize;

    private float x, y;
    private ETextAlignment alignment = ETextAlignment.Center;
    // 0: by default (setSpacing, setRowSize)
    private float spacing, rowWidth, rowHeight;

    /** A menu drawn with the screen camera of the current view: virtual pixels. */
    public TextMenu(WindowContext context) {
        this(context, Views.current().screenCamera2D());
    }

    /** A menu drawn with this camera: its position and its sizes in its units. */
    public TextMenu(WindowContext context, Camera2D camera) {
        this.context = Objects.requireNonNull(context, "context");
        this.camera = Objects.requireNonNull(camera, "camera");
        group = new GUIGroup(context).setupActions(MenuActions.UP, MenuActions.DOWN, leftAction, rightAction,
                MenuActions.VALIDATE, null, null, null);
        setSideKeyRepeat(SIDE_DELAY, SIDE_INTERVAL);
        ownStyle = ButtonStyle.textOnly().setTextDecoration(EGUIState.HOVERED, "> ", " <");
        style = ownStyle;
    }

    // ---- Entries ----

    /** Adds an entry without action below the others: read it with activated(). */
    public TextMenuEntry add(String label) {
        return add(label, null);
    }

    /** Adds an entry below the others; the action runs at the end of the update that validates it, null for none. */
    public TextMenuEntry add(String label, Runnable action) {
        Objects.requireNonNull(label, "label");
        Button button = new Button(context, style, camera);
        if (fontName != null)
            button.text().setFont(fontName);
        if (fontSize > 0)
            button.text().setFontSize(fontSize);
        button.setText(label);

        TextMenuEntry entry = new TextMenuEntry(button, action);
        entries.add(entry);
        group.add(button);
        return entry;
    }

    /** Every entry in the order they were added, the hidden ones too; unmodifiable. */
    public List<TextMenuEntry> entries() {
        return Collections.unmodifiableList(entries);
    }

    /** The selected entry, null only when none is both visible and enabled. */
    public TextMenuEntry selected() {
        return entryOf(group.selected());
    }

    /**
     * Selects an entry of this menu, without the sound of a move; false if it is hidden or disabled (the selection
     * stays).
     */
    public boolean select(TextMenuEntry entry) {
        if (entryOf(entry.button()) != entry)
            throw new IllegalArgumentException("The entry " + entry.label() + " is not of this menu");

        return group.select(entry.button());
    }

    /** The entry validated by the last update, null for none. */
    public TextMenuEntry activated() {
        return entryOf(group.activated());
    }

    private TextMenuEntry entryOf(GUI button) {
        for (TextMenuEntry entry : entries) {
            if (entry.button() == button)
                return entry;
        }
        return null;
    }

    // ---- Inputs ----

    /**
     * The actions read instead of those of {@link MenuActions}: those that move the selection (held: they repeat,
     * setKeyRepeat; null for none) and those that validate the selected entry wherever the mouse is. Left and Right
     * are given to setSideActions, the clicks to setClickActions.
     */
    public TextMenu setupActions(InputAction up, InputAction down, InputAction... validate) {
        group.setupActions(up, down, leftAction, rightAction, null, null, null, null);
        group.setValidateActions(validate);
        return this;
    }

    /**
     * The actions told to the selected entry ({@link TextMenuEntry#onSide}), those of {@link MenuActions} by default;
     * held, they repeat (setSideKeyRepeat); null for none.
     */
    public TextMenu setSideActions(InputAction left, InputAction right) {
        leftAction = left;
        rightAction = right;
        group.setSideActions(left, right);
        return this;
    }

    /** The actions (left click by default) that validate the entry under the mouse, nothing beside the rows. */
    public TextMenu setClickActions(InputAction... clicks) {
        group.setClickActions(clicks);
        return this;
    }

    /** Moment of the input that validates an entry: Pressed (default) or Released. */
    public TextMenu setTrigger(EInputState trigger) {
        group.setTrigger(trigger);
        return this;
    }

    /** Where the actions are read: the inputs of the window by default, or those of one player (IInputManager.player). */
    public TextMenu setInputs(IInputs inputs) {
        group.setInputs(inputs);
        return this;
    }

    /** The mouse that moves the selection: the one of the window, by default, or null for a menu without mouse. */
    public TextMenu setMouse(MouseManager mouse) {
        group.setMouse(mouse);
        return this;
    }

    /**
     * Up and Down held move the selection again: after the delay, then at each interval, in seconds; by default as the
     * keyboard of the system types ({@link KeyRepeat}).
     */
    public TextMenu setKeyRepeat(float delay, float interval) {
        group.setKeyRepeat(EDirection.Up, delay, interval);
        group.setKeyRepeat(EDirection.Down, delay, interval);
        return this;
    }

    /**
     * Left and Right held are told to the selected entry again: after the delay, then at each interval, in seconds;
     * 0.5 then 0.3 by default, to read each value.
     */
    public TextMenu setSideKeyRepeat(float delay, float interval) {
        group.setKeyRepeat(EDirection.Left, delay, interval);
        group.setKeyRepeat(EDirection.Right, delay, interval);
        return this;
    }

    /** Whether Up pressed on the first entry goes to the last one, and Down back; true by default. Held, it stops. */
    public TextMenu setLooping(boolean looping) {
        group.setLooping(looping, false);
        return this;
    }

    /**
     * An inactive menu reads no input and shows no entry selected, but keeps its selection for its return: a menu
     * under another one. Active by default. What is held when it becomes active does nothing in it until its release.
     */
    public TextMenu setActive(boolean active) {
        group.setActive(active);
        return this;
    }

    public boolean isActive() {
        return group.isActive();
    }

    // ---- Sounds and listener ----

    /**
     * The sound played when an action or the mouse moves the selection, null for none (the default). The menu does not
     * load it: it belongs to a batch of the scene.
     */
    public TextMenu setMoveSound(SoundData sound) {
        group.setMoveSound(sound);
        return this;
    }

    /** The sound played when an entry is validated, null for none (the default); loaded by a batch of the scene. */
    public TextMenu setValidateSound(SoundData sound) {
        group.setValidateSound(sound);
        return this;
    }

    /**
     * Told the selected entry when it is no longer the same, whatever changed it (null when none can be selected): a
     * text of help, a vibration. Called at the end of update, before the action; not for the entry selected when the
     * menu opens (selected()). One listener, null for none.
     */
    public TextMenu onSelectionChanged(Consumer<TextMenuEntry> listener) {
        group.onSelectionChanged(listener == null ? null : button -> listener.accept(entryOf(button)));
        return this;
    }

    // ---- Place and look ----

    /**
     * The center of the first row, or the middle of its left or right side by the alignment (setAlignment), in units
     * of the camera of the menu; (0, 0) by default.
     */
    public TextMenu setPosition(float x, float y) {
        this.x = x;
        this.y = y;
        return this;
    }

    /**
     * What the position is of the column, its left side, its center (the default) or its right side. The style by
     * default puts the texts against the same side; a style given keeps its own (ButtonStyle.setTextAlign).
     */
    public TextMenu setAlignment(ETextAlignment alignment) {
        this.alignment = Objects.requireNonNull(alignment, "alignment");
        if (ownStyle != null)
            ownStyle.setTextAlign(alignment);
        return this;
    }

    /**
     * The space between the centers of two rows, in units of the camera; 0: one line and a half, the default. An
     * entry can add its own above it ({@link TextMenuEntry#setSpaceBefore}).
     */
    public TextMenu setSpacing(float spacing) {
        this.spacing = Math.max(0, spacing);
        return this;
    }

    /**
     * The size of the rows, where the mouse selects them, in units of the camera. 0 for a size by default: the width of
     * the widest label shown, with its decoration, its icons and the padding of the style, and the height of the
     * spacing.
     */
    public TextMenu setRowSize(float width, float height) {
        rowWidth = Math.max(0, width);
        rowHeight = Math.max(0, height);
        return this;
    }

    /** The font of the entries, the one of the interface of the engine by default. */
    public TextMenu setFont(String fontName) {
        this.fontName = Objects.requireNonNull(fontName, "fontName");
        for (TextMenuEntry entry : entries)
            entry.button().text().setFont(fontName);
        return this;
    }

    /** The font size of the entries, in pixels of font (Text.setFontSize). */
    public TextMenu setFontSize(float size) {
        if (size <= 0)
            throw new IllegalArgumentException("A font size of " + size);

        fontSize = size;
        for (TextMenuEntry entry : entries)
            entry.button().text().setFontSize(size);
        return this;
    }

    /** The style of the entries: shared, unloaded by its owner; the one of the menu by default is unloaded at once. */
    public TextMenu setStyle(ButtonStyle style) {
        this.style = Objects.requireNonNull(style, "style");
        for (TextMenuEntry entry : entries)
            entry.button().setStyle(style);
        if (ownStyle != null && ownStyle != style) {
            ownStyle.unload();
            ownStyle = null;
        }
        return this;
    }

    /** The style of the entries, to change it: by default black texts, the selected one gray between "&gt;" and "&lt;". */
    public ButtonStyle style() {
        return style;
    }

    /**
     * From the center of the first row shown to the center of the last one, in units of the camera, 0 with one row: to
     * place the menu in the middle of something.
     */
    public float height() {
        float spaces = 0;
        int rows = 0;
        for (TextMenuEntry entry : entries) {
            if (!entry.isVisible())
                continue;
            if (rows > 0)
                spaces += entry.spaceBefore();
            ++rows;
        }
        return rows < 2 ? 0 : (rows - 1) * step() + spaces;
    }

    // Between two rows, with an entry at least
    private float step() {
        return spacing > 0 ? spacing : entries.get(0).button().text().lineHeight() * DEFAULT_SPACING;
    }

    // The rectangles of the rows shown, from the position, the font and the style of now: these can change at any time
    // (a font loaded, a style shared), so it is done at each update and display, without allocation
    private void layout() {
        if (entries.isEmpty())
            return;

        float step = step();
        float height = rowHeight > 0 ? rowHeight : step;
        float width = rowWidth > 0 ? rowWidth : widestRow();
        float left = columnLeft(width);

        // Of the entries shown, but the first: its row is at the position of the menu
        float spaces = 0;
        int row = 0;
        for (TextMenuEntry entry : entries) {
            if (!entry.isVisible())
                continue;
            if (row > 0)
                spaces += entry.spaceBefore();
            entry.button().setPosition(left, y + row * step + spaces - height * 0.5f).setSize(width, height);
            ++row;
        }
    }

    private float columnLeft(float width) {
        switch (alignment) {
            case Left:
                return x;
            case Right:
                return x - width;
            default:
                return x - width * 0.5f;
        }
    }

    // The widest label shown, whatever the state of its entry: the rows do not follow the selection
    private float widestRow() {
        float widest = 0;
        for (TextMenuEntry entry : entries) {
            if (entry.isVisible())
                widest = Math.max(widest, entry.button().contentWidth());
        }

        if (style.icon() != null)
            widest = style.iconPlace() == EIconPlace.ABOVE ? Math.max(widest, style.iconWidth())
                    : widest + Button.BesideIcon(style, true);
        return widest + style.paddingLeft() + style.paddingRight();
    }

    // ---- Tick ----

    /**
     * Updates by the real duration of the last tick of the engine of the current thread
     * ({@link GameTime#RealDeltaTime()}): the menu works in a pause of the game.
     */
    public void update() {
        update(GameTime.RealDeltaTime());
    }

    /**
     * Reads the actions and the mouse, once a tick before display; Up and Down held repeat over this time, in seconds.
     * The action of the validated entry runs last: it can change the scene or unload the menu.
     */
    public void update(float seconds) {
        layout();
        group.update(seconds);

        // Nothing of the menu is touched after the action
        TextMenuEntry activated = activated();
        if (activated != null && activated.action() != null)
            activated.action().run();
    }

    /** Draws the visible entries. */
    public void display() {
        layout();
        group.display();
    }

    /**
     * Unloads the texts and the style by default; a style given stays (its owner unloads it), as the icons of the
     * entries and the sounds.
     */
    public void unload() {
        group.unload();
        if (ownStyle != null)
            ownStyle.unload();
    }
}
