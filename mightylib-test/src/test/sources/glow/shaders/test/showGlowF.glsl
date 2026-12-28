in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

uniform sampler2D kitGlow;

// The glow of the view in place of the image
void main() {
    FragColor = screenOut(vec4(mlHasGlow ? screenAt(kitGlow, texCoords).rgb : vec3(0.0), 1.0));
}
