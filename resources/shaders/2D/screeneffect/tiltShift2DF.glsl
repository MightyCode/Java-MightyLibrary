in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// The image blurred at a quarter of its size, read by the last pass
uniform sampler2D tiltBlurred;
// Half the height of the sharp band, as a part of the image
uniform float tiltBand;

vec4 blurred(vec2 direction) {
    vec4 sum = 0.204 * screenIn(texCoords);
    sum += 0.304 * (screenIn(texCoords + 1.407 * direction) + screenIn(texCoords - 1.407 * direction));
    sum += 0.094 * (screenIn(texCoords + 3.294 * direction) + screenIn(texCoords - 3.294 * direction));
    return sum;
}

void main() {
    vec4 color;
    if (mlPass == 0) {
        // The sixteen pixels of a pixel of the small surface, four at a time
        color = 0.25 * (screenIn(texCoords + mlTexelSize) + screenIn(texCoords - mlTexelSize)
                + screenIn(texCoords + vec2(mlTexelSize.x, -mlTexelSize.y))
                + screenIn(texCoords + vec2(-mlTexelSize.x, mlTexelSize.y)));
    } else if (mlPass == 1) {
        color = blurred(vec2(mlTexelSize.x, 0.0));
    } else if (mlPass == 2) {
        color = blurred(vec2(0.0, mlTexelSize.y));
    } else {
        float blur = smoothstep(tiltBand, 0.5, abs(texCoords.y - 0.5));
        color = mix(screenIn(texCoords), screenAt(tiltBlurred, texCoords), blur * mlIntensity);
    }
    FragColor = screenOut(color);
}
