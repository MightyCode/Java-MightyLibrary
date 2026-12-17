package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;

/*
 * Sends the static vertices of the levels of the SVG cache to the shared geometry of the 2D batch (set by the engine
 * once it has OpenGL; without, the levels keep their arrays and are not drawn). Main thread.
 */
public interface ISVGRangeSender {
    // The static vertices and indices of the geometry (its gradient rows put) sent: their range
    SharedRange send(SVGGeometry geometry);

    // The range of a level sent, dropped from the cache, given back
    void release(SVGGeometry geometry);
}
