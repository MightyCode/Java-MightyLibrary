in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// The negative of the encoded colors
void main() {
    vec4 color = screenIn(texCoords);
    color.rgb = mix(color.rgb, 1.0 - color.rgb, mlIntensity);
    FragColor = screenOut(color);
}
