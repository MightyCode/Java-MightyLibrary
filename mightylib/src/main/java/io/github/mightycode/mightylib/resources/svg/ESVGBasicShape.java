package io.github.mightycode.mightylib.resources.svg;

/** The basic shapes of SVG, each already a path in the tree ({@link SVGShape#basicShape()}). */
public enum ESVGBasicShape {
    /** {@code <rect>}: x, y, width, height, rx, ry. */
    RECT,
    /** {@code <circle>}: cx, cy, r. */
    CIRCLE,
    /** {@code <ellipse>}: cx, cy, rx, ry. */
    ELLIPSE,
    /** {@code <line>}: x1, y1, x2, y2. */
    LINE,
    /** {@code <polyline>}: its points only, no length. */
    POLYLINE,
    /** {@code <polygon>}: its points only, no length. */
    POLYGON
}
