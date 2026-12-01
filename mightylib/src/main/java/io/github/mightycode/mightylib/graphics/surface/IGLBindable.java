package io.github.mightycode.mightylib.graphics.surface;

/**
 * What binding a texture needs: its parameters (TextureParameters) and its texture type.
 */
public interface IGLBindable {
    int getQualityType();
    int getTextureType();
}
