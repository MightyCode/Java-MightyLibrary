package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import io.github.mightycode.mightylib.resources.EngineResources;

import java.util.LinkedHashMap;
import java.util.Map;

/** The batch formats of the batch programs of the engine (registered by the engine for its shaders). */
public final class BatchFormats {
    /**
     * Program sprite2D: per vertex, its position (transformed: world units of the camera of the draw), texture
     * coordinates, the region of the texture it is limited to (left, right, top, bottom; no limit when {@code right <= left},
     * utils/textureRegion.glsl), color (an sRGB RGBA, multiplied with the texture) and flash (an sRGB color, its amount
     * in the alpha: the draw mixed towards it, 0 for an unchanged draw, utils/flash.glsl). What DrawBatch2D.vertex
     * writes.
     */
    public static final BatchFormat SPRITE = BatchFormat.builder("sprite")
            .vertex("aPos", 2, EBatchAttributeType.FLOAT)
            .vertex("inTexCoords", 2, EBatchAttributeType.FLOAT)
            .vertex("inTexRegion", 4, EBatchAttributeType.FLOAT)
            .vertex("inColor", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            .vertex("inFlash", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            .build();

    /**
     * Program sprite2DInstanced (mode INSTANCED, quads of sprites as instances): the corner of the unit quad per
     * vertex; per instance the rows of the affine transform of the quad, the texture coordinates at its corner
     * (0, 0) and along its axes, the region of the texture it is limited to, its color and its flash (as in SPRITE).
     */
    public static final BatchFormat SPRITE_INSTANCED = BatchFormat.builder("spriteInstanced")
            .vertex("aCorner", 2, EBatchAttributeType.FLOAT)
            .instance("aRow0", 3, EBatchAttributeType.FLOAT)
            .instance("aRow1", 3, EBatchAttributeType.FLOAT)
            .instance("aTexOrigin", 2, EBatchAttributeType.FLOAT)
            .instance("aTexAxes", 4, EBatchAttributeType.FLOAT)
            .instance("aTexRegion", 4, EBatchAttributeType.FLOAT)
            .instance("aColor", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            .instance("aFlash", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            // The corners in the order of the corners of DrawBatch2D.quad, and its two triangles
            .template(new float[]{0, 1, 0, 0, 1, 0, 1, 1}, new int[]{0, 3, 2, 0, 2, 1})
            .build();

    /**
     * Programs of the vector shapes (2D/shape/shape2DInstancedV.glsl with 2D/shape/shape2DBatchF.glsl for the shapes
     * of the engine, the program shape2DBatch, or the fragment shader of a shape of a project), one instance per
     * shape: the corner of the unit square per vertex; per instance the rows of its 2D affine model, its size and
     * reference point, fill and stroke colors (packed sRGB ints, Color4f.toIntRGBA), stroke width, alignment, unit
     * and antialiasing, margin and textured, texture position, the parameters of the shape (the uniforms of
     * shape2DV.glsl, in VectorShape2DRenderer), then its kind in shape2DBatch (utils/shapeTypes2D.glsl; 0 for a shape
     * of a project, ignored by its program).
     */
    public static final BatchFormat SHAPE = shape("shape", "aSizeReference", 4)
            .instance("aShapeType", 1, EBatchAttributeType.INT)
            .template(new float[]{0, 1, 0, 0, 1, 0, 1, 1}, new int[]{0, 3, 2, 0, 2, 1})
            .build();

    /**
     * Program of PointsRenderer (2D/shape/points2DInstancedV.glsl), one instance per point: SHAPE with the center of
     * the point (in the frame of the renderer) instead of the size and reference point; corners -1 to 1.
     */
    public static final BatchFormat POINT = shape("point", "aCenter", 2)
            .template(new float[]{-1, -1, -1, 1, 1, 1, 1, -1}, new int[]{0, 1, 2, 0, 2, 3})
            .build();

    /**
     * Program of the geometric shapes (2D/shape/stroke2DBatchV.glsl), per vertex: the attributes of stroke2DV.glsl
     * (base, extrusion, coverage, paint), then the values of its shape (rows of the 2D affine model, size, fill and
     * stroke colors, stroke width, unit, antialiasing and textured, texture position, bounding box): shapes of other
     * widths and colors share a draw call.
     */
    public static final BatchFormat STROKE = BatchFormat.builder("stroke")
            .vertex("aBase", 2, EBatchAttributeType.FLOAT)
            .vertex("aExtrusion", 4, EBatchAttributeType.FLOAT)
            .vertex("aCoverage", 4, EBatchAttributeType.FLOAT)
            .vertex("aPaint", 2, EBatchAttributeType.FLOAT)
            .vertex("aModel0", 3, EBatchAttributeType.FLOAT)
            .vertex("aModel1", 3, EBatchAttributeType.FLOAT)
            .vertex("aSize", 2, EBatchAttributeType.FLOAT)
            .vertex("aColor", 1, EBatchAttributeType.INT)
            .vertex("aStrokeColor", 1, EBatchAttributeType.INT)
            .vertex("aStroke", 4, EBatchAttributeType.FLOAT)
            .vertex("aTexturePosition", 4, EBatchAttributeType.FLOAT)
            .vertex("aBounds", 4, EBatchAttributeType.FLOAT)
            .build();

    /**
     * The format of svg2D and svg2DBatch (2D/svg/svg2DV.glsl, SVGRenderer), of shared geometry: each level of an SVG
     * file is a range (60 bytes per vertex, sent once): the vertices of the fills, fringes and strokes of its shapes in
     * the space of their shape, kind and paint (aPaint), stroke width, element and row of the gradient + 1 (aGradient, 0
     * for a plain color). Each draw of a file is one instance: its rows of the table of the draws (aTable, 3 texels per
     * element: model, colors, flags) and its anti-aliasing.
     */
    public static final BatchFormat SVG = BatchFormat.builder("svg")
            .vertex("aBase", 2, EBatchAttributeType.FLOAT)
            .vertex("aExtrusion", 4, EBatchAttributeType.FLOAT)
            .vertex("aCoverage", 4, EBatchAttributeType.FLOAT)
            .vertex("aPaint", 2, EBatchAttributeType.FLOAT)
            .vertex("aWidth", 1, EBatchAttributeType.FLOAT)
            .vertex("aElement", 1, EBatchAttributeType.INT)
            .vertex("aGradient", 1, EBatchAttributeType.INT)
            .instance("aTable", 1, EBatchAttributeType.INT)
            .instance("aAntialiasing", 1, EBatchAttributeType.FLOAT)
            .sharedGeometry()
            .build();

    private static BatchFormat.Builder shape(String name, String placeName, int placeComponents) {
        return BatchFormat.builder(name)
                .vertex("aCorner", 2, EBatchAttributeType.FLOAT)
                .instance("aModel0", 3, EBatchAttributeType.FLOAT)
                .instance("aModel1", 3, EBatchAttributeType.FLOAT)
                .instance(placeName, placeComponents, EBatchAttributeType.FLOAT)
                .instance("aColor", 1, EBatchAttributeType.INT)
                .instance("aStrokeColor", 1, EBatchAttributeType.INT)
                .instance("aStroke", 4, EBatchAttributeType.FLOAT)
                .instance("aMarginTextured", 2, EBatchAttributeType.FLOAT)
                .instance("aTexturePosition", 4, EBatchAttributeType.FLOAT)
                .instance("aParams0", 4, EBatchAttributeType.FLOAT)
                .instance("aParams1", 4, EBatchAttributeType.FLOAT);
    }

    /**
     * Program light2D (the lights of a 2D lighting, added into its light image): per vertex its position in world
     * units, its place in the space of the light (-1 to 1 on each axis), its texture coordinates and region (as in
     * SPRITE), and the light: linear color multiplied by the intensity, then the exponent of the falloff (0: none);
     * then its place in texels of the occlusion image (IOcclusion2D.toOcclusion), and the shadow of the light: its
     * center in texels of the occlusion image, its depth in occluders in texels (-(depth + 1) for the edge
     * EShadowEdge2D.SMOOTH), the texels in a pixel of the camera at zoom 1 (0: no shadows, the occlusion image not
     * read; negative: the look EOccluderLight2D.LIT), all as Lighting2D.shadowOf gives them; then what gives the light:
     * half the size of the light, half the size of its source (PointLight2D.setSource), and the segment of the source
     * from its center to an end, then its radius, in texels of the occlusion image. Zeros for a light given by a point.
     */
    public static final BatchFormat LIGHT = BatchFormat.builder("light")
            .vertex("aPos", 2, EBatchAttributeType.FLOAT)
            .vertex("aLocal", 2, EBatchAttributeType.FLOAT)
            .vertex("inTexCoords", 2, EBatchAttributeType.FLOAT)
            .vertex("inTexRegion", 4, EBatchAttributeType.FLOAT)
            .vertex("aLight", 4, EBatchAttributeType.FLOAT)
            .vertex("aOcclusion", 2, EBatchAttributeType.FLOAT)
            .vertex("aShadow", 4, EBatchAttributeType.FLOAT)
            .vertex("aSizes", 4, EBatchAttributeType.FLOAT)
            .vertex("aSource", 3, EBatchAttributeType.FLOAT)
            .build();

    /**
     * Program ambientLight2D (the zones of ambient light of a 2D lighting, drawn into its light image before its
     * lights): per vertex its position in world units; its place from the top left corner of the zone before its
     * rotation and the size of the zone, in world units; how wide the left, top, right and bottom edges fade; the
     * linear color, then the curve of the fades (1: a zone darker than the ambient light of the view, 0: brighter).
     */
    public static final BatchFormat AMBIENT_LIGHT = BatchFormat.builder("ambientLight")
            .vertex("aPos", 2, EBatchAttributeType.FLOAT)
            .vertex("aPlace", 2, EBatchAttributeType.FLOAT)
            .vertex("aSize", 2, EBatchAttributeType.FLOAT)
            .vertex("aFade", 4, EBatchAttributeType.FLOAT)
            .vertex("aColor", 4, EBatchAttributeType.FLOAT)
            .build();

    /**
     * Program of the 2D particles (2D/particle/particle2DV.glsl), by instances of a quad centered on (0, 0): the
     * center of the particle, its size, its turn in radians, the region of the texture it shows (left, right, top,
     * bottom, as in SPRITE) and its color. An instance is 40 bytes.
     */
    public static final BatchFormat PARTICLE = BatchFormat.builder("particle")
            .vertex("aCorner", 2, EBatchAttributeType.FLOAT)
            .instance("aCenter", 2, EBatchAttributeType.FLOAT)
            .instance("aSize", 2, EBatchAttributeType.FLOAT)
            .instance("aRotation", 1, EBatchAttributeType.FLOAT)
            .instance("aRegion", 4, EBatchAttributeType.FLOAT)
            .instance("aColor", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            .template(new float[]{-0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f, 0.5f, 0.5f}, new int[]{0, 3, 2, 0, 2, 1})
            .build();

    private BatchFormats() {}

    /** The batch programs of the engine (shaders.json of the engine) and their formats, registered by the engine. */
    public static Map<String, BatchFormat> engineFormats() {
        Map<String, BatchFormat> formats = new LinkedHashMap<>();
        formats.put(EngineResources.SPRITE_2D, SPRITE);
        formats.put(EngineResources.SPRITE_2D_INSTANCED, SPRITE_INSTANCED);
        formats.put(EngineResources.SHAPE_2D_BATCH, SHAPE);
        formats.put(EngineResources.POINTS_2D_BATCH, POINT);
        formats.put(EngineResources.STROKE_2D_BATCH, STROKE);
        formats.put(EngineResources.SVG_2D_BATCH, SVG);
        formats.put(EngineResources.LIGHT_2D, LIGHT);
        formats.put(EngineResources.AMBIENT_LIGHT_2D, AMBIENT_LIGHT);
        formats.put(EngineResources.PARTICLE_2D, PARTICLE);
        return formats;
    }
}
