// SVG files (SVGRenderer), drawn alone and by the 2D batch (BatchFormats.SVG, of shared geometry): the static vertices
// of a level of a file (a range of the shared geometry, sent once): the fills, their fringes and the strokes of every
// shape, each in the space of its shape; each draw of the file is an instance, whose rows of the table of the draws
// give per element the model of its shape (the renderer, the viewport of the file and the transformations of the
// file), its colors and its flags. Placed by utils/stroke2DVertex.glsl like the geometric shapes, a pixel measured in
// the space of the shape (shapeLocal, where svg2DF.glsl reads a gradient)
#define SHAPE_BATCH

layout (location = 0) in vec2 aBase;
layout (location = 1) in vec4 aExtrusion;
layout (location = 2) in vec4 aCoverage;
// Kind (0 fill, 1 fringe of a fill, 2 stroke, 3 fringe of a stroke turned into a fill), paint (0 the fill, 1 the
// stroke with a width in the units of the shape, 2 the stroke with a width in virtual pixels)
layout (location = 3) in vec2 aPaint;
// Stroke width
layout (location = 4) in float aWidth;
// The element of the shape in the file
layout (location = 5) in int aElement;
// The row of the gradient table + 1, 0 for a plain color
layout (location = 6) in int aGradient;
// Per draw: its first texel in the table of the draws, its anti-aliasing (0 or 1)
layout (location = 7) in int aTable;
layout (location = 8) in float aAntialiasing;

// The table of the draws of the batch (unit set by the "samplers" of the entry in shaders.json): 3 texels per element,
// the rows of its model (float bits: m00 m01 m02 m10, then m11 m12), its fill and stroke colors (packed sRGB, the
// opacities in their alpha), then its flags (bit 0 drawn, bit 1 fill gradient replaced, bit 2 stroke gradient
// replaced) and the rows + 1 of the gradient table of its fill and of its stroke when this draw has its own (a
// gradient animated by the file; 0: the row of the vertex)
uniform usamplerBuffer batchTable;

flat out int svgGradient;

#include "utils/stroke2DVertex.glsl"

void main() {
    int at = aTable + aElement * 3;
    uvec4 rows0 = texelFetch(batchTable, at);
    uvec4 rows1 = texelFetch(batchTable, at + 1);
    uvec4 state = texelFetch(batchTable, at + 2);
    uint flags = state.x;
    bool stroke = aPaint.y > 0.5;
    int partColor = int(stroke ? rows1.w : rows1.z);
    // Hidden, or nothing covered: outside the clip space, nothing drawn
    if ((flags & 1u) == 0u || (partColor & 0xFF) == 0) {
        gl_Position = vec4(2.0, 2.0, 2.0, 1.0);
        svgGradient = 0;
        return;
    }
    vec3 model0 = uintBitsToFloat(rows0.xyz);
    vec3 model1 = vec3(uintBitsToFloat(rows0.w), uintBitsToFloat(rows1.xy));
    model = mat4(model0.x, model1.x, 0.0, 0.0,
                 model0.y, model1.y, 0.0, 0.0,
                 0.0, 0.0, 1.0, 0.0,
                 model0.z, model1.z, 0.0, 1.0);
    // The model holds the whole transformation: positions in the space of the shape
    shapeSize = vec2(1.0);
    shapeReference = vec2(0.0);
    color = partColor;
    strokeColor = partColor;
    strokeWidth = aWidth;
    strokeAlignment = 0.5;
    strokeUnit = aPaint.y > 1.5 ? 1.0 : 0.0;
    antialiasing = aAntialiasing;
    shapeMargin = 0.0;
    shapeTextured = 0;
    shapeTexturePosition = vec4(0.0, 1.0, 0.0, 1.0);
    shapeParams0 = vec4(0.0, 0.0, 1.0, 1.0);
    shapeParams1 = vec4(0.0);

    // A paint replaced by a handle: its color, no gradient; a gradient animated for this draw: its own row
    int ownGradient = int(stroke ? state.z : state.y);
    svgGradient = (flags & (stroke ? 4u : 2u)) != 0u ? 0 : (ownGradient != 0 ? ownGradient : aGradient);

    strokeVertexWith(aBase, aExtrusion, aCoverage, vec2(aPaint.x, 0.0), shapeWorldPerPixel(projection * view * model));
}
