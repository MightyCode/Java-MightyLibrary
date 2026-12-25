in vec2 texCoords;
flat in vec4 texRegion;

out vec4 FragColor;

#include "utils/colorSpace.glsl"
#include "utils/textureRegion.glsl"
#include "utils/flash.glsl"
#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

uniform sampler2D ourTexture;
// Multiplied with the texture (packed RGBA in sRGB, given by every renderer; -1 = white: unchanged), the vertex color
// of sprite2D
uniform int mlTint = -1;
// The flash of the draw (given by every renderer: an sRGB color, its amount in the alpha; 0: unchanged), the flash of
// the vertices of sprite2D
uniform vec4 mlFlash;

void main()
{
    cutout2D();
    vec4 color = textureIn(texture(ourTexture, regionTexCoords(ourTexture, texCoords, texRegion)))
            * decodeColor(mlTint);
    FragColor = lit2D(flashed(color, mlFlash));
}
