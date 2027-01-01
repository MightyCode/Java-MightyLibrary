package io.github.mightycode.mightylib.graphics.shader;

/**
 * The names, in the GLSL files, of the uniforms the renderers give to every shader that declares them (projection,
 * view, model, color...).
 */
public final class ShaderUniforms {
    private ShaderUniforms() {}

    public static final String PROJECTION = "projection";
    public static final String VIEW = "view";
    public static final String MODEL = "model";
    public static final String COLOR = "color";
    // 1 for a linear draw, 0 for a gamma one (utils/colorSpace.glsl)
    public static final String LINEAR_COLORS = "mlLinearColors";
    // How a 2D draw is lit (light.internal.LightModes), and the values of the lighting of its view (utils/light2D.glsl)
    public static final String LIGHT_MODE = "mlLightMode";
    public static final String LIGHT_IMAGE = "mlLightImage";
    public static final String LIGHT_AMBIENT = "mlLightAmbient";
    public static final String LIGHT_DITHER = "mlLightDither";
    // Pixels of the surface of the view per virtual pixel, on each axis: the light image has the virtual size
    public static final String SURFACE_SCALE = "mlSurfaceScale";
    // From a pixel of the surface to the light image, in pixels of the surface: added before the division by that scale
    public static final String LIGHT_OFFSET = "mlLightOffset";
    // How much a 2D draw glows (Material.setGlow, utils/light2D.glsl)
    public static final String GLOW = "mlGlow";
    // How a 2D draw is cut (cutout.internal.CutoutModes), and the cutout image of its view (utils/cutout2D.glsl)
    public static final String CUTOUT_MODE = "mlCutoutMode";
    public static final String CUTOUT_IMAGE = "mlCutoutImage";
    // The occlusion image of the 2D lighting read by the lights with shadows (utils/shadow2D.glsl)
    public static final String OCCLUSION = "mlOcclusion";
    // Size in pixels of the viewport of the draw (vec2): what a shader sizes in pixels (anti-aliasing, strokes) needs
    public static final String VIEWPORT_SIZE = "mlViewportSize";
    /**
     * Pixels of that viewport per virtual pixel (float): above 1 on a surface as fine as its window, what a shader
     * sizes in virtual pixels (the width of a stroke) is multiplied by it. 0 when nothing gave it: read as 1.
     */
    public static final String PIXEL_SCALE = "mlPixelScale";
    /**
     * Color multiplied with what a program of texture draws (vec4, sRGB, white by default): given by every renderer,
     * written in the vertex color by a batched draw.
     */
    public static final String TINT = "mlTint";
    /**
     * Flash of a program of texture (vec4: an sRGB color, its amount from 0 to 1 in the alpha, 0 by default;
     * utils/flash.glsl): given by every renderer, written with the vertices by a batched draw.
     */
    public static final String FLASH = "mlFlash";
    // Settings of the final pass of a view (PictureSettings), sent when its shader has them
    public static final String GAMMA = "mlGamma";
    public static final String BRIGHTNESS = "mlBrightness";
    public static final String CONTRAST = "mlContrast";
    /**
     * Values every pass of a full screen effect receives when its shader has them (utils/screenEffect.glsl): the
     * intensity of the effect from 0 to 1 (float), the size of a virtual pixel in the image read, in texture
     * coordinates (vec2), the index of the pass in the effect and the number of its passes (int), and whether the effect
     * works on sRGB encoded colors (bool).
     */
    public static final String SCREEN_INTENSITY = "mlIntensity";
    public static final String SCREEN_TEXEL_SIZE = "mlTexelSize";
    public static final String SCREEN_PASS = "mlPass";
    public static final String SCREEN_PASS_COUNT = "mlPassCount";
    public static final String SCREEN_ENCODED = "mlScreenEncoded";
    public static final String SCREEN_HAS_GLOW = "mlHasGlow";
}
