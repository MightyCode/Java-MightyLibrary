// A pass of a full screen effect (ScreenEffect2D), drawn over the whole target with the vertex shader
// framebuffers/postProcessingV.glsl (texCoords: 0 to 1 over the image, origin at the bottom left).
// mlScreen is the image read: the surface of the view, or the result of the previous pass. The card decodes it to
// linear when it is read and encodes what is written: screenIn and screenOut give and take the colors in the space
// the effect declared (sRGB encoded by default, linear when its linear() hook says so).
// Replaceable by a higher source (game, mod): keep the names.
uniform sampler2D mlScreen;
uniform bool mlScreenEncoded;
// Intensity of the effect, from 0 (never drawn) to 1: mixes the image read with the result
uniform float mlIntensity;
// Size of a virtual pixel in the image read, in texture coordinates: what an effect counts in pixels is a multiple of
// it. A pixel of that image, but for the image of a view whose surface is as fine as its window
// (ESurfaceResolution.WINDOW), whose virtual pixels hold several: screenPixel() is one of them
uniform vec2 mlTexelSize;
// Index of the pass in its effect, from 0
uniform int mlPass;
// Passes of the effect this frame
uniform int mlPassCount;
// A draw of the view glows this frame (Material.setGlow): the image of ScreenEffectRoute.addGlow holds it, else it is
// the image of the view and is not to be read
uniform bool mlHasGlow;

#include "utils/colorSpace.glsl"

// Size of a pixel of the image read, in texture coordinates, whatever its virtual pixels hold
vec2 screenPixel() {
    return 1.0 / vec2(textureSize(mlScreen, 0));
}

// The image at these coordinates, in the color space of the effect; out of the image, the pixel of its nearest edge
// (whatever the wrapping of the surface of the view)
vec4 screenIn(vec2 coords) {
    vec2 halfPixel = 0.5 * screenPixel();
    vec4 texel = texture(mlScreen, clamp(coords, halfPixel, 1.0 - halfPixel));
    return mlScreenEncoded ? vec4(toSRGB(texel.rgb), texel.a) : texel;
}

// Another image of the pass (ScreenEffectRoute.addInput, addImage) at these coordinates, read as screenIn reads its
// own, whatever its size
vec4 screenAt(sampler2D image, vec2 coords) {
    vec2 halfTexel = 0.5 / vec2(textureSize(image, 0));
    vec4 texel = texture(image, clamp(coords, halfTexel, 1.0 - halfTexel));
    return mlScreenEncoded ? vec4(toSRGB(texel.rgb), texel.a) : texel;
}

// A color of the color space of the effect, as it is written
vec4 screenOut(vec4 color) {
    return mlScreenEncoded ? vec4(toLinear(color.rgb), color.a) : color;
}
