in vec2 texCoords;
flat in vec4 texRegion;

out vec4 FragColor;

#include "utils/colorSpace.glsl"
#include "utils/textureRegion.glsl"
#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

uniform sampler2D ourTexture;
// Multiplied with the texture (packed RGBA in sRGB, given by every renderer; -1 = white: unchanged), the vertex color
// of sprite2D
uniform int mlTint = -1;

void main()
{
    cutout2D();
    FragColor = lit2D(textureIn(texture(ourTexture, regionTexCoords(ourTexture, texCoords, texRegion)))
            * decodeColor(mlTint));
}
