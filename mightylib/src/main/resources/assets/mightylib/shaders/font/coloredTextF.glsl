// Atlas of the font x packed color, as the batch link (sprite2D) draws it: the atlas is a texture of colors, in the
// color space of the draw (a white atlas stays white), its alpha the coverage of the glyph
in vec2 texCoords;

out vec4 FragColor;

uniform int color;

uniform sampler2D ourTexture;

#include "utils/colorSpace.glsl"
#include "utils/colorsManipulation.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

void main()
{
    cutout2D();
    FragColor = lit2D(textureIn(texture(ourTexture, texCoords)) * decodeColor(color));
}
