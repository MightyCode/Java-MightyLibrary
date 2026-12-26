package io.github.mightycode.mightylib.inputs;

/**
 * What is printed on a face button of a gamepad ({@code Gamepad.buttonLabel}): the same position has another label
 * from one model to another (the bottom button is A on an Xbox pad, B on a Nintendo pad, a cross on a PlayStation
 * pad). {@link #UNKNOWN} for a button that is not a face button, or a model without labels.
 */
public enum EGamepadButtonLabel {
    // Order of SDL_GamepadButtonLabel, so that the SDL source copies its values
    UNKNOWN(""),
    A("A"),
    B("B"),
    X("X"),
    Y("Y"),
    CROSS("Cross"),
    CIRCLE("Circle"),
    SQUARE("Square"),
    TRIANGLE("Triangle");

    private final String text;

    EGamepadButtonLabel(String text) {
        this.text = text;
    }

    /**
     * Its English name for the player ("A", "Cross"), empty for {@link #UNKNOWN}: {@code Gamepad.buttonText} names
     * every button.
     */
    public String text() { return text; }
}
