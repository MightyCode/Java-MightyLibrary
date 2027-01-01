package io.github.mightycode.mightylib.resources;

import java.util.List;

/**
 * Names of the resources the engine provides (classpath assets/mightylib/) and uses. A game replaces one by
 * declaring the same name (shaders.json, fonts.json, textures.json) or the same path in a higher source.
 */
public final class EngineResources {
    private EngineResources() {}

    // ---- Batch ----

    // Loaded by Resources.load before the first batch of the game, never unloaded
    public static final String ENGINE_BATCH = "mightylib";

    // ---- Files ----

    // Gamepad mappings (SDL_GameControllerDB) at the root of the sources, read by ContextManager: the one of the
    // highest source that has it is used
    public static final String GAMEPAD_MAPPINGS = "gamecontrollerdb.txt";

    // ---- Shaders (shaders/<version>/shaders.json) ----

    public static final String COLOR_SHAPE_2D = "colorShape2D";
    public static final String TEXTURE_2D = "texture2D";
    // Vector shapes (VectorShape2DRenderer), one per shape
    public static final String ROUNDED_RECTANGLE_2D = "roundedRectangle2D";
    public static final String CIRCLE_2D = "circle2D";
    public static final String ELLIPSE_2D = "ellipse2D";
    public static final String TRIANGLE_2D = "triangle2D";
    public static final String ARC_2D = "arc2D";
    public static final String REGULAR_POLYGON_2D = "regularPolygon2D";
    public static final String POINTS_2D = "points2D";
    public static final String GRID_2D = "grid2D";
    // Geometric shapes (polylines, arrows, polygons): triangles of Stroker extruded by the vertex shader
    public static final String STROKE_2D = "stroke2D";
    // Batch shaders (tags batch2D, batch2DInstanced): texture x vertex color; texture2D and colorShape2D link to them
    public static final String SPRITE_2D = "sprite2D";
    public static final String SPRITE_2D_INSTANCED = "sprite2DInstanced";
    // Batch program common to the vector shapes of the engine (tag batch2D, BatchFormats.SHAPE): the kind of each
    // instance chooses the shape; all the vector shapes of the engine link to it
    public static final String SHAPE_2D_BATCH = "shape2DBatch";
    // Batch program of PointsRenderer (tag batch2D, BatchFormats.POINT)
    public static final String POINTS_2D_BATCH = "points2DBatch";
    // Batch program of the geometric shapes (BatchFormats.STROKE): stroke2D links to it
    public static final String STROKE_2D_BATCH = "stroke2DBatch";
    // SVG files (SVGRenderer): drawn alone with svg2D, batched by svg2DBatch (BatchFormats.SVG), the same vertex shader
    public static final String SVG_2D = "svg2D";
    public static final String SVG_2D_BATCH = "svg2DBatch";
    // The lights of a 2D lighting added into its light image (tag batch2D, BatchFormats.LIGHT)
    public static final String LIGHT_2D = "light2D";
    // The zones of ambient light of a 2D lighting (tag batch2D, BatchFormats.AMBIENT_LIGHT)
    public static final String AMBIENT_LIGHT_2D = "ambientLight2D";
    // The glow of the lights in the air added over a surface finer than their image (a full screen pass)
    public static final String AIR_LIGHT_2D = "airLight2D";
    // The reduced levels of the occlusion image of a 2D lighting
    public static final String OCCLUSION_REDUCE = "occlusionReduce";
    /** The program of the 2D particles, drawn by the batch alone. */
    public static final String PARTICLE_2D = "particle2D";
    public static final String MULTI_COLORED_SHAPE_2D = "multiColoredShape2D";
    public static final String COLORED_TEXT = "coloredText";
    public static final String POST_PROCESSING = "postProcessing";
    // Full screen effects (ScreenEffects2D): the copy of an image, its reduction to virtual pixels, then the effects of
    // the engine
    public static final String SCREEN_COPY = "screenCopy";
    public static final String SCREEN_REDUCE = "screenReduce";
    public static final String SCREEN_INVERT = "screenInvert";
    public static final String SCREEN_VIGNETTE = "screenVignette";
    public static final String SCREEN_VEIL = "screenVeil";
    public static final String SCREEN_GRADING = "screenGrading";
    public static final String SCREEN_BLUR = "screenBlur";
    public static final String SCREEN_SHAKE = "screenShake";
    public static final String SCREEN_BLOOM = "screenBloom";
    public static final String COLOR_SHAPE_3D = "colorShape3D";
    public static final String TEXTURE_3D = "texture3D";
    public static final String SKYBOX = "skybox";
    public static final String MULTI_COLORED_LIGHTING_3D = "multiColoredLighting3D";
    public static final String TEXTURE_MULTIPLE_LIGHTS_3D = "textureMultipleLights3D";

    private static final List<String> SHADERS = List.of(
            COLOR_SHAPE_2D, TEXTURE_2D,
            ROUNDED_RECTANGLE_2D, CIRCLE_2D, ELLIPSE_2D, TRIANGLE_2D, ARC_2D, REGULAR_POLYGON_2D,
            POINTS_2D, GRID_2D, STROKE_2D, SPRITE_2D, SPRITE_2D_INSTANCED,
            SHAPE_2D_BATCH, POINTS_2D_BATCH, STROKE_2D_BATCH, SVG_2D, SVG_2D_BATCH, LIGHT_2D, AMBIENT_LIGHT_2D,
            AIR_LIGHT_2D, OCCLUSION_REDUCE, PARTICLE_2D, MULTI_COLORED_SHAPE_2D, COLORED_TEXT, POST_PROCESSING,
            SCREEN_COPY, SCREEN_REDUCE, SCREEN_INVERT, SCREEN_VIGNETTE, SCREEN_VEIL, SCREEN_GRADING, SCREEN_BLUR,
            SCREEN_SHAKE, SCREEN_BLOOM,
            COLOR_SHAPE_3D, TEXTURE_3D, SKYBOX, MULTI_COLORED_LIGHTING_3D, TEXTURE_MULTIPLE_LIGHTS_3D);

    // The shaders of the engine, all loaded by its batch
    public static List<String> shaders() {
        return SHADERS;
    }

    // ---- Textures ----

    // White 1x1 sRGB texture (ColorTextureData, no file), declared by the texture loader and loaded by the batch of
    // the engine: the texture of a colored draw in a 2D batch
    public static final String WHITE_TEXTURE = "color/ffffffff";
    // Neutral color lookup table of 16 slices (NeutralLutTextureData, no file, linear), declared by the texture
    // loader and loaded by the batch of the engine: the table of a color grading that changes nothing
    public static final String NEUTRAL_LUT = "lut/neutral16";

    // ---- Fonts (textures/fonts/fonts.json, atlas in textures/textures.json) ----

    // Atlases derived from Liberation Sans 2.1.4 (SIL OFL 1.1; a change of format is a modified version, so the
    // reserved name "Liberation" is not used): the font of the interface, EngineConfig.setDefaultFont
    public static final String DEFAULT_FONT = "engineSans";
    // Derived from Liberation Mono 2.1.4: the font of the console, EngineConfig.setConsoleFont
    public static final String CONSOLE_FONT = "engineMono";

    // Pixel art font derived from Comic Relief (SIL OFL 1.1): drawn at 16 pixels without smoothing, sharp at a font size
    // of 16 and its multiples
    public static final String PIXEL_FONT = "enginePixel";

    // Declared by the engine, ready with every resource loaded at the start (AllResourcesMethod, the default). By
    // batches, the one of the engine loads the regular style of each family alone (4 MB of texture for each style,
    // 0.5 MB for the pixel art ones): a game which uses another style loads it by a batch of its own
    public static final String DEFAULT_FONT_BOLD = "engineSansBold";
    public static final String DEFAULT_FONT_ITALIC = "engineSansItalic";
    public static final String DEFAULT_FONT_BOLD_ITALIC = "engineSansBoldItalic";
    public static final String CONSOLE_FONT_BOLD = "engineMonoBold";
    public static final String CONSOLE_FONT_ITALIC = "engineMonoItalic";
    public static final String CONSOLE_FONT_BOLD_ITALIC = "engineMonoBoldItalic";
    public static final String PIXEL_FONT_BOLD = "enginePixelBold";
    public static final String PIXEL_FONT_ITALIC = "enginePixelItalic";
    public static final String PIXEL_FONT_BOLD_ITALIC = "enginePixelBoldItalic";

    private static final List<String> LOADED_FONTS = List.of(DEFAULT_FONT, CONSOLE_FONT, PIXEL_FONT);

    private static final List<String> FONTS = List.of(
            DEFAULT_FONT, DEFAULT_FONT_BOLD, DEFAULT_FONT_ITALIC, DEFAULT_FONT_BOLD_ITALIC,
            CONSOLE_FONT, CONSOLE_FONT_BOLD, CONSOLE_FONT_ITALIC, CONSOLE_FONT_BOLD_ITALIC,
            PIXEL_FONT, PIXEL_FONT_BOLD, PIXEL_FONT_ITALIC, PIXEL_FONT_BOLD_ITALIC);

    // The fonts the engine declares (the name of the font is the name of its atlas)
    public static List<String> fonts() {
        return FONTS;
    }

    // The fonts the batch of the engine loads
    public static List<String> loadedFonts() {
        return LOADED_FONTS;
    }
}
