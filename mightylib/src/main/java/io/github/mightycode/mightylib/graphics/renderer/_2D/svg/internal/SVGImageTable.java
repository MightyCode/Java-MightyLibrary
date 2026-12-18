package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

import io.github.mightycode.mightylib.resources.svg.ESVGPaintType;
import org.joml.Matrix3x2fc;

/*
 * The table of a draw of an SVG geometry into a texture image (the format of SVGRenderer: SVGGeometry.TABLE_TEXELS per
 * element, the rows of its model, its fill and stroke colors, its flags): the model of each element into the user
 * units of the root (the rasterizer projects the root onto the image), its colors with the opacities in its layers
 * (Element.opacityInLayer: the layers are laid with their opacity by the rasterizer), neither the opacity nor the tint
 * of the renderer (laid on the quad of the image). Reused, grown with the geometry. Main thread.
 */
public final class SVGImageTable {
    // The flags of an element in the table (as SVGRenderer)
    public static final int DRAWN = 1;
    public static final int FILL_REPLACED = 2;
    public static final int STROKE_REPLACED = 4;

    private int[] table = new int[12 * 16];

    /*
     * The handles of a renderer, as the table reads them: matrices of the elements into the root (6 floats each:
     * m00, m01, m10, m11, m20, m21), drawn, replacing colors, factors of their colors and their alpha without the
     * opacities of the layers the handles make (extra layers of ISVGImageSource)
     */
    public interface IOverrides {
        float[] matrices();

        boolean drawn(int element);

        boolean replaced(int element, boolean stroke);

        int replacement(int element, boolean stroke);

        // Red, green, blue (0 to 2)
        float factor(int element, int channel);

        float alphaInLayer(int element);

        // The alpha factor of the fill or the stroke (an animated fill-opacity or stroke-opacity)
        float kindAlpha(int element, boolean stroke);
    }

    public int[] table() {
        return table;
    }

    /*
     * Writes the table of the geometry, the elements of [first, end) drawn (as the file or the handles draw them), the
     * others hidden; overrides null: the elements as the file has them. Returns its texel count.
     */
    public int write(SVGGeometry geometry, int[] gradientRows, IOverrides overrides, int currentColor,
                     boolean currentColorSet, int first, int end) {
        int count = geometry.elementCount();
        if (table.length < count * 12)
            table = new int[Math.max(count * 12, table.length * 2)];
        float[] matrices = overrides == null ? null : overrides.matrices();
        for (int element = 0; element < count; ++element) {
            SVGGeometry.Element shape = geometry.element(element);
            int at = element * 12;
            if (matrices != null) {
                int m = element * 6;
                table[at] = Float.floatToRawIntBits(matrices[m]);
                table[at + 1] = Float.floatToRawIntBits(matrices[m + 2]);
                table[at + 2] = Float.floatToRawIntBits(matrices[m + 4]);
                table[at + 3] = Float.floatToRawIntBits(matrices[m + 1]);
                table[at + 4] = Float.floatToRawIntBits(matrices[m + 3]);
                table[at + 5] = Float.floatToRawIntBits(matrices[m + 5]);
            } else {
                Matrix3x2fc e = shape.transform();
                table[at] = Float.floatToRawIntBits(e.m00());
                table[at + 1] = Float.floatToRawIntBits(e.m10());
                table[at + 2] = Float.floatToRawIntBits(e.m20());
                table[at + 3] = Float.floatToRawIntBits(e.m01());
                table[at + 4] = Float.floatToRawIntBits(e.m11());
                table[at + 5] = Float.floatToRawIntBits(e.m21());
            }
            table[at + 6] = color(shape, element, SVGGeometry.KIND_FILL, gradientRows, overrides, currentColor,
                    currentColorSet);
            table[at + 7] = color(shape, element, SVGGeometry.KIND_STROKE, gradientRows, overrides, currentColor,
                    currentColorSet);
            boolean drawn = element >= first && element < end
                    && (overrides == null ? shape.visibleInFile() : overrides.drawn(element));
            int flags = drawn ? DRAWN : 0;
            if (overrides != null && overrides.replaced(element, false))
                flags |= FILL_REPLACED;
            if (overrides != null && overrides.replaced(element, true))
                flags |= STROKE_REPLACED;
            table[at + 8] = flags;
            table[at + 9] = 0;
            table[at + 10] = 0;
            table[at + 11] = 0;
        }
        return count * SVGGeometry.TABLE_TEXELS;
    }

    // The color of a part, as SVGRenderer.color without the renderer and with the opacities in its layers
    private static int color(SVGGeometry.Element shape, int element, int kind, int[] gradientRows,
                             IOverrides overrides, int currentColor, boolean currentColorSet) {
        boolean stroke = SVGGeometry.PaintsStroke(kind);
        boolean replaced = overrides != null && overrides.replaced(element, stroke);
        int gradient = shape.gradient(kind);
        boolean gradientDrawn = !replaced && gradient >= 0 && gradientRows != null;
        int rgba = replaced ? overrides.replacement(element, stroke)
                : gradientDrawn ? 0xFFFFFFFF
                : shape.type(kind) == ESVGPaintType.CURRENT_COLOR && currentColorSet ? currentColor
                : shape.color(kind);
        float alpha = (rgba & 0xFF) / 255f * shape.opacityInLayer(kind);
        if (overrides == null)
            return (rgba & 0xFFFFFF00) | Byte(alpha);
        return (Byte(((rgba >>> 24) & 0xFF) / 255f * overrides.factor(element, 0)) << 24)
                | (Byte(((rgba >>> 16) & 0xFF) / 255f * overrides.factor(element, 1)) << 16)
                | (Byte(((rgba >>> 8) & 0xFF) / 255f * overrides.factor(element, 2)) << 8)
                | Byte(alpha * overrides.alphaInLayer(element) * overrides.kindAlpha(element, stroke));
    }

    private static int Byte(float value) {
        return Math.round(Math.max(0f, Math.min(1f, value)) * 255f);
    }
}
