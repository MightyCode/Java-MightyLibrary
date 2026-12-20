// Geometric shapes (stroke2DV.glsl): the coverage of each kind of triangle, in the fill or the stroke color
#include "utils/strokeCoverage.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    // Read in uniform control flow (the texture)
    vec4 fill = shapeFillColor();
    vec4 color = strokeUsesStrokeColor > 0.5 ? shapeStrokeColor : fill;

    float alpha = color.a * strokeCoverage();
    if (alpha <= 1.0 / 1024.0)
        discard;

    FragColor = lit2D(vec4(color.rgb, alpha));
}
