package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The colors of a text by state, given or deduced from the normal one
class ButtonStyleTest {
    private static final float EPSILON = 1e-6f;
    private static final Color4f WHITE = new Color4f(1, 1, 1, 1);
    private static final Color4f RED = new Color4f(1, 0, 0, 1);

    private static void assertColor(float r, float g, float b, float a, Color4f color) {
        assertEquals(r, color.x, EPSILON, color.toString());
        assertEquals(g, color.y, EPSILON, color.toString());
        assertEquals(b, color.z, EPSILON, color.toString());
        assertEquals(a, color.w, EPSILON, color.toString());
    }

    private static void assertSelected(float r, float g, float b, float a, ButtonStyle style) {
        assertColor(r, g, b, a, style.textColor(EGUIState.HOVERED));
        assertColor(r, g, b, a, style.textColor(EGUIState.PRESSED));
    }

    @Test
    void theColorOfAPlainTextSelectedIsSeenOnTheSameBackground() {
        ButtonStyle style = ButtonStyle.textOnly();
        assertEquals(new Color4f(0.3f), style.textColor(EGUIState.HOVERED), "as it always was for a black text");
        assertEquals(new Color4f(0.3f), style.textColor(EGUIState.PRESSED));

        // Given after: a white text on a dark background
        style.setTextColor(EGUIState.NORMAL, WHITE);
        assertSelected(0.7f, 0.7f, 0.7f, 1, style);
        assertEquals(WHITE, style.textColor(EGUIState.NORMAL));

        // Red and blue are dark, yellow is light; the opacity stays
        style.setTextColor(EGUIState.NORMAL, new Color4f(1, 0, 0, 0.5f));
        assertSelected(1, 0.3f, 0.3f, 0.5f, style);
        style.setTextColor(EGUIState.NORMAL, new Color4f(1, 1, 0, 0.8f));
        assertSelected(0.7f, 0.7f, 0, 0.8f, style);
        assertColor(1, 1, 0, 0.4f, style.textColor(EGUIState.DISABLED));
    }

    @Test
    void aColorGivenOrRemovedWinsOverTheDeducedOne() {
        ButtonStyle style = ButtonStyle.textOnly().setTextColor(EGUIState.HOVERED, RED)
                .setTextColor(EGUIState.PRESSED, null).setTextColor(EGUIState.NORMAL, WHITE);
        assertEquals(RED, style.textColor(EGUIState.HOVERED));
        assertEquals(WHITE, style.textColor(EGUIState.PRESSED), "that of the text");

        style.setTextColor(EGUIState.HOVERED, null);
        assertEquals(WHITE, style.textColor(EGUIState.HOVERED), "not deduced again");
    }

    @Test
    void aStyleOfTheGameDeducesNothing() {
        ButtonStyle style = new ButtonStyle().setTextColor(EGUIState.NORMAL, RED);
        assertEquals(RED, style.textColor(EGUIState.HOVERED));
        assertEquals(RED, style.textColor(EGUIState.PRESSED));
    }
}
