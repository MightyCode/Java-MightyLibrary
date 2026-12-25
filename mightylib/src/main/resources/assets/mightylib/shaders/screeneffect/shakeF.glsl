in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// Offset of the image in texels, x to the right, y downwards (the texture coordinates go up)
uniform vec2 mlShakeOffset;

void main() {
    vec2 offset = floor(mlShakeOffset * mlIntensity + 0.5);
    FragColor = screenOut(screenIn(texCoords + vec2(-offset.x, offset.y) * mlTexelSize));
}
