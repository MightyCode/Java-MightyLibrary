// SVG files (SVGRenderer), drawn alone (a mesh with these attributes) and by the 2D batch (BatchFormats.SVG): the
// vertices of the fills, their fringes and the strokes of every shape of a file, each in the space of its shape, with
// the model of its shape (the renderer, the viewport of the file and the transformations of the file) and its color;
// placed by utils/stroke2DVertex.glsl like the geometric shapes, a pixel measured in the space of the shape (shapeLocal,
// where svg2DF.glsl reads a gradient)
#define SHAPE_BATCH

layout (location = 0) in vec2 aBase;
layout (location = 1) in vec4 aExtrusion;
layout (location = 2) in vec4 aCoverage;
// Kind (0 fill, 1 fringe of a fill, 2 stroke), unit of the stroke width (0 the units of the shape, 1 screen pixels)
layout (location = 3) in vec2 aPaint;
// Rows of the 2D affine model of the shape
layout (location = 4) in vec3 aModel0;
layout (location = 5) in vec3 aModel1;
// The color of the part (packed sRGB), its opacities multiplied into its alpha
layout (location = 6) in int aColor;
// Stroke width, anti-aliasing (0 or 1)
layout (location = 7) in vec2 aStroke;
// The row of the gradient table + 1, 0 for a plain color
layout (location = 8) in int aGradient;

flat out int svgGradient;

#include "utils/stroke2DVertex.glsl"

void main() {
    model = mat4(aModel0.x, aModel1.x, 0.0, 0.0,
                 aModel0.y, aModel1.y, 0.0, 0.0,
                 0.0, 0.0, 1.0, 0.0,
                 aModel0.z, aModel1.z, 0.0, 1.0);
    // The model holds the whole transformation: positions in the space of the shape
    shapeSize = vec2(1.0);
    shapeReference = vec2(0.0);
    color = aColor;
    strokeColor = aColor;
    strokeWidth = aStroke.x;
    strokeAlignment = 0.5;
    strokeUnit = aPaint.y;
    antialiasing = aStroke.y;
    shapeMargin = 0.0;
    shapeTextured = 0;
    shapeTexturePosition = vec4(0.0, 1.0, 0.0, 1.0);
    shapeParams0 = vec4(0.0, 0.0, 1.0, 1.0);
    shapeParams1 = vec4(0.0);

    svgGradient = aGradient;

    strokeVertexWith(aBase, aExtrusion, aCoverage, vec2(aPaint.x, 0.0), shapeWorldPerPixel(projection * view * model));
}
