out vec4 FragColor;

uniform int color;

#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    FragColor = lit2D(decodeColor(color));
}
