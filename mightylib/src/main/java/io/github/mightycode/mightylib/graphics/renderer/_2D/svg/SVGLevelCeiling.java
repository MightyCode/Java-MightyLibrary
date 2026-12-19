package io.github.mightycode.mightylib.graphics.renderer._2D.svg;

import io.github.mightycode.mightylib.graphics.path.PathDetail;
import io.github.mightycode.mightylib.utils.Logger;

/*
 * The finest level a renderer still asks of its document, without GL: lowered below a level whose instance geometry
 * dropped a fill (too many points or crossings for the tessellator), so that this level and the finer ones are never
 * asked nor built again for the document; back to PathDetail.MAX_LEVEL for another document (setSVG, a reload).
 * One WARNING by renderer, naming the file and the level.
 */
final class SVGLevelCeiling {
    // The document entry the ceiling holds for (by identity), null before the first
    private Object entry;
    private int ceiling = PathDetail.MAX_LEVEL;
    private boolean warned;

    // The ceiling for the levels of this entry
    int of(Object entry) {
        if (entry != this.entry) {
            this.entry = entry;
            ceiling = PathDetail.MAX_LEVEL;
        }
        return ceiling;
    }

    // True when an instance geometry may be built at the level for this entry
    boolean allows(Object entry, int level) {
        return level <= of(entry);
    }

    // A fill of the instance geometry built at the level was dropped: the coarser level becomes the ceiling
    void failed(Object entry, int level, String name, String reason) {
        of(entry);
        ceiling = Math.max(PathDetail.MIN_LEVEL, Math.min(ceiling, level - 1));
        if (warned)
            return;
        warned = true;
        Logger.Warn(Logger.CATEGORY_RESOURCES, "SVG file " + name + ": the instance geometry of a renderer can't be"
                + " filled at the level of detail " + level + " (" + reason + "): drawn at the level " + ceiling
                + " at most from now on");
    }
}
