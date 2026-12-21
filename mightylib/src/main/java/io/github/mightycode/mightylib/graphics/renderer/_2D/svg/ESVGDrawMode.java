package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

/**
 * How an {@link SVGRenderer} draws its file: in vector at each draw, or through an image of the file made in a texture
 * at the size drawn on screen, then drawn as a sprite.
 */
public enum ESVGDrawMode {
    /** Its shapes drawn at each draw (the default): exact at any zoom, a group's opacity multiplied into each shape. */
    VECTOR,
    /**
     * An image of the file made into a texture shared by the renderers of the file at that size, then drawn as one
     * textured quad: the group opacities exact where their shapes overlap; drawn in vector until the image is made, and while
     * the file is too large on screen for an image ({@link SVGRenderer#setDrawMode}).
     */
    TEXTURE
}
