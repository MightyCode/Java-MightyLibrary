// Waves that rise through the image (HeatHaze of the manual)
in vec2 texCoords;

out vec4 FragColor;

// screenIn, screenOut, mlIntensity, mlTexelSize
#include "utils/screenEffect.glsl"

// The parameters of the effect: the sway in pixels, and the place of the waves
uniform float hazeAmplitude;
uniform float hazePhase;

void main()
{
    // In pixels of the view, from the bottom: a wave every 24 rows. The middle of the pixel: one sway for the whole of
    // it, even on a surface as fine as the window
    float row = floor(texCoords.y / mlTexelSize.y) + 0.5;
    float sway = sin(row * 6.2832 / 24.0 - hazePhase) * hazeAmplitude * mlIntensity;
    // A whole number of pixels: the pixel art stays sharp
    FragColor = screenOut(screenIn(texCoords + vec2(floor(sway + 0.5) * mlTexelSize.x, 0.0)));
}
