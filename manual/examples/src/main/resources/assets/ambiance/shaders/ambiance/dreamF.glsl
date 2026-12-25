// The image blurred at a quarter of its size, then mixed over the sharp one (Dream of the manual)
in vec2 texCoords;

out vec4 FragColor;

// screenIn, screenAt, screenOut, mlPass, mlIntensity, mlTexelSize
#include "utils/screenEffect.glsl"

// The image added by the route of the last pass
uniform sampler2D dreamSoft;
uniform float dreamAmount;

// Nine points around, a step of this many pixels of the image read
vec4 around(float step)
{
    vec4 sum = vec4(0.0);
    for (int y = -1; y <= 1; ++y)
        for (int x = -1; x <= 1; ++x)
            sum += screenIn(texCoords + vec2(x, y) * step * mlTexelSize);
    return sum / 9.0;
}

void main()
{
    vec4 color;
    if (mlPass == 0)
        color = around(1.5);
    else if (mlPass == 1)
        color = around(1.5);
    else
        color = mix(screenIn(texCoords), screenAt(dreamSoft, texCoords), dreamAmount * mlIntensity);
    FragColor = screenOut(color);
}
