// The glow of the lights in the air, drawn at the size of the light image (AirLightImage), added over the surface of the
// view (blend ADDITIVE): the pixel of the image that the light of the fragment is read at, as it is, like the lights
// drawn straight on the surface. Without mlGlowColor, as light2DF.glsl: a glow in the air is not a glow of the effects.
out vec4 FragColor;

#include "utils/lightPixel.glsl"

uniform sampler2D ourTexture;

void main()
{
    vec3 light = texelFetch(ourTexture, lightPixel(), 0).rgb;
    // Nothing where no light reaches, the alpha of the surface included
    if (light == vec3(0.0))
        discard;
    FragColor = vec4(light, 1.0);
}
