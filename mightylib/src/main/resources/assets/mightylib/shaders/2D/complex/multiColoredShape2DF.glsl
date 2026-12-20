in vec4 vertexColor; // Input color from vertex shader
out vec4 FragColor;

#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main() {
    cutout2D();
    FragColor = lit2D(vertexColor);
}