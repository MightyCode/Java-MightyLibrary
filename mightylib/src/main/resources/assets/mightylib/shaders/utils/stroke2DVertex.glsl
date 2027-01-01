// Vertex side of the geometric shapes (stroke2DV.glsl, and their batch program stroke2DBatchV.glsl) and of the SVG
// files (2D/svg/svg2DV.glsl): the vertices of the strokes extruded by the half width (world units or virtual pixels)
// and the fringe of one pixel of the target. Positions in the frame of the shape (world units, origin at its position), divided by
// its size before model.
#include "utils/shape2DVertex.glsl"

out float strokeSide;
out float strokeAlong;
flat out float strokeKind;
flat out float strokeUsesStrokeColor;
flat out float strokeHalfWidth;
flat out float strokeFringe;

// base: position; extrusion: scaled by half width + fringe (within the limit), then by the fringe; coverage: side
// across the line, along (coefficients of the half width and of the fringe), limit of the extrusion; paint: kind
// (0 fill, 1 fringe of a fill, 2 stroke, 3 fringe of a stroke turned into a fill), color (0 the fill color, 1 the
// stroke color). A negative limit -L: the inner vertex of a segment at a join, at extrusion.xy * extent (the meeting
// point of the inner edges) up to L, beyond it at extrusion.zw * extent (the corner of the segment's own rectangle).
// worldPerPixel: the largest distance covered by a pixel in the units of the frame of base (a stroke in pixels, the
// fringe)
void strokeVertexWith(vec2 base, vec4 extrusion, vec4 coverage, vec2 paint, float worldPerPixel) {
    float stroke = shapeStrokeWidth(worldPerPixel);
    // The outline of a stroke turned into a fill is built half a pixel in: without antialiasing, its fringe is drawn
    // full over that half pixel
    float fringe = antialiasing > 0.5 ? worldPerPixel : paint.x > 2.5 ? 0.5 * worldPerPixel : 0.0;
    // The fringe of a fill is drawn outside its edge only, without width
    float halfWidth = paint.x > 1.5 && paint.x < 2.5 ? 0.5 * stroke : 0.0;

    float extent = halfWidth + fringe;
    vec2 local;
    if (coverage.w < 0.0)
        local = base + (extent <= -coverage.w ? extrusion.xy : extrusion.zw) * extent;
    else
        local = base + extrusion.xy * min(extent, coverage.w) + extrusion.zw * fringe;
    vec2 safeSize = vec2(shapeSize.x < 0.0 ? -1.0 : 1.0, shapeSize.y < 0.0 ? -1.0 : 1.0)
            * max(abs(shapeSize), vec2(1e-6));
    gl_Position = projection * view * model * vec4(local / safeSize, 0.0, 1.0);

    // shapeParams0: bounding box of the shape in its frame (min x, min y, width, height), for the texture
    vec2 t = (local - shapeParams0.xy) / max(shapeParams0.zw, vec2(1e-6));
    shapeSetOuts(local, t, 0.5 * shapeParams0.zw, worldPerPixel, stroke);

    strokeSide = coverage.x;
    strokeAlong = coverage.y * halfWidth + coverage.z * fringe;
    strokeKind = paint.x;
    strokeUsesStrokeColor = paint.y;
    strokeHalfWidth = halfWidth;
    strokeFringe = fringe;
}

// The vertex of a shape whose frame is in world units (its size divided before model): a pixel measured by the camera
void strokeVertex(vec2 base, vec4 extrusion, vec4 coverage, vec2 paint) {
    strokeVertexWith(base, extrusion, coverage, paint, shapeWorldPerPixel(projection * view));
}
