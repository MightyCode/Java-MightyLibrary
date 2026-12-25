package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The flash of a renderer without GL: its amount limited, its color copied, the uniform and the vertices equal
class FlashValueTest {
    private final FlashValue flash = new FlashValue();

    private Vector4f uniform() {
        return flash.uniform().getObjectTyped(Vector4f.class);
    }

    @Test
    void theAmountIsLimitedToZeroAndOne() {
        assertEquals(0, flash.rgba());
        assertEquals(new Vector4f(0f), uniform(), "a renderer that never flashed");
        flash.set(new Color4f(1f, 0f, 1f, 1f), 7f);
        assertEquals(0xFF00FFFF, flash.rgba());
        flash.set(new Color4f(1f, 0f, 1f, 1f), Float.POSITIVE_INFINITY);
        assertEquals(0xFF00FFFF, flash.rgba());
        flash.set(new Color4f(1f, 0f, 1f, 1f), 0.5f);
        assertEquals(0xFF00FF80, flash.rgba());
        flash.set(new Color4f(1f, 0f, 1f, 1f), -3f);
        assertEquals(0, flash.rgba());
        assertEquals(new Vector4f(0f), uniform());
    }

    // Refused: the flash before is kept
    @Test
    void anAmountThatIsNotANumberOrNoColorIsRefused() {
        flash.set(new Color4f(1f, 1f, 1f, 1f), 1f);
        assertThrows(IllegalArgumentException.class, () -> flash.set(new Color4f(0f, 0f, 0f, 1f), Float.NaN));
        assertThrows(NullPointerException.class, () -> flash.set(null, 1f));
        assertEquals(0xFFFFFFFF, flash.rgba());
    }

    // The color may change after the call; its alpha is not the amount
    @Test
    void theColorIsCopiedAndItsAlphaIgnored() {
        Color4f color = new Color4f(1f, 0f, 0f, 0f);
        flash.set(color, 1f);
        color.setG(1f);
        assertEquals(0xFF0000FF, flash.rgba());
        assertEquals(new Vector4f(1f, 0f, 0f, 1f), uniform());
    }

    // A draw alone reads the bytes of a batched one: the same picture
    @Test
    void theUniformHoldsTheBytesOfTheVertices() {
        flash.set(new Color4f(0.3f, 0.6f, 0.9f, 1f), 0.25f);
        int rgba = flash.rgba();
        assertEquals(new Vector4f((rgba >>> 24) / 255f, ((rgba >> 16) & 0xFF) / 255f, ((rgba >> 8) & 0xFF) / 255f,
                (rgba & 0xFF) / 255f), uniform());
        assertEquals(64, rgba & 0xFF);
    }

    // The version of the uniform changes with the flash only
    @Test
    void clearIsNoFlash() {
        flash.set(new Color4f(1f, 1f, 1f, 1f), 1f);
        int version = flash.uniform().version();
        flash.set(new Color4f(1f, 1f, 1f, 1f), 1f);
        assertEquals(version, flash.uniform().version());
        flash.clear();
        assertNotEquals(version, flash.uniform().version());
        assertEquals(0, flash.rgba());
        assertEquals(new Vector4f(0f), uniform());
    }
}
