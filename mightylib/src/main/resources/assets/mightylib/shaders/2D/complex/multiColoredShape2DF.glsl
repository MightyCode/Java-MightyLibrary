in vec4 vertexColor; // Input color from vertex shader
out vec4 FragColor;

#include "utils/light2D.glsl"

void main() {
    FragColor = lit2D(vertexColor);
}