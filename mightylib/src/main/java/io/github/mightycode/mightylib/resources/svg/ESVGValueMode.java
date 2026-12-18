package io.github.mightycode.mightylib.resources.svg;

/** How the values of an animation of an SVG file act on the value below it. */
public enum ESVGValueMode {
    /** The values ({@code values}, or {@code from} and {@code to}, or {@code from} and {@code from + by}). */
    VALUES,
    /** One value, reached from the value below the animation ({@code to} alone). */
    TO,
    /** Two values, 0 and {@code by}, added to the value below the animation ({@code by} alone). */
    BY
}
