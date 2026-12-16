package io.github.mightycode.mightylib.resources.texture;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.IGLSharedState;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.BufferUtils;

import java.nio.ByteBuffer;

import static org.lwjgl.opengl.GL13.*;

/**
 * State shared by the textures (GLResources.shared): the GL textures bound in place of a texture that is not loaded
 * yet (draws nothing instead of failing) or that failed, created at the first use; and frees the pixel buffers of
 * the TextureUploader of the current context's group once nothing is left to send. Deleted with GLResources. Main
 * thread only.
 */
final class TexturePlaceholders implements IGLSharedState {
    private int placeholderId = -1;

    // 1x1 transparent 2D texture
    int placeholderId() {
        if (placeholderId == -1) {
            placeholderId = GenDeleteResources.GenTexture();
            GLContext.currentState().bindTexture(GL_TEXTURE_2D, placeholderId);
            ByteBuffer transparent = BufferUtils.createByteBuffer(4);
            glTexImage2D(GL_TEXTURE_2D, 0, Texture.InternalFormat(ETextureColorSpace.SRGB), 1, 1, 0, GL_RGBA,
                    GL_UNSIGNED_BYTE, transparent);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            Logger.CheckOpenGLError("Create placeholder texture");
        }

        return placeholderId;
    }

    // The buffers of the upload of the current context's group (the windows of this engine)
    private static void releaseUploadBuffers() {
        TextureUploader uploader = TextureUploader.currentOrNull();
        if (uploader != null)
            uploader.releaseBuffers();
    }

    @Override
    public void loadingIdle() {
        releaseUploadBuffers();
    }

    @Override
    public void delete() {
        // Without a current context (no window left), the end of the group deletes them
        releaseUploadBuffers();

        if (placeholderId != -1) {
            GenDeleteResources.DeleteTexture(placeholderId);
            placeholderId = -1;
        }
    }
}
