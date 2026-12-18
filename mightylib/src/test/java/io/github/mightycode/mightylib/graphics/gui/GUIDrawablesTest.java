package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The choices of the drawings of the GUI by state, and where a texture is drawn, without GL
class GUIDrawablesTest {
    private static final float EPSILON = 1e-6f;
    private static final Color4f RED = new Color4f(1, 0, 0, 1);
    private static final Color4f GREEN = new Color4f(0, 1, 0, 1);
    private static final Color4f BLUE = new Color4f(0, 0, 1, 0.8f);

    @Test
    void aStateWithoutItsColorTakesTheNormalOne() {
        ColorDrawable drawable = new ColorDrawable(RED).setColor(EGUIState.HOVERED, GREEN);

        assertEquals(RED, drawable.color(EGUIState.NORMAL));
        assertEquals(GREEN, drawable.color(EGUIState.HOVERED));
        assertEquals(RED, drawable.color(EGUIState.PRESSED));
    }

    @Test
    void disabledWithoutItsColorIsTheNormalOneFaded() {
        ColorDrawable drawable = new ColorDrawable(BLUE);

        assertEquals(new Color4f(0, 0, 1, 0.4f), drawable.color(EGUIState.DISABLED));
        drawable.setColor(EGUIState.DISABLED, GREEN);
        assertEquals(GREEN, drawable.color(EGUIState.DISABLED));
        drawable.setColor(EGUIState.DISABLED, null);
        assertEquals(0.4f, drawable.color(EGUIState.DISABLED).w, EPSILON);
    }

    @Test
    void theColorsAreCopied() {
        Color4f color = RED.copy();
        ColorDrawable drawable = new ColorDrawable(color);
        color.set(0, 0, 0, 0);

        assertEquals(RED, drawable.color(EGUIState.NORMAL));
    }

    @Test
    void theNormalColorCantBeRemoved() {
        assertThrows(NullPointerException.class, () -> new ColorDrawable(RED).setColor(EGUIState.NORMAL, null));
    }

    @Test
    void aTextureIsWhiteByDefaultAndFadedWhenDisabled() {
        TextureDrawable drawable = new TextureDrawable("button").setTint(EGUIState.PRESSED, GREEN);

        assertEquals(new Color4f(1, 1, 1, 1), drawable.tint(EGUIState.HOVERED));
        assertEquals(GREEN, drawable.tint(EGUIState.PRESSED));
        assertEquals(new Color4f(1, 1, 1, 0.5f), drawable.tint(EGUIState.DISABLED));
    }

    @Test
    void aTextureIsStretchedByDefault() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").layout(slice, 10, 20, 100, 30, 16, 16);

        assertEquals(1, slice.count());
        assertEquals(10, slice.left(0), EPSILON);
        assertEquals(110, slice.right(0), EPSILON);
        assertEquals(50, slice.bottom(0), EPSILON);
        assertEquals(1, slice.uRight(0), EPSILON);
    }

    @Test
    void aUniformTextureIsFittedAndCentered() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").setRegion(0, 0, 16, 8).setUniform(true).layout(slice, 0, 0, 100, 100, 32, 32);

        assertEquals(1, slice.count());
        assertEquals(0, slice.left(0), EPSILON);
        assertEquals(25, slice.top(0), EPSILON);
        assertEquals(100, slice.right(0), EPSILON);
        assertEquals(75, slice.bottom(0), EPSILON);
        assertEquals(0.5f, slice.uRight(0), EPSILON);
        assertEquals(0.25f, slice.vBottom(0), EPSILON);
    }

    @Test
    void aNineSliceKeepsItsCornersAtTheirPixelsTimesTheScale() {
        NineSlice slice = new NineSlice();
        new TextureDrawable("t").setRegion(16, 0, 16, 16).setNineSlice(4, 4, 4, 4).setCornerScale(2)
                .layout(slice, 0, 0, 80, 40, 64, 16);

        assertEquals(9, slice.count());
        assertEquals(8, slice.right(0), EPSILON);
        assertEquals(8, slice.bottom(0), EPSILON);
        assertEquals(0.25f, slice.uLeft(0), EPSILON);
        assertEquals(20f / 64f, slice.uRight(0), EPSILON);
        assertEquals(72, slice.left(8), EPSILON);
        assertEquals(0.5f, slice.uRight(8), EPSILON);
    }

    @Test
    void anEmptyRegionOrCornerScaleIsRefused() {
        TextureDrawable drawable = new TextureDrawable("t");

        assertThrows(IllegalArgumentException.class, () -> drawable.setRegion(0, 0, 0, 16));
        assertThrows(IllegalArgumentException.class, () -> drawable.setCornerScale(0));
    }
}
