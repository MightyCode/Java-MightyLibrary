package io.github.mightycode.mightylib.inputs;

import io.github.mightycode.mightylib.registry.Identifier;

/**
 * The actions of the menus, declared by the engine for the keyboard, the mouse and the gamepads: a group of elements
 * of interface reads them unless it is given others. Hidden while someone holds the focus of the inputs (a text field
 * being typed in, the console), as the actions of the game. A plugin changes their keys with
 * registry.inputs().replace.
 */
public final class MenuActions {
    /** Up arrow, directional pad or left stick up. */
    public static final InputAction UP = Of("up");
    /** Down arrow, directional pad or left stick down. */
    public static final InputAction DOWN = Of("down");
    /** Left arrow, directional pad or left stick to the left. */
    public static final InputAction LEFT = Of("left");
    /** Right arrow, directional pad or left stick to the right. */
    public static final InputAction RIGHT = Of("right");
    /** Enter (keypad too), Space, or the south button of a gamepad. */
    public static final InputAction VALIDATE = Of("validate");
    /** Escape, or the east button of a gamepad. */
    public static final InputAction BACK = Of("back");
    /** Escape, or Start: opens and closes the pause screen of a scene (ScreenStack.setPauseScreen). */
    public static final InputAction PAUSE = Of("pause");
    /** Tab; also on while Shift is held with it: read {@link #PREVIOUS} first. */
    public static final InputAction NEXT = Of("next");
    /** Shift and Tab. */
    public static final InputAction PREVIOUS = Of("previous");
    /** Page Up, or the left shoulder button: the page before, the tab at the left. */
    public static final InputAction PREVIOUS_PAGE = Of("previous_page");
    /** Page Down, or the right shoulder button: the page after, the tab at the right. */
    public static final InputAction NEXT_PAGE = Of("next_page");
    /** Delete, Backspace, or the west button of a gamepad: empties what is selected, an input of the player. */
    public static final InputAction CLEAR = Of("clear");
    /** Left click. */
    public static final InputAction CLICK = Of("click");

    private MenuActions() {}

    private static InputAction Of(String name) {
        return InputAction.of(Identifier.of(Identifier.ENGINE_NAMESPACE, "menu/" + name));
    }
}
