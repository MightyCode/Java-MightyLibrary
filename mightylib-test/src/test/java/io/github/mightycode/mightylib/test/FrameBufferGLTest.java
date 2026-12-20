package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import org.junit.jupiter.api.Test;
import org.lwjgl.BufferUtils;

import java.nio.FloatBuffer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.opengl.GL30C.*;

// The formats of a framebuffer, its depth-stencil buffer left out, and the target bound before it given back
@MightySceneTest(config = SceneRunnerTest.Config.class)
class FrameBufferGLTest {
    private static FrameBuffer create(EFrameBufferFormat format, boolean depthStencil) {
        return new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS),
                4, 4, format, depthStencil);
    }

    @Test
    void aFloatFramebufferKeepsValuesAboveOne(SceneRunner runner) {
        runner.frames(1);
        FrameBuffer frameBuffer = create(EFrameBufferFormat.RGBA16F, false);
        try {
            frameBuffer.bindFrameBuffer();
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER));
            glClearBufferfv(GL_COLOR, 0, new float[]{2.5f, 0.25f, 0f, 1f});
            frameBuffer.unbindFrameBuffer();

            FloatBuffer texels = BufferUtils.createFloatBuffer(4 * 4 * 4);
            frameBuffer.bindRenderTexture(0);
            glGetTexImage(GL_TEXTURE_2D, 0, GL_RGBA, GL_FLOAT, texels);
            assertEquals(2.5f, texels.get(0), 1e-3f);
            assertEquals(0.25f, texels.get(1), 1e-3f);
            assertEquals(EFrameBufferFormat.RGBA16F, frameBuffer.getFormat());
            assertFalse(frameBuffer.hasDepthStencil());
        } finally {
            frameBuffer.unload();
        }
    }

    @Test
    void unbindingGivesBackTheTargetBoundBefore(SceneRunner runner) {
        runner.frames(1);
        GLContext context = GLContext.current();
        int before = context.boundFramebuffer();
        FrameBuffer first = create(EFrameBufferFormat.SRGB8_ALPHA8, true);
        FrameBuffer second = create(EFrameBufferFormat.RGBA8, false);
        try {
            first.bindFrameBuffer();
            second.bindFrameBuffer();
            assertTrue(second.isBound());
            assertEquals(context.boundFramebuffer(), glGetInteger(GL_FRAMEBUFFER_BINDING));
            assertEquals(GL_FRAMEBUFFER_COMPLETE, glCheckFramebufferStatus(GL_FRAMEBUFFER), "complete without depth");

            // Bound twice on top: one unbind is enough
            second.bindFrameBuffer();
            second.unbindFrameBuffer();
            assertTrue(first.isBound());
            assertEquals(context.boundFramebuffer(), glGetInteger(GL_FRAMEBUFFER_BINDING));

            first.unbindFrameBuffer();
            assertEquals(before, context.boundFramebuffer());
            assertEquals(before, glGetInteger(GL_FRAMEBUFFER_BINDING));
        } finally {
            first.unload();
            second.unload();
        }
    }
}
