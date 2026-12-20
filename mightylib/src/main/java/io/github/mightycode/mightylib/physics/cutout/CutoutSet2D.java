package io.github.mightycode.mightylib.physics.cutout;

import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The cutout zones read together by a cut grid of the collisions, a cut grid of the shadows and the cutout image of
 * a view: a pixel is cut when it is in one of its enabled zones. Its pixels per unit (those of the arcade world for
 * {@link #of(ArcadeWorld2D)}) convert the queries in units of the game. Not thread-safe: the thread of the scene.
 */
public final class CutoutSet2D {
    private final float pixelsPerUnit;
    private final List<CutoutZone2D> zones = new ArrayList<>();
    private final List<CutoutZone2D> readOnly = Collections.unmodifiableList(zones);
    private final int[] span = new int[2];
    private final int[] box = new int[4];
    private int version;

    /**
     * An empty set.
     * @param pixelsPerUnit physics pixels per unit of the game (more than 0)
     */
    public CutoutSet2D(float pixelsPerUnit) {
        if (!(pixelsPerUnit > 0) || Float.isInfinite(pixelsPerUnit))
            throw new IllegalArgumentException("Pixels per unit must be more than 0, got " + pixelsPerUnit);
        this.pixelsPerUnit = pixelsPerUnit;
    }

    /** An empty set with the pixels per unit of this world. */
    public static CutoutSet2D of(ArcadeWorld2D world) {
        return new CutoutSet2D(Objects.requireNonNull(world, "world").pixelsPerUnit());
    }

    public float pixelsPerUnit() {
        return pixelsPerUnit;
    }

    /**
     * Adds a zone (already here: nothing).
     * @throws IllegalArgumentException if the zone is in another set
     */
    public CutoutSet2D add(CutoutZone2D zone) {
        Objects.requireNonNull(zone, "zone");
        if (zone.set == this)
            return this;
        if (zone.set != null)
            throw new IllegalArgumentException("Zone already in another set: " + zone);
        zone.set = this;
        zones.add(zone);
        changed();
        return this;
    }

    /** Removes a zone; false if it was not here. */
    public boolean remove(CutoutZone2D zone) {
        if (zone == null || zone.set != this)
            return false;
        zone.set = null;
        zones.remove(zone);
        changed();
        return true;
    }

    /**
     * A number that changes each time a zone is added or removed, or a zone of the set moves, changes its shape, is
     * enabled or disabled: what read the set may keep a result while it is the same.
     */
    public int version() {
        return version;
    }

    void changed() {
        ++version;
    }

    /** The zones, in the order of their adding (read only, live). */
    public List<CutoutZone2D> zones() {
        return readOnly;
    }

    /** Number of enabled zones. */
    public int enabledCount() {
        int count = 0;
        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).isEnabled())
                ++count;
        }
        return count;
    }

    /**
     * Writes the box holding every enabled zone into {@code out} (left, top, width, height in physics pixels).
     * @return false (out unchanged) without enabled zone
     */
    public boolean bounds(int[] out) {
        long left = Long.MAX_VALUE;
        long top = Long.MAX_VALUE;
        long right = Long.MIN_VALUE;
        long bottom = Long.MIN_VALUE;
        for (int i = 0; i < zones.size(); ++i) {
            CutoutZone2D zone = zones.get(i);
            if (!zone.isEnabled())
                continue;
            zone.bounds(box);
            left = Math.min(left, box[0]);
            top = Math.min(top, box[1]);
            right = Math.max(right, (long) box[0] + box[2]);
            bottom = Math.max(bottom, (long) box[1] + box[3]);
        }
        if (left == Long.MAX_VALUE)
            return false;

        out[0] = (int) left;
        out[1] = (int) top;
        out[2] = (int) Math.min(right - left, Integer.MAX_VALUE);
        out[3] = (int) Math.min(bottom - top, Integer.MAX_VALUE);
        return true;
    }

    /** Whether the physics pixel {@code (px, py)} is in an enabled zone. */
    public boolean contains(int px, int py) {
        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).contains(px, py))
                return true;
        }
        return false;
    }

    /** Whether at least one pixel of a box (physics pixels) is in an enabled zone. */
    public boolean overlaps(int left, int top, int width, int height) {
        for (int i = 0; i < zones.size(); ++i) {
            if (zones.get(i).overlaps(left, top, width, height))
                return true;
        }
        return false;
    }

    /** Whether every pixel of a box (physics pixels, width and height more than 0) is in the enabled zones. */
    public boolean covers(int left, int top, int width, int height) {
        if (width <= 0 || height <= 0)
            return false;

        long right = (long) left + width - 1;
        for (long row = top; row < (long) top + height; ++row) {
            // Covered from the left by the runs of the zones, one after another
            long next = left;
            boolean grown = true;
            while (next <= right && grown) {
                grown = false;
                for (int i = 0; i < zones.size(); ++i) {
                    if (zones.get(i).rowSpan((int) row, 0, span) && span[0] <= next && span[1] >= next) {
                        next = (long) span[1] + 1;
                        grown = true;
                    }
                }
            }
            if (next <= right)
                return false;
        }
        return true;
    }

    /** Whether the point (in units of the game) is in an enabled zone: the pixel under it, rounded down. */
    public boolean contains(float x, float y) {
        return contains(floorPixel(x), floorPixel(y));
    }

    /**
     * Whether a box in units of the game overlaps an enabled zone, rounded to the pixels like
     * {@link ArcadeWorld2D#fits(float, float, float, float)}.
     * @throws IllegalArgumentException if the position is not finite, a side is below one pixel or the box goes out
     *                                  of the pixels of a body (an {@code int})
     */
    public boolean overlaps(float x, float y, float width, float height) {
        roundBox(x, y, width, height);
        return overlaps(box[0], box[1], box[2], box[3]);
    }

    /**
     * Whether a box in units of the game is wholly in the enabled zones, rounded like
     * {@link #overlaps(float, float, float, float)}.
     * @throws IllegalArgumentException as {@link #overlaps(float, float, float, float)}
     */
    public boolean covers(float x, float y, float width, float height) {
        roundBox(x, y, width, height);
        return covers(box[0], box[1], box[2], box[3]);
    }

    private int floorPixel(float units) {
        double pixel = Math.floor((double) (units * pixelsPerUnit));
        if (!(pixel >= Integer.MIN_VALUE && pixel <= Integer.MAX_VALUE))
            throw new IllegalArgumentException("Point out of the pixels: " + units + " units");
        return (int) pixel;
    }

    // The rounding of ArcadeWorld2D.fits: position and size rounded each, at least one pixel
    private void roundBox(float x, float y, float width, float height) {
        // Multiplied in float as the world does: the same pixels for the same units
        float pixelX = x * pixelsPerUnit;
        float pixelY = y * pixelsPerUnit;
        float pixelWidth = width * pixelsPerUnit;
        float pixelHeight = height * pixelsPerUnit;
        if (!Float.isFinite(pixelX) || !Float.isFinite(pixelY))
            throw new IllegalArgumentException("Position not finite: " + x + ", " + y);
        if (!(pixelWidth >= 0.5f) || !(pixelHeight >= 0.5f) || Float.isInfinite(pixelWidth)
                || Float.isInfinite(pixelHeight))
            throw new IllegalArgumentException("A box is at least one pixel wide and high, got " + width + " x "
                    + height + " units (" + pixelsPerUnit + " pixels per unit)");

        long left = Math.round((double) pixelX);
        long top = Math.round((double) pixelY);
        long right = left + Math.round((double) pixelWidth);
        long bottom = top + Math.round((double) pixelHeight);
        if (left < Integer.MIN_VALUE || top < Integer.MIN_VALUE || right > Integer.MAX_VALUE
                || bottom > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Box out of the pixels of a body: " + x + ", " + y + ", " + width
                    + " x " + height + " units (" + pixelsPerUnit + " pixels per unit)");
        box[0] = (int) left;
        box[1] = (int) top;
        box[2] = (int) (right - left);
        box[3] = (int) (bottom - top);
    }
}
