// A light added into the light image (blend ADDITIVE): its linear color x its intensity x its texture (the white one
// for a light without texture), faded from its center to its edge when it has a falloff exponent. The image is linear
// and in floats: the result is neither encoded nor clamped (several lights add up above 1).
in vec2 lightLocal;
in vec2 texCoords;
flat in vec4 texRegion;
flat in vec4 lightValue;

out vec4 FragColor;

#include "utils/textureRegion.glsl"

uniform sampler2D ourTexture;

void main()
{
    // Decoded to linear by the card when the texture is sRGB
    vec4 texel = texture(ourTexture, regionTexCoords(ourTexture, texCoords, texRegion));
    float falloff = 1.0;
    if (lightValue.w > 0.0)
        falloff = pow(clamp(1.0 - length(lightLocal), 0.0, 1.0), lightValue.w);

    FragColor = vec4(lightValue.rgb * texel.rgb * falloff, texel.a);
}
