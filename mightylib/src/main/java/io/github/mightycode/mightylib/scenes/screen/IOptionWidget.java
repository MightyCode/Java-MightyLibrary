package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.options.IOptionValues;

/**
 * What shows and changes the value of one option in a screen of options (a check box, a slider), made for its type of
 * values by an {@link IOptionWidgetFactory}. The screen draws the name of the option beside it. Main thread.
 */
public interface IOptionWidget<T> {
    /**
     * The element the player selects, always the same: the screen adds it to its group, which draws and unloads it,
     * and disables it while the option has no effect.
     */
    GUI element();

    /** Gives the element its rectangle, by its top left corner, in units of its camera; again when it scrolls. */
    void place(float x, float y, float width, float height);

    /**
     * Shows a value, without telling a change: at the opening, then each time an option changes.
     * @param values the other options as the player sees them, for the choices that depend on them; the same object at
     *               each call
     */
    void show(T value, IOptionValues values);

    /**
     * Whether the element writes the text of the value itself, true by default; else the screen writes it at its right,
     * as for a slider. Read once.
     */
    default boolean showsText() { return true; }

    /**
     * Whether it only shows the value, false by default: the screen keeps its element disabled. So is the widget of a
     * type of values without any ({@link OptionWidgetLook#widget}). Always the same answer.
     */
    default boolean isReadOnly() { return false; }

    /** Releases what the element does not unload itself; nothing by default. */
    default void unload() {
        // The element unloads its own renderers
    }
}
