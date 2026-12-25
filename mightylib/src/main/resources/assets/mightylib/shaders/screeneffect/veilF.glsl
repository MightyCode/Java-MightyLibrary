in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"

// The veil: its color (sRGB, the alpha multiplies the amount) and how much of it covers the image
uniform vec4 mlVeilColor;
uniform float mlVeilAmount;
// The flash: its color, what is left of it in the alpha
uniform vec4 mlVeilFlash;

void main() {
    vec4 color = screenIn(texCoords);
    color.rgb = mix(color.rgb, mlVeilColor.rgb, clamp(mlVeilAmount * mlVeilColor.a * mlIntensity, 0.0, 1.0));
    color.rgb = mix(color.rgb, mlVeilFlash.rgb, clamp(mlVeilFlash.a * mlIntensity, 0.0, 1.0));
    FragColor = screenOut(color);
}
