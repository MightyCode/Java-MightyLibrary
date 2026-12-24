package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.path.PathDetail;

/*
 * What an image of width x height pixels of a file shows: the level of its pixels per unit, and the box of the geometry
 * widened by the margin in pixels (fringes, strokes in pixels). The box of a geometry depends on its level (the outline
 * of a stroke is drawn half a pixel of the level in), so the aim taken from the geometry drawn on screen is only a first
 * guess: a shared image is aimed from the geometry it is made from, at a level that does not depend on the guess
 * (settle), so that its pixels only depend on its key. Without GL; main thread.
 */
public final class SVGImageAim {
    // The geometries of an image, by level
    public interface ILevels {
        /*
         * Aims (set) from the geometry of the level, kept as the one of the image; false when it can't at this frame
         * (the level asked when it is not built)
         */
        boolean aim(int level, SVGImageAim aim);
    }

    private int level;
    private final float[] box = new float[4];

    // The margin of an image around the box, in pixels: its fringes and strokes in pixels, and one more
    public static float Margin(float pixelMargin) {
        return (float) Math.ceil(pixelMargin) + 1f;
    }

    /*
     * From the box of a geometry (user units of the root) and its margin in pixels; handlesScale: the largest scale the
     * handles give to an element (1 without)
     */
    public void set(int width, int height, float minX, float minY, float maxX, float maxY, float pixelMargin,
                    float handlesScale) {
        float margin = Margin(pixelMargin);
        float boxWidth = maxX - minX, boxHeight = maxY - minY;
        boolean roomX = width - 2f * margin >= 1f, roomY = height - 2f * margin >= 1f;
        float scaleX = (roomX ? width - 2f * margin : width) / boxWidth;
        float scaleY = (roomY ? height - 2f * margin : height) / boxHeight;
        float marginX = roomX ? margin / scaleX : 0f, marginY = roomY ? margin / scaleY : 0f;
        // At most the finest level a float holds at the box (the image then made larger than its level)
        float extent = Math.max(Math.max(Math.abs(minX), Math.abs(maxX)), Math.max(Math.abs(minY), Math.abs(maxY)));
        level = Math.min(PathDetail.level(Math.max(scaleX, scaleY) * handlesScale), PathDetail.maxLevel(extent));
        box[0] = minX - marginX;
        box[1] = minY - marginY;
        box[2] = maxX + marginX;
        box[3] = maxY + marginY;
    }

    // Aims from the geometry of this level, kept whatever the level its box asks; false when it can't at this frame
    public boolean aimAt(int level, ILevels levels) {
        if (!levels.aim(level, this))
            return false;
        this.level = level;
        return true;
    }

    /*
     * Aims from the geometry of the coarsest level whose box asks no finer one, whatever the first guess: a finer level
     * has a box as large or larger, so it asks the same level or a coarser one. The guess is nearly always that level;
     * one more level is only looked at when its box asks another one (pixels per unit near a power of 2). False when
     * it can't at this frame.
     */
    public boolean settle(int guess, ILevels levels) {
        int current = guess;
        while (true) {
            if (!levels.aim(current, this))
                return false;
            if (level == current)
                return true;
            if (level > current) {
                current = level;
                continue;
            }
            if (!levels.aim(current - 1, this))
                return false;
            if (level > current - 1)
                return aimAt(current, levels);
            // Only coarser from here: the level below asks no finer one
            --current;
        }
    }

    public int level() {
        return level;
    }

    // Gives the aim to the image; version: the one of the handles it is made from (0 for a shared image)
    public void to(SVGTextureImage image, int version) {
        image.aim(level, box[0], box[1], box[2], box[3], version);
    }
}
