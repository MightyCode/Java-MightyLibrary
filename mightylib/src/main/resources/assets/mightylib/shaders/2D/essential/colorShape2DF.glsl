out vec4 FragColor;

uniform int color;

#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"

void main() {
    FragColor = lit2D(decodeColor(color));
}
