// Texture x color of the vertex: a colored draw uses the white texture of the engine (textureIn(white) = white),
// a textured one the white color, so both give what texture2D and colorShape2D give; then the flash of the draw, before
// the light
in vec2 texCoords;
flat in vec4 texRegion;
in vec4 vertexColor;
flat in vec4 flash;

out vec4 FragColor;

#include "utils/colorSpace.glsl"
#include "utils/textureRegion.glsl"
#include "utils/flash.glsl"
#include "utils/light2D.glsl"
#include "utils/cutout2D.glsl"

uniform sampler2D ourTexture;

void main()
{
    cutout2D();
    vec4 color = textureIn(texture(ourTexture, regionTexCoords(ourTexture, texCoords, texRegion)))
            * colorIn(vertexColor);
    FragColor = lit2D(flashed(color, flash));
}
