package io.github.mightycode.mightylib.graphics.gui;

/**
 * State of a GUI element at this tick, computed by {@link GUI#update}: what its drawing shows.
 */
public enum EGUIState {
    /** Enabled, neither under the mouse nor selected. */
    NORMAL,
    /** Under the mouse, or selected by the keyboard or a gamepad. */
    HOVERED,
    /** Hovered while one of its activation actions is held. */
    PRESSED,
    /** Disabled ({@link GUI#setEnabled}): never hovered nor activated. */
    DISABLED
}
