package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

/*
 * What an SVG texture image is made of when the rasterizer makes it, at the start of the rendering of a frame (main
 * thread): the geometry of its level and the table of its elements. A shared image has the source of its file
 * (SVGTextureCache: the elements as the file has them); an image of its own has the one of its renderer (its handles).
 */
public interface ISVGImageSource {
    /*
     * Gets ready to make the image now, at its level (SVGTextureImage.level): false when it can't be made at this
     * frame (that level not built yet: asked; its file gone), the request then kept for the next frame or dropped by
     * the cache when the image is
     */
    boolean prepare(SVGTextureImage image);

    // The geometry prepared (its level built, its range on the GPU)
    SVGGeometry geometry();

    // The rows of the gradient table of the geometry prepared, null without gradients or when the table was full
    int[] gradientRows();

    /*
     * Writes the table of a draw of the geometry prepared (SVGGeometry.TABLE_TEXELS per element: rows of the model of
     * each element into the user units of the root, colors with their opacities in their layers, flags), only the
     * elements of [first, end) drawn; returns its texel count. The table grows when too short: the array to use is
     * returned by table().
     */
    int writeTable(int first, int end);

    int[] table();

    // The layers of opacity besides those of the geometry (a handle that fades a group), in the order of the document
    int extraLayerCount();

    int extraLayerFirst(int layer);

    // Exclusive
    int extraLayerEnd(int layer);

    float extraLayerOpacity(int layer);
    // After a prepare that returned true, the image made or not: what was prepared let go (no geometry kept)
    void finished();
}
