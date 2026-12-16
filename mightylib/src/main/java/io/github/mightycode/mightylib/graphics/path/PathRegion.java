package io.github.mightycode.mightylib.graphics.path;

/**
 * A region of the plane: closed polylines and the rule that says which points they enclose, such as one clip of
 * {@link PathTessellator#fillClipped}. Holds its polylines without copying them: a change to them changes the region.
 */
public final class PathRegion {
    private final Polylines polylines;
    private final EFillRule rule;

    /** The region the polylines (every subpath closed) enclose under the rule. */
    public PathRegion(Polylines polylines, EFillRule rule) {
        if (polylines == null || rule == null)
            throw new IllegalArgumentException("The polylines and the rule of a region can't be null");
        this.polylines = polylines;
        this.rule = rule;
    }

    public Polylines polylines() {
        return polylines;
    }

    public EFillRule rule() {
        return rule;
    }
}
