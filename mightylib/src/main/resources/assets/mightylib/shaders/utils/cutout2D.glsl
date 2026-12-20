// Cutout of a 2D draw (Cutout2D). mlCutoutMode (sent with the material of the draw, CutoutModes):
// - 0: never cut (no cutout image, another target than the surface of the view, a shader without the uniform);
// - 1: seen only outside the zones (the fragment is dropped where the image is 1): a hollow wall;
// - 2: seen only inside the zones: a bridge.
// The image has the size of the surface of the view and is read at the pixel of the fragment. Replaceable by a
// higher source (game, mod): keep the name of the function.
uniform int mlCutoutMode;
// The cutout image (R8, 1 in the zones), on the unit CutoutModes.IMAGE_UNIT
uniform sampler2D mlCutoutImage;

// Drops the fragment on the side of the zones where the draw is not seen
void cutout2D() {
    if (mlCutoutMode == 0)
        return;

    bool inside = texelFetch(mlCutoutImage, ivec2(gl_FragCoord.xy), 0).r > 0.5;
    if (inside == (mlCutoutMode == 1))
        discard;
}
