in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// Offset of the image in virtual pixels, x to the right, y downwards (the texture coordinates go up)
uniform vec2 mlShakeOffset;

// Moved by whole pixels of the image, finer than the virtual ones on a fine surface (ShakeEffect2D.passes rounds alike)
void main() {
    vec2 pixelsPerVirtual = round(mlTexelSize / screenPixel());
    vec2 offset = floor(mlShakeOffset * mlIntensity * pixelsPerVirtual + 0.5);
    FragColor = screenOut(screenIn(texCoords + vec2(-offset.x, offset.y) * screenPixel()));
}
