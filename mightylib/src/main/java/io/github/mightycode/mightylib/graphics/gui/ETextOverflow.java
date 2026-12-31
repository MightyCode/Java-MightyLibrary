package io.github.mightycode.mightylib.graphics.gui;

/** What a button does with a label wider than the room it has: its content, less its icon and its decoration. */
public enum ETextOverflow {
    /** Written whole, past the sides of the button. */
    VISIBLE,
    /** Cut, "..." at its end. */
    ELLIPSIS,
    /**
     * On several lines, broken at the spaces (a word wider than the room is cut); the height of the button does not
     * follow.
     */
    WRAP
}
