package io.github.mightycode.mightylib.resources.svg;

/** When an animation of an SVG file may begin again ({@code restart}). */
public enum ESVGRestart {
    /** At any begin, even while active. */
    ALWAYS,
    /** Only at a begin that comes while it is not active. */
    WHEN_NOT_ACTIVE,
    /** Never once it began. */
    NEVER
}
