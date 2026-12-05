package io.github.mightycode.mightylib.resources.svg;

/**
 * Color of a gradient beyond its ends ({@code spreadMethod}).
 */
public enum ESVGSpread {
    /** The color of the nearest end (the default). */
    PAD,
    /** The gradient repeated, every other copy mirrored. */
    REFLECT,
    /** The gradient repeated. */
    REPEAT
}
