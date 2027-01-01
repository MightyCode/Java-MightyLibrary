in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

uniform sampler2D kitGiven;
uniform sampler2D kitGlow;

// What each pass reads, in numbers: the size of its image and the one mlTexelSize gives, then the width of the image
// given to the effect and the glow, then the glow. The image itself by the last pass
void main() {
    if (mlPass == 0)
        FragColor = vec4(vec2(textureSize(mlScreen, 0)), 1.0 / mlTexelSize);
    else if (mlPass == 1)
        FragColor = vec4(vec2(textureSize(kitGiven, 0)), vec2(textureSize(kitGlow, 0)));
    else if (mlPass == 2)
        FragColor = mlHasGlow ? screenAt(kitGlow, texCoords) : vec4(0.0);
    else
        FragColor = screenOut(screenIn(texCoords));
}
