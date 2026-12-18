package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.SVGTestAccess;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

// The table of a draw into a texture image, without GL: colors in their layers, currentColor, drawn range, handles
class SVGImageTableTest {
    // A red square in a group of opacity 0.5 (a layer), a square of currentColor of its own opacity 0.5
    private static final String BODY = "<g opacity='0.5'><rect width='4' height='4' fill='#ff0000'/></g>"
            + "<rect x='8' width='4' height='4' fill='currentColor' opacity='0.5'/>";
    private static final int GREEN = 0x00FF00FF;

    private final SVGImageTable table = new SVGImageTable();
    private final SVGGeometry geometry = new SVGGeometryBuilder().build(SVGTestAccess.readBody(BODY), 0, "test");

    @Test
    void asTheFileHasItsElements() {
        assertEquals(2, geometry.elementCount());
        int texels = table.write(geometry, null, null, GREEN, true, 0, 1);
        assertEquals(2 * SVGGeometry.TABLE_TEXELS, texels);
        int[] t = table.table();
        // In its layer: the opacity of the group laid by the rasterizer, not in the color
        assertEquals(0xFF0000FF, t[6]);
        // currentColor set, its own opacity kept (one paint only)
        assertEquals(0x00FF0080, t[12 + 6]);
        assertEquals(Float.floatToRawIntBits(1f), t[0], "the transformation of the file");
        assertEquals(SVGImageTable.DRAWN, t[8]);
        assertEquals(0, t[12 + 8], "outside of the range drawn");
    }

    @Test
    void theHandlesOfARenderer() {
        float[] matrices = {1f, 0f, 0f, 1f, 3f, 0f, 1f, 0f, 0f, 1f, 0f, 0f};
        table.write(geometry, null, new SVGImageTable.IOverrides() {
            @Override
            public float[] matrices() {
                return matrices;
            }

            @Override
            public boolean drawn(int element) {
                return true;
            }

            @Override
            public boolean replaced(int element, boolean stroke) {
                return element == 1 && !stroke;
            }

            @Override
            public int replacement(int element, boolean stroke) {
                return 0x0000FFFF;
            }

            @Override
            public float factor(int element, int channel) {
                return element == 0 && channel == 0 ? 0.5f : 1f;
            }

            @Override
            public float alphaInLayer(int element) {
                return element == 0 ? 0.5f : 1f;
            }

            @Override
            public float kindAlpha(int element, boolean stroke) {
                return 1f;
            }
        }, GREEN, true, 0, 2);
        int[] t = table.table();
        assertEquals(Float.floatToRawIntBits(3f), t[2], "moved by its handle");
        assertEquals(0x80000080, t[6], "red halved, alpha of the handle");
        assertEquals(0x0000FF80, t[12 + 6], "replaced, its own opacity kept");
        assertEquals(SVGImageTable.DRAWN, t[8]);
        assertEquals(SVGImageTable.DRAWN | SVGImageTable.FILL_REPLACED, t[12 + 8]);
    }
}
