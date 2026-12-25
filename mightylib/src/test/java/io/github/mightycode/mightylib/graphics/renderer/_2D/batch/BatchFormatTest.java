package io.github.mightycode.mightylib.graphics.renderer._2D.batch;

import io.github.mightycode.mightylib.graphics.shader.ShaderAttribute;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// BatchFormat without GL: sizes, offsets, refusals, check of the attributes of a program
class BatchFormatTest {
    private static final BatchFormat SHAPE = BatchFormat.builder("shape")
            .instance("aRow0", 3, EBatchAttributeType.FLOAT)
            .instance("aColor", 4, EBatchAttributeType.NORMALIZED_UBYTE)
            .instance("aFlags", 2, EBatchAttributeType.INT)
            .template(null, new int[]{0, 3, 2, 0, 2, 1})
            .build();

    // The sprite format: position, texture coordinates, region of the texture (4 floats at 16), color at 32,
    // flash at 36
    @Test
    void theSpriteFormatIsTheFixedOne() {
        BatchFormat sprite = BatchFormats.SPRITE;
        assertEquals(40, sprite.vertexBytes());
        assertEquals(40, DrawBatch2D.VERTEX_BYTES);
        assertEquals(0, sprite.instanceBytes());
        assertFalse(sprite.hasInstances());
        assertEquals(16, sprite.attribute("inTexRegion").offset());
        assertEquals(4, sprite.attribute("inTexRegion").components());
        assertEquals(2, sprite.attribute("inTexRegion").location());
        assertEquals(32, sprite.attribute("inColor").offset());
        assertEquals(3, sprite.attribute("inColor").location());
        assertEquals(36, sprite.attribute("inFlash").offset());
        assertEquals(4, sprite.attribute("inFlash").location());
        assertEquals(EBatchAttributeType.NORMALIZED_UBYTE, sprite.attribute("inFlash").type());
        // Two floats, two floats, four floats, two colors
        assertEquals(10, sprite.slotsPerVertex());
        assertTrue(sprite.hasSpriteValues());
    }

    // The instance of a quad: its region at 48 (one per instance), its color at 64, its flash at 68
    @Test
    void theInstancedSpriteFormatIsTheFixedOne() {
        BatchFormat instanced = BatchFormats.SPRITE_INSTANCED;
        assertEquals(72, instanced.instanceBytes());
        assertEquals(72, DrawBatch2D.INSTANCE_BYTES);
        assertEquals(8, instanced.vertexBytes());
        assertEquals(48, instanced.attribute("aTexRegion").offset());
        assertTrue(instanced.attribute("aTexRegion").perInstance());
        assertEquals(5, instanced.attribute("aTexRegion").location());
        assertEquals(64, instanced.attribute("aColor").offset());
        assertEquals(6, instanced.attribute("aColor").location());
        assertEquals(68, instanced.attribute("aFlash").offset());
        assertEquals(7, instanced.attribute("aFlash").location());
        assertTrue(instanced.attribute("aFlash").perInstance());
        assertEquals(4, instanced.templateVertexCount());
        assertArrayEquals(new int[]{0, 3, 2, 0, 2, 1}, instanced.templateIndices());
    }

    // The instance of a particle: 40 bytes, its color last
    @Test
    void theParticleFormatIsTheFixedOne() {
        BatchFormat particle = BatchFormats.PARTICLE;
        assertEquals(40, particle.instanceBytes());
        assertEquals(8, particle.vertexBytes());
        assertEquals(0, particle.attribute("aCenter").offset());
        assertEquals(1, particle.attribute("aCenter").location());
        assertEquals(8, particle.attribute("aSize").offset());
        assertEquals(16, particle.attribute("aRotation").offset());
        assertEquals(20, particle.attribute("aRegion").offset());
        assertEquals(36, particle.attribute("aColor").offset());
        assertEquals(5, particle.attribute("aColor").location());
        assertTrue(particle.attribute("aColor").perInstance());
        assertEquals(4, particle.templateVertexCount());
        assertSame(particle, BatchFormats.engineFormats().get("particle2D"));
        assertNull(particle.check(List.of(new ShaderAttribute("aCorner", 0, ShaderAttribute.GL_FLOAT_VEC2),
                new ShaderAttribute("aCenter", 1, ShaderAttribute.GL_FLOAT_VEC2),
                new ShaderAttribute("aRegion", 4, ShaderAttribute.GL_FLOAT_VEC4),
                new ShaderAttribute("aColor", 5, ShaderAttribute.GL_FLOAT_VEC4))));
        assertNotNull(particle.check(List.of(new ShaderAttribute("aRotation", 3, ShaderAttribute.GL_FLOAT_VEC2))));
    }

    // The shapes: one instance of the values of shape2DV.glsl (model rows, place, two colors, stroke...) then the
    // kind of the shape, the points the same with their center and without kind; the common batch program of the
    // shapes of the engine has the format of the shapes, no batch program of one shape is left
    @Test
    void theShapeFormatsHoldTheValuesOfAShape() {
        assertEquals(4 * (3 + 3 + 4 + 1 + 1 + 4 + 2 + 4 + 4 + 4 + 1), BatchFormats.SHAPE.instanceBytes());
        assertEquals(124, BatchFormats.SHAPE.instanceBytes());
        List<BatchFormat.Attribute> attributes = BatchFormats.SHAPE.attributes();
        BatchFormat.Attribute last = attributes.get(attributes.size() - 1);
        assertEquals("aShapeType", last.name());
        assertEquals(EBatchAttributeType.INT, last.type());
        assertEquals(11, last.location());
        assertTrue(last.perInstance());
        assertNull(BatchFormats.POINT.attribute("aShapeType"));
        assertEquals(BatchFormats.SHAPE.instanceBytes() - 8 - 4, BatchFormats.POINT.instanceBytes());
        assertEquals(BatchFormats.SHAPE.attribute("aColor").location(), BatchFormats.POINT.attribute("aColor")
                .location());
        assertEquals(EBatchAttributeType.INT, BatchFormats.SHAPE.attribute("aStrokeColor").type());
        assertArrayEquals(new int[]{0, 3, 2, 0, 2, 1}, BatchFormats.SHAPE.templateIndices());

        assertSame(BatchFormats.SHAPE, BatchFormats.engineFormats().get("shape2DBatch"));
        for (String shape : new String[]{"roundedRectangle2D", "circle2D", "ellipse2D", "triangle2D", "arc2D",
                "regularPolygon2D", "grid2D"})
            assertFalse(BatchFormats.engineFormats().containsKey(shape + "Batch"), shape);
        assertSame(BatchFormats.POINT, BatchFormats.engineFormats().get("points2DBatch"));
    }

    // The SVG files: per vertex, the values of the strokes (base, extrusions, coverage, kind and unit), the rows of the
    // model of its shape, its color, its stroke and its gradient row; the locations of svg2DV.glsl, no instances
    @Test
    void theSVGFormatHoldsTheStaticVerticesOfAFileAndADrawPerInstance() {
        BatchFormat svg = BatchFormats.SVG;
        assertTrue(svg.hasSharedGeometry());
        assertEquals(4 * (2 + 4 + 4 + 2 + 1 + 1 + 1), svg.vertexBytes());
        assertEquals(60, svg.vertexBytes());
        assertEquals(8, svg.instanceBytes());
        String[] names = {"aBase", "aExtrusion", "aCoverage", "aPaint", "aWidth", "aElement", "aGradient", "aTable",
                "aAntialiasing"};
        for (int i = 0; i < names.length; ++i) {
            assertEquals(i, svg.attribute(names[i]).location(), names[i]);
            assertEquals(i >= 7, svg.attribute(names[i]).perInstance(), names[i]);
        }
        assertEquals(EBatchAttributeType.INT, svg.attribute("aElement").type());
        assertEquals(EBatchAttributeType.INT, svg.attribute("aTable").type());
        assertSame(svg, BatchFormats.engineFormats().get("svg2DBatch"));
    }

    // Bytes padded to 4 for the colors, ints of 4 bytes; gl_VertexID only: the vertices come from the indices
    @Test
    void sizesAndOffsetsFollowTheTypes() {
        assertEquals(12 + 4 + 8, SHAPE.instanceBytes());
        assertEquals(0, SHAPE.vertexBytes());
        assertEquals(16, SHAPE.attribute("aFlags").offset());
        assertEquals(3 + 1 + 2, SHAPE.slotsPerInstance());
        assertEquals(4, SHAPE.templateVertexCount());
    }

    @Test
    void wrongDeclarationsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder(" "));
        assertThrows(IllegalArgumentException.class,
                () -> BatchFormat.builder("f").vertex("", 2, EBatchAttributeType.FLOAT));
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .vertex("a", 2, EBatchAttributeType.FLOAT).vertex("a", 2, EBatchAttributeType.FLOAT));
        assertThrows(IllegalArgumentException.class,
                () -> BatchFormat.builder("f").vertex("a", 0, EBatchAttributeType.FLOAT));
        assertThrows(IllegalArgumentException.class,
                () -> BatchFormat.builder("f").vertex("a", 5, EBatchAttributeType.FLOAT));
        // No attribute; instances without template; a template without instances
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f").build());
        assertThrows(IllegalArgumentException.class,
                () -> BatchFormat.builder("f").instance("a", 2, EBatchAttributeType.FLOAT).build());
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .vertex("a", 2, EBatchAttributeType.FLOAT).template(null, new int[]{0, 1, 2}).build());
        // Template values that are not whole vertices, indices out of them, not triangles
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .vertex("c", 2, EBatchAttributeType.FLOAT).instance("a", 1, EBatchAttributeType.FLOAT)
                .template(new float[]{0, 1, 2}, new int[]{0, 0, 0}).build());
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .vertex("c", 2, EBatchAttributeType.FLOAT).instance("a", 1, EBatchAttributeType.FLOAT)
                .template(new float[]{0, 1}, new int[]{0, 0, 1}).build());
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .instance("a", 1, EBatchAttributeType.FLOAT).template(null, new int[]{0, 1}).build());
        // A template vertex attribute that is not a float
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("f")
                .vertex("c", 1, EBatchAttributeType.INT).instance("a", 1, EBatchAttributeType.FLOAT)
                .template(new float[]{0, 1, 2}, new int[]{0, 1, 2}).build());
    }

    @Test
    void tooManyAttributesAreRefused() {
        BatchFormat.Builder builder = BatchFormat.builder("f");
        for (int i = 0; i < BatchFormat.MAX_ATTRIBUTES; ++i)
            builder.vertex("a" + i, 1, EBatchAttributeType.FLOAT);
        assertThrows(IllegalArgumentException.class, () -> builder.vertex("last", 1, EBatchAttributeType.FLOAT));
    }

    // The program of sprite2D as the driver reports it: read
    @Test
    void aMatchingProgramReadsTheFormat() {
        assertNull(BatchFormats.SPRITE.check(List.of(
                new ShaderAttribute("inColor", 3, ShaderAttribute.GL_FLOAT_VEC4),
                new ShaderAttribute("inFlash", 4, ShaderAttribute.GL_FLOAT_VEC4),
                new ShaderAttribute("inTexRegion", 2, ShaderAttribute.GL_FLOAT_VEC4),
                new ShaderAttribute("aPos", 0, ShaderAttribute.GL_FLOAT_VEC2),
                new ShaderAttribute("inTexCoords", 1, ShaderAttribute.GL_FLOAT_VEC2))));
        // Unused attributes removed by the compiler, built-in inputs
        assertNull(SHAPE.check(List.of(new ShaderAttribute("gl_VertexID", -1, ShaderAttribute.GL_INT),
                new ShaderAttribute("aFlags", 2, ShaderAttribute.GL_UNSIGNED_INT_VEC2))));
    }

    @Test
    void aProgramReadingOtherwiseIsRefused() {
        // Unknown attribute, other location, other size, float for an int, int for a color
        assertNotNull(BatchFormats.SPRITE.check(List.of(new ShaderAttribute("aOther", 0,
                ShaderAttribute.GL_FLOAT_VEC2))));
        assertNotNull(BatchFormats.SPRITE.check(List.of(new ShaderAttribute("aPos", 1,
                ShaderAttribute.GL_FLOAT_VEC2))));
        assertNotNull(BatchFormats.SPRITE.check(List.of(new ShaderAttribute("aPos", 0,
                ShaderAttribute.GL_FLOAT_VEC3))));
        assertNotNull(SHAPE.check(List.of(new ShaderAttribute("aFlags", 2, ShaderAttribute.GL_FLOAT_VEC2))));
        assertNotNull(SHAPE.check(List.of(new ShaderAttribute("aColor", 1, ShaderAttribute.GL_INT_VEC4))));
        // A matrix is not an attribute of a format
        assertNotNull(SHAPE.check(List.of(new ShaderAttribute("aRow0", 0, 0x8B5B))));
    }

    @Test
    void aFormatOfSharedGeometryReadsItsVerticesFromARange() {
        BatchFormat shared = BatchFormat.builder("shared")
                .vertex("aPos", 2, EBatchAttributeType.FLOAT)
                .vertex("aKind", 1, EBatchAttributeType.INT)
                .instance("aTable", 1, EBatchAttributeType.INT)
                .sharedGeometry()
                .build();
        assertTrue(shared.hasSharedGeometry());
        assertTrue(shared.hasInstances());
        assertEquals(12, shared.vertexBytes());
        assertEquals(4, shared.instanceBytes());
        assertNull(shared.templateIndices());
        assertFalse(SHAPE.hasSharedGeometry());

        // Vertices and instances both needed, no template, INT vertices accepted
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("s")
                .vertex("aPos", 2, EBatchAttributeType.FLOAT).sharedGeometry().build());
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("s")
                .instance("aTable", 1, EBatchAttributeType.INT).sharedGeometry().build());
        assertThrows(IllegalArgumentException.class, () -> BatchFormat.builder("s")
                .vertex("aPos", 2, EBatchAttributeType.FLOAT).instance("aTable", 1, EBatchAttributeType.INT)
                .template(new float[]{0, 0, 1, 0, 0, 1}, new int[]{0, 1, 2}).sharedGeometry().build());
    }
}
