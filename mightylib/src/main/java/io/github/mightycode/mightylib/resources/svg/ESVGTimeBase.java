package io.github.mightycode.mightylib.resources.svg;

/** What a begin or end time of an animation of an SVG file is measured from ({@link SVGTimeCondition}). */
public enum ESVGTimeBase {
    /** An offset from the start of the document. */
    OFFSET,
    /** The begin of another animation, plus an offset ({@code id.begin+1s}). */
    BEGIN_OF,
    /** The end of another animation, plus an offset ({@code id.end-0.5s}). */
    END_OF,
    /**
     * Not resolved by the file: given by the game ({@code beginElement}, {@code endElement}). A begin on an event
     * (click, mouseover...) is read as indefinite.
     */
    INDEFINITE
}
