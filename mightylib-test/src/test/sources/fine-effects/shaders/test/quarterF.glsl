in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// As a game reduces an image to a quarter: the sixteen pixels of each pixel of the small surface by four reads, each
// between four of them. Then the image, unchanged
void main() {
    vec4 color = screenIn(texCoords);
    if (mlPass == 0) {
        color = 0.25 * (screenIn(texCoords + mlTexelSize) + screenIn(texCoords - mlTexelSize)
                + screenIn(texCoords + vec2(mlTexelSize.x, -mlTexelSize.y))
                + screenIn(texCoords + vec2(-mlTexelSize.x, mlTexelSize.y)));
    }
    FragColor = screenOut(color);
}
