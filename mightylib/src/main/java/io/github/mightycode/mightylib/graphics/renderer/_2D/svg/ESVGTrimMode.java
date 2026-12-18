package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

/**
 * How the trim of a handle set on a group cuts the strokes of its shapes ({@link SVGElementState#setTrimMode}).
 */
public enum ESVGTrimMode {
    /**
     * The strokes of the group end to end, in the order of the document, their lengths measured in the user units of
     * the file: the group draws itself shape after shape. The default.
     */
    SEQUENCE,
    /** Each stroke cut at the same fractions of its own length: every shape of the group draws itself at once. */
    EACH
}
