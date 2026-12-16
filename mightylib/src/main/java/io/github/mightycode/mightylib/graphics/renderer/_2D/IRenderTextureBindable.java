package io.github.mightycode.mightylib.graphics.renderer._2D;

/**
 * A texture that was rendered into (a frame buffer), bound to a texture unit for a draw.
 */
public interface IRenderTextureBindable {
    void bindRenderTexture(int position);

    int getWidth();
    int getHeight();

    int getRenderTextureId();
}
