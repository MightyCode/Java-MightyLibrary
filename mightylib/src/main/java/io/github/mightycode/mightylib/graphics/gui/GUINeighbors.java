package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

/*
 * The neighbor of a rectangle in one of the four directions, among others: no element, no GL. The rectangles are
 * packed by four: left, top, right, bottom, y downwards.
 *
 * In the direction the axis is read so that it always grows (the values are negated for left and up): "near" is the
 * side met first, "far" the other one. The other axis is the cross axis.
 */
final class GUINeighbors {
    // Two rectangles beside each other can overlap by this part of the smaller one and still follow each other
    private static final float OVERLAP = 0.25f;

    // Those of the last search: a group keeps one, a direction held allocates nothing
    private float[] rects;
    private boolean[] candidates;
    private int count;
    private int from;
    private int mainAxis, crossAxis;
    private float sign;

    private void read(float[] rects, boolean[] candidates, int count, int from, EDirection direction) {
        this.rects = rects;
        this.candidates = candidates;
        this.count = count;
        this.from = from;
        mainAxis = IsVertical(direction) ? 1 : 0;
        crossAxis = 1 - mainAxis;
        sign = direction == EDirection.Down || direction == EDirection.Right ? 1 : -1;
    }

    static boolean IsVertical(EDirection direction) {
        return direction == EDirection.Up || direction == EDirection.Down;
    }

    /**
     * The nearest candidate beyond the rectangle: first among those that share its band (they overlap it on the cross
     * axis), the first row met then the closest to the anchor in it, else the closest of the others.
     * @param candidates the rectangles that can be answered, by index
     * @param anchor     the coordinate on the cross axis the moves keep to
     * @return its index, -1 for none
     */
    int nearest(float[] rects, boolean[] candidates, int count, int from, EDirection direction, float anchor) {
        read(rects, candidates, count, from, direction);
        return search(anchor, false);
    }

    /** Where a move past the end comes back: the farthest candidate on the other side, chosen as by nearest. */
    int opposite(float[] rects, boolean[] candidates, int count, int from, EDirection direction, float anchor) {
        read(rects, candidates, count, from, direction);
        return search(anchor, true);
    }

    private int search(float anchor, boolean behind) {
        int found = inBand(anchor, behind);
        return found >= 0 ? found : outOfBand(behind);
    }

    private int inBand(float anchor, boolean behind) {
        // The first row: what begins before the first middle met, whatever the heights in it
        float row = Float.POSITIVE_INFINITY;
        for (int i = 0; i < count; ++i) {
            if (isInBand(i, behind))
                row = Math.min(row, middle(i));
        }

        int best = -1;
        float bestDistance = 0;
        for (int i = 0; i < count; ++i) {
            if (!isInBand(i, behind) || near(i) > row)
                continue;
            float distance = Math.max(0, Math.max(crossStart(i) - anchor, anchor - crossEnd(i)));
            if (best < 0 || distance < bestDistance || (distance == bestDistance && near(i) < near(best))) {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }

    private int outOfBand(boolean behind) {
        int best = -1;
        float bestScore = 0;
        for (int i = 0; i < count; ++i) {
            if (!isCandidate(i) || !(behind ? follows(from, i) : follows(i, from)))
                continue;
            float gap = Math.max(0, Math.max(crossStart(i) - crossEnd(from), crossStart(from) - crossEnd(i)));
            // The place of the rectangle left out: the same for all of them
            float score = near(i) + 2 * gap;
            if (best < 0 || score < bestScore) {
                best = i;
                bestScore = score;
            }
        }
        return best;
    }

    private boolean isCandidate(int i) {
        return i != from && candidates[i];
    }

    private boolean isInBand(int i, boolean behind) {
        if (!isCandidate(i))
            return false;

        // The middles for a rectangle without width
        boolean shared = Math.min(crossEnd(i), crossEnd(from)) > Math.max(crossStart(i), crossStart(from))
                || crossStart(i) + crossEnd(i) == crossStart(from) + crossEnd(from);
        return shared && (behind ? middle(i) < middle(from) : middle(i) > middle(from));
    }

    // Beside the band, the middles are not enough: a tall list beside a button is neither above nor below it
    private boolean follows(int i, int before) {
        float smaller = Math.min(far(i) - near(i), far(before) - near(before));
        return near(i) >= far(before) - smaller * OVERLAP && middle(i) > middle(before);
    }

    private float near(int i) {
        return sign > 0 ? rects[4 * i + mainAxis] : -rects[4 * i + mainAxis + 2];
    }

    private float far(int i) {
        return sign > 0 ? rects[4 * i + mainAxis + 2] : -rects[4 * i + mainAxis];
    }

    private float middle(int i) {
        return (near(i) + far(i)) * 0.5f;
    }

    private float crossStart(int i) {
        return rects[4 * i + crossAxis];
    }

    private float crossEnd(int i) {
        return rects[4 * i + crossAxis + 2];
    }
}
