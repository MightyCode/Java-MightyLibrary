package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.surface.IGLBindable;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;

import static org.lwjgl.opengl.GL30.*;

/**
 * An off-screen target: what is drawn while it is bound goes into a texture of its size, which can then be drawn. Used
 * and deleted in the context that created it.
 */
public final class FrameBuffer implements IRenderTextureBindable {
    // Framebuffers are not shared between contexts: it is used and deleted in the context that created it
    private final GLContext owner = GLContext.current();
    private int fbo;
    private int rbo;

    private final int width;
    private final int height;

    private int renderTextureId;

    public FrameBuffer(IGLBindable bindable, int width, int height){
        this.width = width;
        this.height = height;

        fbo = 0;
        rbo = 0;
        renderTextureId = 0;

        fbo = GenDeleteResources.GenFramebuffers();
        Logger.CheckOpenGLError("Generate FrameBuffer : " + fbo);

        bindFrameBuffer();
        update(bindable);
        unbindFrameBuffer();
    }

    private void update(IGLBindable bindable){
        renderTextureId = GenDeleteResources.GenTexture();

        GLContext.currentState().bindTexture(GL_TEXTURE_2D, renderTextureId);
        Logger.CheckOpenGLError("Generate Texture : " + renderTextureId);

        // Always sRGB: a linear draw is encoded by the card (GL_FRAMEBUFFER_SRGB), a gamma draw is stored as written;
        // read back in linear (the final pass encodes it again)
        glTexImage2D(GL_TEXTURE_2D, 0, GL_SRGB8_ALPHA8, width, height, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0);
        Logger.CheckOpenGLError("Texture Image 2D : " + renderTextureId);

        TextureParameters.applyParameters(bindable);
        // A render target has no up-to-date mipmaps: a mipmap filter becomes its base filter
        int minFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER);
        if (minFilter == GL_LINEAR_MIPMAP_LINEAR || minFilter == GL_LINEAR_MIPMAP_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        else if (minFilter == GL_NEAREST_MIPMAP_LINEAR || minFilter == GL_NEAREST_MIPMAP_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        Logger.CheckOpenGLError("Texture Parameters : " + renderTextureId);

        GLContext.currentState().bindTexture(GL_TEXTURE_2D, 0);
        Logger.CheckOpenGLError("Bind Texture : " + renderTextureId);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, renderTextureId, 0);
        Logger.CheckOpenGLError("FrameBuffer Texture 2D : " + renderTextureId);

        rbo = GenDeleteResources.GenRenderBuffers();
        Logger.CheckOpenGLError("Generate RenderBuffer : " + rbo);
        glBindRenderbuffer(GL_RENDERBUFFER, rbo);
        Logger.CheckOpenGLError("Bind RenderBuffer : " + rbo);
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, width, height);
        Logger.CheckOpenGLError("RenderBuffer Storage : " + rbo);
        glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, rbo);
        Logger.CheckOpenGLError("FrameBuffer RenderBuffer : " + rbo);

        if(glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            Logger.Error(Logger.CATEGORY_GL, "The framebuffer " + fbo + " is not complete");
    }

    /** The filter of the texture when it is drawn, minified or magnified: GL_NEAREST or GL_LINEAR. */
    public void setFilter(int filter){
        if (filter != GL_NEAREST && filter != GL_LINEAR)
            throw new IllegalArgumentException("The filter of a framebuffer is GL_NEAREST or GL_LINEAR: " + filter);

        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, renderTextureId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        Logger.CheckOpenGLError("Filter of the framebuffer texture : " + renderTextureId);
    }

    public void bindFrameBuffer(){
        if (Logger.isGLErrorCheck() && GLContext.current() != owner)
            throw new IllegalStateException("The framebuffer " + fbo + " belongs to the OpenGL context " + owner.getName()
                    + ", the current one is " + GLContext.current().getName());

        // The batched draws asked before go to the framebuffer they were asked for
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, fbo);
        Logger.CheckOpenGLError("Bind FrameBuffer : " + fbo);
    }


    public void unbindFrameBuffer(){
        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        glBindFramebuffer(GL_FRAMEBUFFER, 0);
        Logger.CheckOpenGLError("Unbind FrameBuffer : " + fbo);
    }


    public void bindRenderTexture(){
        bindRenderTexture(0);
    }

    @Override
    public void bindRenderTexture(int position){
        GLContext.currentState().activeTexture(position);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, renderTextureId);

        // Called for each draw: avoid building the message when checks are disabled
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Bind Texture : " + renderTextureId);
    }

    public void unbindRenderTexture(){
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, 0);
        Logger.CheckOpenGLError("Unbind Texture : " + renderTextureId);
    }

    @Override
    public int getWidth() { return width; }

    @Override
    public int getHeight() { return height; }

    @Override
    public int getRenderTextureId(){
        return renderTextureId;
    }

    public void unload(){
        owner.deleteFramebuffer(fbo);
        Logger.CheckOpenGLError("Delete FrameBuffer : " + fbo);

        GenDeleteResources.DeleteTexture(renderTextureId);
        Logger.CheckOpenGLError("Delete Texture : " + renderTextureId);

        owner.deleteRenderbuffer(rbo);
        Logger.CheckOpenGLError("Delete RenderBuffer : " + rbo);
    }
}
