package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * An entry of a TextMenu, made by its add: its label, its icons, its action, and whether it is enabled and visible,
 * all of them changeable at any time. Setters return this entry.
 */
public final class TextMenuEntry {
    private final Button button;
    private Runnable action;
    private float spaceBefore;

    TextMenuEntry(Button button, Runnable action) {
        this.button = button;
        this.action = action;
    }

    Button button() { return button; }

    Runnable action() { return action; }

    /** The text given to setLabel, without the decoration of the style. */
    public String label() {
        return button.label();
    }

    /** Changes the text; the rows of the menu follow its width, unless their size was given (TextMenu.setRowSize). */
    public TextMenuEntry setLabel(String label) {
        button.setText(Objects.requireNonNull(label, "label"));
        return this;
    }

    /**
     * A picture before the text of this entry alone (a padlock), null for none (the default). It is drawn in the state
     * of the entry, at this size in units of the camera of the menu, at the gap of the style (ButtonStyle.setIconGap)
     * from the text and its widest decoration: the selection does not move it. The text and its pictures are aligned
     * together. The menu does not unload it: the same one may be on several entries.
     */
    public TextMenuEntry setIconBefore(IGUIDrawable icon, float width, float height) {
        button.setIconBefore(icon, width, height);
        return this;
    }

    /** The same as {@link #setIconBefore}, after the text (a star); an entry may have both. */
    public TextMenuEntry setIconAfter(IGUIDrawable icon, float width, float height) {
        button.setIconAfter(icon, width, height);
        return this;
    }

    /** What the entry does once validated, at the end of the update of the menu; null for nothing. */
    public TextMenuEntry setAction(Runnable action) {
        this.action = action;
        return this;
    }

    /**
     * Told Left or Right while this entry is the selected one, at the press then while it is held
     * ({@link TextMenu#setSideKeyRepeat}): to change the value its label shows ("Level: Easy"), with setLabel. Called
     * during the update of the menu, without sound; it can unload the menu. A click or a validation still runs the
     * action of the entry. One listener, null for none (the default).
     */
    public TextMenuEntry onSide(Consumer<EDirection> listener) {
        button.onSide(listener);
        return this;
    }

    /**
     * A disabled entry is shown so (DISABLED) and skipped by the selection; the selection leaves it for the next one
     * that can be selected, else the previous one.
     */
    public TextMenuEntry setEnabled(boolean enabled) {
        button.setEnabled(enabled);
        return this;
    }

    public boolean isEnabled() {
        return button.isEnabled();
    }

    /** A hidden entry leaves no hole in the column; the selection leaves it as it leaves a disabled one. */
    public TextMenuEntry setVisible(boolean visible) {
        button.setVisible(visible);
        return this;
    }

    public boolean isVisible() {
        return button.isVisible();
    }

    /**
     * Space added above the entry, in units of the camera of the menu, to set it apart from those before it; 0 by
     * default. Ignored while it is the first one shown.
     */
    public TextMenuEntry setSpaceBefore(float space) {
        spaceBefore = Math.max(0, space);
        return this;
    }

    public float spaceBefore() {
        return spaceBefore;
    }

    /** HOVERED when it is the selected entry, PRESSED while it is being validated, else NORMAL or DISABLED. */
    public EGUIState state() {
        return button.state();
    }
}
