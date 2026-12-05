package io.github.mightycode.mightylib.resources.svg;

/**
 * Kind of an {@link SVGPaint}.
 */
public enum ESVGPaintType {
    /** Nothing painted. */
    NONE,
    /** A color of the file. */
    COLOR,
    /** The color given to the renderer, else the {@code color} property of the node ({@link SVGStyle#color()}). */
    CURRENT_COLOR,
    /** A linear or radial gradient ({@link SVGPaint#gradient()}). */
    GRADIENT
}
