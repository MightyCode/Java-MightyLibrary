package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.gui.GUI;
import io.github.mightycode.mightylib.main.IView;

import java.util.List;

/**
 * A line of a screen of options made by an {@link IOptionBlock}: elements side by side, with what is drawn beside them.
 * The screen adds them to its group, which draws and unloads them, and makes its line scroll as one. Main thread.
 */
public interface IOptionRow {
    /**
     * Its elements from left to right, one at least, always the same ones: a line that only shows something (a heading)
     * has one that is never enabled. The row enables and disables them itself.
     */
    List<? extends GUI> elements();

    /** The height it takes when it is this wide, in units of the camera of its elements. Read once, before {@link #place}. */
    float height(float width);

    /** Gives the row its rectangle, by its top left corner, of the height it asked for; again when it scrolls. */
    void place(float x, float y, float width, float height);

    /**
     * Draws what is beside its elements (a label), before them, with the screen camera of the current view
     * ({@link IView#screenCamera2D}); nothing by default. The screen shows itself which row and which element are
     * selected. Not called while the row is out of view.
     */
    default void display() {
        // Its elements draw themselves
    }

    /** What the player reads while this element of the row is selected, asked at each tick; empty by default. */
    default String description(GUI element) { return ""; }

    /**
     * What the row is about (its option), equal in the row made again for the same thing: the selection stays on it.
     * Null for none, the default.
     */
    default Object key() { return null; }

    /** Releases what its elements do not unload themselves; nothing by default. */
    default void unload() {
        // The elements unload their own renderers
    }
}
