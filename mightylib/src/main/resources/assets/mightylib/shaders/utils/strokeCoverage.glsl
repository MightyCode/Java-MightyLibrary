// Fragment side of the strokes and fills drawn by triangles (utils/stroke2DVertex.glsl): the coverage of each kind of
// triangle, shared by the geometric shapes (2D/shape/stroke2DF.glsl) and the SVG files (2D/svg/svg2DF.glsl), so that
// their edges are drawn alike.
// Replaceable by a higher source (game, mod): keep the names of the functions and of the ins.
#include "utils/shape2D.glsl"

in float strokeSide;
in float strokeAlong;
flat in float strokeKind;
flat in float strokeUsesStrokeColor;
flat in float strokeHalfWidth;
flat in float strokeFringe;

// The part of the pixel covered by the triangle at this fragment, by its kind: a fill, its fringe, a stroke, the
// fringe of a stroke turned into a fill
float strokeCoverage() {
    if (strokeKind > 2.5) {
        // Fringe of a stroke turned into a fill: the one of a fill; without antialiasing, the half pixel the outline
        // was built in, drawn full
        if (shapeAntialiasing < 0.5)
            return 1.0;
        return shapeCoverage((abs(strokeSide) - 0.5) * strokeFringe, shapePixel);
    }
    if (strokeKind > 1.5) {
        // Stroke: across the line, and beyond the end of a cap
        float across = abs(strokeSide) * (strokeHalfWidth + strokeFringe) - strokeHalfWidth;
        return shapeCoverage(across, shapePixel) * shapeCoverage(strokeAlong, shapePixel);
    }
    if (strokeKind > 0.5) {
        // Fringe of a fill: from its edge (side 0) to one fringe outside (side 1), centered half a fringe out
        return shapeCoverage((abs(strokeSide) - 0.5) * strokeFringe, shapePixel);
    }
    return 1.0;
}
