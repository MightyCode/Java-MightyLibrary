package io.github.mightycode.mightylib.resources.svg;

/**
 * Immutable begin or end time of an animation of an SVG file: an offset from the start of the document, from the
 * begin or the end of another animation, or indefinite (given by the game).
 */
public final class SVGTimeCondition {
    private final ESVGTimeBase base;
    private final String id;
    private final float offset;
    // Set once by the tree builder, before the document is published: the animation of the id (forward ones too)
    private SVGAnimation reference;

    SVGTimeCondition(ESVGTimeBase base, String id, float offset) {
        this.base = base;
        this.id = id;
        this.offset = offset;
    }

    static SVGTimeCondition offset(float seconds) {
        return new SVGTimeCondition(ESVGTimeBase.OFFSET, null, seconds);
    }

    static final SVGTimeCondition INDEFINITE = new SVGTimeCondition(ESVGTimeBase.INDEFINITE, null, 0);

    void setReference(SVGAnimation reference) {
        this.reference = reference;
    }

    public ESVGTimeBase base() {
        return base;
    }

    /** The id of the animation of a {@link ESVGTimeBase#BEGIN_OF} or {@link ESVGTimeBase#END_OF}, null otherwise. */
    public String id() {
        return id;
    }

    /**
     * The animation of {@link #id()}, null for the other bases and when the file has no animation with this id (the
     * time is then never reached).
     */
    public SVGAnimation reference() {
        return reference;
    }

    /** Offset in seconds from the start of the document, or from the begin or end of {@link #reference()}. */
    public float offset() {
        return offset;
    }

    /** As in the file: "2s", "a.end+1s", "indefinite". */
    @Override
    public String toString() {
        switch (base) {
            case OFFSET:
                return SVGTiming.seconds(offset);
            case BEGIN_OF:
            case END_OF:
                String event = id + (base == ESVGTimeBase.BEGIN_OF ? ".begin" : ".end");
                if (offset == 0)
                    return event;
                return event + (offset > 0 ? "+" : "") + SVGTiming.seconds(offset);
            default:
                return "indefinite";
        }
    }
}
