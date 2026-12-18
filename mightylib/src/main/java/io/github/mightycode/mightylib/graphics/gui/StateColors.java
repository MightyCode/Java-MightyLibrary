package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Objects;

// One color per state of a GUI element: a state without its own color takes the NORMAL one, DISABLED the NORMAL one
// faded (half its alpha). Colors copied when given; get gives a color that must not be changed.
final class StateColors {
    // Alpha of the NORMAL color kept for a DISABLED state without its own color
    static final float DISABLED_FADE = 0.5f;

    private final Color4f[] colors = new Color4f[EGUIState.values().length];
    private final Color4f faded = new Color4f();

    StateColors(Color4f normal) {
        set(EGUIState.NORMAL, normal);
    }

    // null removes the color of the state (not of NORMAL)
    void set(EGUIState state, Color4f color) {
        if (state == EGUIState.NORMAL) {
            colors[state.ordinal()] = Objects.requireNonNull(color, "the NORMAL color").copy();
            updateFaded();
            return;
        }

        colors[state.ordinal()] = color == null ? null : color.copy();
    }

    Color4f get(EGUIState state) {
        Color4f color = colors[state.ordinal()];
        if (color != null)
            return color;

        return state == EGUIState.DISABLED ? faded : colors[EGUIState.NORMAL.ordinal()];
    }

    private void updateFaded() {
        Color4f normal = colors[EGUIState.NORMAL.ordinal()];
        faded.set(normal.x, normal.y, normal.z, normal.w * DISABLED_FADE);
    }
}
