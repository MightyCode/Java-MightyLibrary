in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// Distance from the center where the image starts to darken (1: the middle of an edge), and the width of the band
uniform float mlVignetteRadius;
uniform float mlVignetteSoftness;
// The color of the edges (sRGB), its alpha how much
uniform vec4 mlVignetteColor;

void main() {
    vec4 color = screenIn(texCoords);
    float distance = length((texCoords - 0.5) * 2.0);
    float edge = smoothstep(mlVignetteRadius, mlVignetteRadius + mlVignetteSoftness, distance);
    color.rgb = mix(color.rgb, mlVignetteColor.rgb, edge * mlVignetteColor.a * mlIntensity);
    FragColor = screenOut(color);
}
