in vec2 texCoords;

out vec4 FragColor;

#include "utils/screenEffect.glsl"
#include "utils/lut.glsl"

// The table of the grading (ScreenEffect2D.lut "mlLut"), and the one it fades from
uniform sampler2D mlLut;
uniform sampler2D mlLutFrom;
uniform vec2 mlLutSizes;
uniform float mlLutMix;

// Each encoded color replaced by the one of the table
void main() {
    vec4 color = screenIn(texCoords);
    color.rgb = mix(color.rgb, lutFaded(mlLut, mlLutFrom, mlLutSizes, mlLutMix, color.rgb), mlIntensity);
    FragColor = screenOut(color);
}
