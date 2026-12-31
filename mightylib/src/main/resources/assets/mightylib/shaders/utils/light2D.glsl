// Light of a 2D draw (Lighting2D). mlLightMode (sent with the state of the draw, LightModes):
// - 0: not lit (no lighting, emissive, a HUD, a shader without the uniform): the color as it is;
// - 1: multiplied by the light image of the view, read at the virtual pixel of the fragment (the image has the virtual
//   size of the view; its surface can be finer: mlSurfaceScale, and the image a pixel larger on each side, its pixels
//   stuck to the world: mlLightOffset);
// - 2: multiplied by the ambient light alone.
// The multiplication is done in linear in both color modes (a gamma draw is decoded, lit, encoded again): the same
// picture in GAMMA and LINEAR. mlLightDither: a 4 x 4 ordered dither of one step of 8 bits added to the lit color
// (in sRGB), against the bands of dark gradients. Replaceable by a higher source (game, mod): keep the name of the
// function.
// lit2D writes also how much the fragment glows (Material.setGlow), read by the full screen effects that make a halo of
// it: a second output, dropped where the target has no glow image. The color of the shader is then its output 0: named
// FragColor, or given by layout(location = 0).
#include "utils/colorSpace.glsl"

// The color of the fragment before the light x mlGlow, linear; the alpha of the fragment, mixed as its color
out vec4 mlGlowColor;
uniform float mlGlow;
// The largest half float: above, an infinite value, which a filtered read turns into NaN
const float GLOW_MOST = 65504.0;

uniform int mlLightMode;
// The light image, linear (RGBA16F), on the unit LightModes.IMAGE_UNIT
uniform sampler2D mlLightImage;
// The ambient light, linear
uniform vec3 mlLightAmbient;
uniform bool mlLightDither;
// Pixels of the surface per pixel of the light image, on each axis (WindowInfo.getSurfaceScale)
uniform int mlSurfaceScale;
// From the pixel of the surface to the light image, in pixels of the surface: the margin of the image and what the view
// moves by less than one of its pixels; 0 when the surface is as fine as the image
uniform ivec2 mlLightOffset;

// Ordered (Bayer) 4 x 4 thresholds
const float LIGHT_DITHER[16] = float[16](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0,
                                         3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);

// The pixel of the light image at the fragment
ivec2 lightPixel() {
    return (ivec2(gl_FragCoord.xy) + mlLightOffset) / max(mlSurfaceScale, 1);
}

// From -0.5 to 0.5 of a step of 8 bits, by the pixel of the light image, counted without its margin
float lightDither() {
    ivec2 cell = (lightPixel() - (mlSurfaceScale > 1 ? 1 : 0)) & 3;
    return ((LIGHT_DITHER[cell.x + cell.y * 4] + 0.5) / 16.0 - 0.5) / 255.0;
}

// The color of the fragment (in the color mode of the draw), lit
vec4 lit2D(vec4 color) {
    vec3 glow = mlGlow > 0.0 ? (mlLinearColors ? color.rgb : toLinear(color.rgb)) * mlGlow : vec3(0.0);
    mlGlowColor = vec4(min(glow, vec3(GLOW_MOST)), color.a);
    if (mlLightMode == 0)
        return color;

    vec3 light = mlLightMode == 1 ? texelFetch(mlLightImage, lightPixel(), 0).rgb : mlLightAmbient;
    vec3 linear = mlLinearColors ? color.rgb : toLinear(color.rgb);
    linear *= light;
    if (!mlLightDither)
        return vec4(mlLinearColors ? linear : toSRGB(linear), color.a);

    // Dithered on the stored values (sRGB), given back in the mode of the draw
    vec3 encoded = toSRGB(linear) + vec3(lightDither());
    return vec4(mlLinearColors ? toLinear(max(encoded, vec3(0.0))) : encoded, color.a);
}
