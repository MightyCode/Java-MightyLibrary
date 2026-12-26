package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.EInputState;
import io.github.mightycode.mightylib.inputs.IInputs;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.KeyRepeat;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * A column of texts to choose from: a title menu, a pause menu. One entry is always selected as long as one is visible
 * and enabled; Up and Down (setupActions), or the mouse moving over a row, move the selection, and the mouse leaving
 * the menu keeps it. An entry validated runs its action at the end of update. By default the selected entry is
 * written "&gt; label &lt;" (style()).
 *
 * <p>The scene calls update once a tick, then display, and unload at its end. Main thread of the engine. Setters
 * return this menu.
 */
public final class TextMenu {
    // The rows by default, in lines of the font
    private static final float DEFAULT_SPACING = 1.5f;
    private static final EGUIState[] STATES = EGUIState.values();
    private static final InputAction[] NO_ACTION = new InputAction[0];

    private final WindowContext context;
    private final Camera2D camera;
    private final TextMenuModel model = new TextMenuModel();
    private final List<TextMenuEntry> entries = new ArrayList<>();

    // Read by update: the inputs of the window or of a player, the mouse or null
    private IInputs inputs;
    private MouseManager mouse;

    private InputAction actionUp, actionDown;
    private InputAction[] validateActions = NO_ACTION;
    private InputAction[] clickActions = NO_ACTION;
    // The validation actions then the clicks: those of the selected entry while the mouse is on it
    private InputAction[] pointedActions = NO_ACTION;
    private EInputState trigger = EInputState.Pressed;
    private final KeyRepeat repeatUp = new KeyRepeat();
    private final KeyRepeat repeatDown = new KeyRepeat();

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

    private SoundData moveSound, validateSound;
    private Consumer<TextMenuEntry> selectionListener;
    // The selection the listener knows, from the first update
    private TextMenuEntry reportedSelection;
    private boolean updated;
    private TextMenuEntry activated;

    /** A menu drawn with the screen camera of the current view: virtual pixels. */
    public TextMenu(WindowContext context) {
        this(context, Views.current().screenCamera2D());
    }

    /** A menu drawn with this camera: its position and its sizes in its units. */
    public TextMenu(WindowContext context, Camera2D camera) {
        this.context = Objects.requireNonNull(context, "context");
        this.camera = Objects.requireNonNull(camera, "camera");
        inputs = context.getInputManager();
        mouse = context.getMouseManager();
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
        button.setText(label).setTrigger(trigger);

        TextMenuEntry entry = new TextMenuEntry(this, model.add(), button, action);
        entries.add(entry);
        showSelection();
        return entry;
    }

    /** Every entry in the order they were added, the hidden ones too; unmodifiable. */
    public List<TextMenuEntry> entries() {
        return Collections.unmodifiableList(entries);
    }

    TextMenuModel model() { return model; }

    /** The selected entry, null only when none is both visible and enabled. */
    public TextMenuEntry selected() {
        return model.selected() < 0 ? null : entries.get(model.selected());
    }

    /**
     * Selects an entry of this menu, without the sound of a move; false if it is hidden or disabled (the selection
     * stays).
     */
    public boolean select(TextMenuEntry entry) {
        if (entry.index() >= entries.size() || entries.get(entry.index()) != entry)
            throw new IllegalArgumentException("The entry " + entry.label() + " is not of this menu");

        boolean selected = model.select(entry.index());
        showSelection();
        return selected;
    }

    /** The entry validated by the last update, null for none. */
    public TextMenuEntry activated() {
        return activated;
    }

    // The states of the entries after a change of the selection by the code, until the next update
    void showSelection() {
        for (TextMenuEntry entry : entries)
            entry.button().showSelected(entry.index() == model.selected());
    }

    // ---- Inputs ----

    /**
     * The actions that move the selection (held: they repeat, setKeyRepeat; null for none) and those that validate the
     * selected entry wherever the mouse is. The clicks are given to setClickActions.
     */
    public TextMenu setupActions(InputAction up, InputAction down, InputAction... validate) {
        actionUp = up;
        actionDown = down;
        validateActions = validate.clone();
        joinActions();
        return this;
    }

    /** The actions (left click) that validate the entry under the mouse, nothing beside the rows. */
    public TextMenu setClickActions(InputAction... clicks) {
        clickActions = clicks.clone();
        joinActions();
        return this;
    }

    private void joinActions() {
        pointedActions = new InputAction[validateActions.length + clickActions.length];
        System.arraycopy(validateActions, 0, pointedActions, 0, validateActions.length);
        System.arraycopy(clickActions, 0, pointedActions, validateActions.length, clickActions.length);
    }

    /** Moment of the input that validates an entry: Pressed (default) or Released. */
    public TextMenu setTrigger(EInputState trigger) {
        this.trigger = GUI.checkTrigger(trigger);
        for (TextMenuEntry entry : entries)
            entry.button().setTrigger(trigger);
        return this;
    }

    /** Where the actions are read: the inputs of the window by default, or those of one player (IInputManager.player). */
    public TextMenu setInputs(IInputs inputs) {
        this.inputs = Objects.requireNonNull(inputs, "inputs");
        repeatUp.reset();
        repeatDown.reset();
        return this;
    }

    /** The mouse that moves the selection: the one of the window by default, null for a menu without mouse. */
    public TextMenu setMouse(MouseManager mouse) {
        this.mouse = mouse;
        return this;
    }

    /**
     * Up and Down held move the selection again: after the delay, then at each interval, in seconds; by default as the
     * keyboard of the system types ({@link KeyRepeat}).
     */
    public TextMenu setKeyRepeat(float delay, float interval) {
        repeatUp.setRepeat(delay, interval);
        repeatDown.setRepeat(delay, interval);
        return this;
    }

    /** Whether Up on the first entry goes to the last one, and Down back; true by default. */
    public TextMenu setLooping(boolean looping) {
        model.setLooping(looping);
        return this;
    }

    // ---- Sounds and listener ----

    /**
     * The sound played when an action or the mouse moves the selection, null for none (the default). The menu does not
     * load it: it belongs to a batch of the scene.
     */
    public TextMenu setMoveSound(SoundData sound) {
        moveSound = sound;
        return this;
    }

    /** The sound played when an entry is validated, null for none (the default); loaded by a batch of the scene. */
    public TextMenu setValidateSound(SoundData sound) {
        validateSound = sound;
        return this;
    }

    /**
     * Told the selected entry when it is no longer the same, whatever changed it (null when none can be selected): a
     * text of help, a vibration. Called at the end of update, before the action; not for the entry selected when the
     * menu opens (selected()). One listener, null for none.
     */
    public TextMenu onSelectionChanged(Consumer<TextMenuEntry> listener) {
        selectionListener = listener;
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
     * the widest label shown, with its decoration and the padding of the style, and the height of the spacing.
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

    // The rectangles of the rows shown, from the position, the font and the style of now: these can change at any time
    // (a font loaded, a style shared), so it is done at each update and display, without allocation
    private void layout() {
        if (entries.isEmpty())
            return;

        float step = spacing > 0 ? spacing : entries.get(0).button().text().lineHeight() * DEFAULT_SPACING;
        float height = rowHeight > 0 ? rowHeight : step;
        float width = rowWidth > 0 ? rowWidth : widestRow();
        float left = columnLeft(width);

        // Of the entries shown, but the first: its row is at the position of the menu
        float spaces = 0;
        for (TextMenuEntry entry : entries) {
            int row = model.row(entry.index());
            if (row < 0)
                continue;
            if (row > 0)
                spaces += entry.spaceBefore();
            entry.button().setPosition(left, y + row * step + spaces - height * 0.5f).setSize(width, height);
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
            if (!entry.isVisible())
                continue;
            Text text = entry.button().text();
            float decoration = 0;
            for (EGUIState state : STATES)
                decoration = Math.max(decoration, text.measureWidth(style.textPrefix(state))
                        + text.measureWidth(style.textSuffix(state)));
            widest = Math.max(widest, text.measureWidth(entry.label()) + decoration);
        }

        if (style.icon() != null && style.iconPlace() == EIconPlace.LEFT)
            widest += style.iconWidth() + style.iconGap();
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
        activated = null;
        if (!updated) {
            reportedSelection = selected();
            updated = true;
        }

        layout();
        int before = model.selected();
        moveByActions(seconds);
        boolean pointed = moveByMouse();
        boolean moved = model.selected() != before;

        TextMenuEntry selected = selected();
        for (TextMenuEntry entry : entries) {
            if (!entry.isVisible())
                continue;
            if (entry == selected) {
                entry.button().forceSelect(true);
                entry.button().update(inputs, pointed ? pointedActions : validateActions);
            } else {
                // Not even under the mouse: only the selected entry is shown so
                entry.button().forceUnselect(true);
                entry.button().update(inputs);
            }
        }
        if (selected != null && selected.button().isActivated())
            activated = selected;

        if (moved)
            play(moveSound);
        if (activated != null)
            play(validateSound);

        // Read before the calls to the game: nothing of the menu is touched after the last one
        Runnable action = activated == null ? null : activated.action();
        boolean changed = selected != reportedSelection;
        reportedSelection = selected;
        if (changed && selectionListener != null)
            selectionListener.accept(selected);
        if (action != null)
            action.run();
    }

    private void moveByActions(float seconds) {
        if (actionDown != null) {
            for (int steps = steps(repeatDown, actionDown, seconds); steps > 0; --steps)
                model.move(1);
        }
        if (actionUp != null) {
            for (int steps = steps(repeatUp, actionUp, seconds); steps > 0; --steps)
                model.move(-1);
        }
    }

    private int steps(KeyRepeat repeat, InputAction action, float seconds) {
        return repeat.update(inputs.inputPressed(action), inputs.getState(action), seconds);
    }

    // The mouse moving over a row, or a click on it, selects it; true if the mouse is on the selected row
    private boolean moveByMouse() {
        if (mouse == null)
            return false;

        Vector2f position = mouse.pos();
        // At rest, the mouse leaves the selection to the keyboard
        boolean chooses = !position.equals(mouse.oldPos()) || isClicked();
        int under = entryAt(camera.transformPosition(position));
        if (under < 0)
            return false;
        if (chooses)
            model.select(under);
        return under == model.selected();
    }

    private boolean isClicked() {
        for (InputAction click : clickActions) {
            if (inputs.inputPressed(click) || inputs.isInput(click, trigger))
                return true;
        }
        return false;
    }

    // The entry whose row holds this point (units of the camera), -1 for none
    private int entryAt(Vector2f point) {
        for (TextMenuEntry entry : entries) {
            Button button = entry.button();
            if (entry.isVisible() && Button.Contains(button.getX(), button.getY(), button.getWidth(),
                    button.getHeight(), point.x, point.y))
                return entry.index();
        }
        return -1;
    }

    private void play(SoundData sound) {
        if (sound != null)
            context.getContext().engine().sound().playOnce(sound);
    }

    /** Draws the visible entries. */
    public void display() {
        layout();
        for (TextMenuEntry entry : entries) {
            if (entry.isVisible())
                entry.button().display();
        }
    }

    /** Unloads the texts and the style by default; a style given stays (its owner unloads it), as the sounds. */
    public void unload() {
        for (TextMenuEntry entry : entries)
            entry.button().unload();
        if (ownStyle != null)
            ownStyle.unload();
    }
}
