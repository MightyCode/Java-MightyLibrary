// Light of a 2D draw (Lighting2D). mlLightMode (sent with the state of the draw, LightModes):
// - 0: not lit (no lighting, emissive, a HUD, a shader without the uniform): the color as it is;
// - 1: multiplied by the light image of the view, read at the pixel of the fragment (the image has the size of the
//   surface of the view);
// - 2: multiplied by the ambient light alone.
// The multiplication is done in linear in both color modes (a gamma draw is decoded, lit, encoded again): the same
// picture in GAMMA and LINEAR. Replaceable by a higher source (game, mod): keep the name of the function.
#include "utils/colorSpace.glsl"

uniform int mlLightMode;
// The light image, linear (RGBA16F), on the unit LightModes.IMAGE_UNIT
uniform sampler2D mlLightImage;
// The ambient light, linear
uniform vec3 mlLightAmbient;

// The color of the fragment (in the color mode of the draw), lit
vec4 lit2D(vec4 color) {
    if (mlLightMode == 0)
        return color;

    vec3 light = mlLightMode == 1 ? texelFetch(mlLightImage, ivec2(gl_FragCoord.xy), 0).rgb : mlLightAmbient;
    vec3 linear = mlLinearColors ? color.rgb : toLinear(color.rgb);
    linear *= light;
    return vec4(mlLinearColors ? linear : toSRGB(linear), color.a);
}
