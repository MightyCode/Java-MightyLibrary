package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * What can flash: a drawing mixed towards a color (a character hit turns white). Implemented by the sprites of the
 * engine (Animation2DRenderer, RectangleRenderer) and by any renderer of a game; given its flash over time by
 * SpriteFlash or by the FlashComponent of an entity.
 */
public interface IFlashable {
    /**
     * Mixes the drawing towards a color, its transparency kept.
     * @param color in sRGB, its alpha ignored; not kept: copy it
     * @param amount from 0 (the drawing unchanged) to 1 (the color alone)
     */
    void setFlash(Color4f color, float amount);

    /** Back to the drawing unchanged. */
    void clearFlash();
}
