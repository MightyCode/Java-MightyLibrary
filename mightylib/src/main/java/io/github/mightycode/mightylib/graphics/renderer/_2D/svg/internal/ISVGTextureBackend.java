package io.github.mightycode.mightylib.graphics.renderer._2D.svg.internal;

/*
 * Where the SVG texture images go and how they are made (SVGTextureAtlas with OpenGL; the tests give their own): a
 * place per image (a region of a page, or a texture of its own for a large one), the rasterization of an image from its
 * source into its place. Main thread, in the main context of the engine.
 */
public interface ISVGTextureBackend {
    /*
     * Places the image at its size (SVGTextureImage.place: its object, material and texture coordinates) during the
     * frame frame; false when it can't (the image is not made at this frame)
     */
    boolean place(SVGTextureImage image, long frame);

    // The place of the image is given back, drawn until the end of the frame frame (reused frames later)
    void release(SVGTextureImage image, long frame);

    /*
     * Makes the image from its source (prepared: SVGTextureImage.level and box) into its place; false when it can't
     * now (the shaders still loading): asked again at the next frame
     */
    boolean rasterize(SVGTextureImage image, ISVGImageSource source);

    // A new frame: the places given back long enough ago are free, the pages left empty deleted
    void beginFrame(long frame);

    // The bytes of its textures on the GPU
    long bytes();

    // The pages of the atlas held, and the textures of their own (large images)
    int pageCount();

    int ownTextureCount();

    // The places given back and not free yet (regions and textures of their own, deleted by a later beginFrame)
    int pendingReleases();

    // The largest size of an image on an axis (GL_MAX_TEXTURE_SIZE)
    int maxTextureSize();

    // The engine stops: every texture and object deleted
    void close();
}
