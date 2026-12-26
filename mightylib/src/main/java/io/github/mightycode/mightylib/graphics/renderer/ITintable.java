package io.github.mightycode.mightylib.graphics.renderer;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * What can be tinted: a drawing whose colors are multiplied by one (a poisoned character turns green). Implemented by
 * the renderers of the engine that draw a texture or a file (RectangleRenderer, Animation2DRenderer,
 * RepeatedImageRenderer, SVGRenderer) and by any renderer of a game; {@code SpriteComponent.setColor} gives it the
 * color of an entity.
 */
public interface ITintable {
    /**
     * Multiplies the colors of the drawing, its transparency included.
     * @param color in sRGB, white: unchanged; not kept: copy it
     */
    ITintable setTint(Color4f color);
}
