package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Objects;

// One color per state of a GUI element: a state without its own color takes the NORMAL one, DISABLED the NORMAL one
// faded (half its alpha). HOVERED and PRESSED may take the NORMAL one brought nearer to the middle instead (deduce).
// Colors copied when given; get gives a color that must not be changed.
final class StateColors {
    // Alpha of the NORMAL color kept for a DISABLED state without its own color
    static final float DISABLED_FADE = 0.5f;

    // Of the way from the NORMAL color to white when it is dark, to black when it is light
    static final float SELECTED_SHIFT = 0.3f;
    private static final float LIGHT = 0.5f;

    private final Color4f[] colors = new Color4f[EGUIState.values().length];
    private final Color4f faded = new Color4f();
    // The color of the states below, null while none was ever asked for
    private Color4f shifted;
    private final boolean[] deduced = new boolean[EGUIState.values().length];

    StateColors(Color4f normal) {
        set(EGUIState.NORMAL, normal);
    }

    // The state takes a color that is seen on what the NORMAL one is seen on, and follows it, until set is called for it
    void deduce(EGUIState state) {
        if (shifted == null)
            shifted = new Color4f();
        deduced[state.ordinal()] = true;
        updateShifted();
    }

    // null removes the color of the state (not of NORMAL), the deduced one too
    void set(EGUIState state, Color4f color) {
        if (state == EGUIState.NORMAL) {
            colors[state.ordinal()] = Objects.requireNonNull(color, "the NORMAL color").copy();
            updateFaded();
            updateShifted();
            return;
        }

        deduced[state.ordinal()] = false;
        colors[state.ordinal()] = color == null ? null : color.copy();
    }

    Color4f get(EGUIState state) {
        Color4f color = colors[state.ordinal()];
        if (color != null)
            return color;
        if (deduced[state.ordinal()])
            return shifted;

        return state == EGUIState.DISABLED ? faded : colors[EGUIState.NORMAL.ordinal()];
    }

    private void updateFaded() {
        Color4f normal = colors[EGUIState.NORMAL.ordinal()];
        faded.set(normal.x, normal.y, normal.z, normal.w * DISABLED_FADE);
    }

    private void updateShifted() {
        if (shifted == null)
            return;

        Color4f normal = colors[EGUIState.NORMAL.ordinal()];
        float luminance = 0.2126f * normal.x + 0.7152f * normal.y + 0.0722f * normal.z;
        float target = luminance < LIGHT ? 1 : 0;
        shifted.set(normal.x + (target - normal.x) * SELECTED_SHIFT, normal.y + (target - normal.y) * SELECTED_SHIFT,
                normal.z + (target - normal.z) * SELECTED_SHIFT, normal.w);
    }
}
