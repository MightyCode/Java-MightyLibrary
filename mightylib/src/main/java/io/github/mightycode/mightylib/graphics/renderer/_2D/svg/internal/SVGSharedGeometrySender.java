package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

// The levels of the SVG cache sent to the shared geometry of the 2D batch of the engine (BatchFormats.SVG). Main thread
public final class SVGSharedGeometrySender implements ISVGRangeSender {
    private final SharedGeometry2D shared;

    public SVGSharedGeometrySender(SharedGeometry2D shared) {
        this.shared = shared;
    }

    @Override
    public SharedRange send(SVGGeometry geometry) {
        // The table of a draw holds TABLE_TEXELS per element: a larger file could never be drawn
        int texels = geometry.elementCount() * SVGGeometry.TABLE_TEXELS;
        int maxTexels = shared.maxTableTexels();
        if (texels > maxTexels)
            throw new IllegalStateException(geometry.elementCount() + " elements: the table of a draw holds "
                    + maxTexels / SVGGeometry.TABLE_TEXELS + " at most with this OpenGL");
        ByteBuffer vertices = geometry.staticVertices();
        IntBuffer indices = geometry.staticIndices();
        vertices.clear();
        indices.clear();
        return shared.add(BatchFormats.SVG, vertices, indices);
    }

    @Override
    public void release(SVGGeometry geometry) {
        if (geometry.range() != null)
            shared.release(geometry.range());
    }

    @Override
    public SharedRange sendInstance(SVGInstanceGeometry instance, SharedRange previous) {
        if (previous == null || previous.isReleased())
            return shared.add(BatchFormats.SVG, instance.vertices(), instance.indices());
        // Rebuilt at each frame (an animated trim): the same range object, no allocation
        BatchAccess.sharedRanges().rewrite(shared, previous, instance.vertices(), instance.indices());
        return previous;
    }

    @Override
    public void releaseInstance(SharedRange range) {
        shared.release(range);
    }
}
