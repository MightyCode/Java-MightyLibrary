package io.github.mightycode.mightylib.resources.svg;

/**
 * Space of the coordinates of a gradient ({@code gradientUnits}) or a clip path ({@code clipPathUnits}).
 */
public enum ESVGUnits {
    /** User units of the element that uses it. */
    USER_SPACE_ON_USE,
    /** Fractions of the bounding box of the element that uses it: (0, 0) its top left corner, (1, 1) the bottom right. */
    OBJECT_BOUNDING_BOX
}
