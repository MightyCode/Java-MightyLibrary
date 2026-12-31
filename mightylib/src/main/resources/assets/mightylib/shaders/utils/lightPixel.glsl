// The pixel of the light image of a view (Lighting2D) at the fragment. The image has the virtual size of the view; its
// surface can be finer, and the image is then a pixel larger on each side, its pixels stuck to the world. Included by
// utils/light2D.glsl and by the glow in the air (2D/light/airLight2DF.glsl).

// Pixels of the surface per pixel of the light image, on each axis (WindowInfo.getSurfaceScale)
uniform int mlSurfaceScale;
// From the pixel of the surface to the light image, in pixels of the surface: the margin of the image and what the view
// moves by less than one of its pixels; 0 when the surface is as fine as the image
uniform ivec2 mlLightOffset;

ivec2 lightPixel() {
    return (ivec2(gl_FragCoord.xy) + mlLightOffset) / max(mlSurfaceScale, 1);
}
