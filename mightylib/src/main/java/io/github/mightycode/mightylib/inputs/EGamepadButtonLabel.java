package io.github.mightycode.mightylib.inputs;

/**
 * What is printed on a face button of a gamepad ({@code Gamepad.buttonLabel}): the same position has another label
 * from one model to another (the bottom button is A on an Xbox pad, B on a Nintendo pad, a cross on a PlayStation
 * pad). {@link #UNKNOWN} for a button that is not a face button, or a model without labels.
 */
public enum EGamepadButtonLabel {
    // Order of SDL_GamepadButtonLabel, so that the SDL source copies its values
    UNKNOWN,
    A,
    B,
    X,
    Y,
    CROSS,
    CIRCLE,
    SQUARE,
    TRIANGLE
}
