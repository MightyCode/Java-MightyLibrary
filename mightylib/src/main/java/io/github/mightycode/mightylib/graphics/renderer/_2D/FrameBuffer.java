package io.github.mightycode.mightylib.graphics.renderer._2D;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.IGlowSurface;
import io.github.mightycode.mightylib.graphics.surface.IGLBindable;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;

import static org.lwjgl.opengl.GL30.*;

/**
 * An off-screen target: what is drawn while it is bound goes into a texture of its size, which can then be drawn. Used
 * and deleted in the context that created it. Unbinding it binds again the target bound before it (another
 * framebuffer, or the window).
 */
public final class FrameBuffer implements IRenderTextureBindable {
    // Framebuffers are not shared between contexts: it is used and deleted in the context that created it
    private final GLContext owner = GLContext.current();
    private int fbo;
    private int rbo;

    private int width;
    private int height;
    private final EFrameBufferFormat format;
    private final boolean depthStencil;

    private int renderTextureId;
    private int filter;

    /** An sRGB target with a depth-stencil buffer (the surface of a view). */
    public FrameBuffer(IGLBindable bindable, int width, int height){
        this(bindable, width, height, EFrameBufferFormat.SRGB8_ALPHA8, true);
    }

    /**
     * A target of the given format, with or without a depth-stencil buffer (needed only by the depth test and the
     * stencil). bindable: the parameters of its texture (filter, wrapping).
     */
    public FrameBuffer(IGLBindable bindable, int width, int height, EFrameBufferFormat format, boolean depthStencil){
        if (format == null)
            throw new IllegalArgumentException("The format of a framebuffer is not null");
        this.width = width;
        this.height = height;
        this.format = format;
        this.depthStencil = depthStencil;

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

        allocateTexture();

        TextureParameters.applyParameters(bindable);
        // A render target has no up-to-date mipmaps: a mipmap filter becomes its base filter
        int minFilter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER);
        if (minFilter == GL_LINEAR_MIPMAP_LINEAR || minFilter == GL_LINEAR_MIPMAP_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        else if (minFilter == GL_NEAREST_MIPMAP_LINEAR || minFilter == GL_NEAREST_MIPMAP_NEAREST)
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
        filter = glGetTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER);
        Logger.CheckOpenGLError("Texture Parameters : " + renderTextureId);

        GLContext.currentState().bindTexture(GL_TEXTURE_2D, 0);
        Logger.CheckOpenGLError("Bind Texture : " + renderTextureId);
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT0, GL_TEXTURE_2D, renderTextureId, 0);
        Logger.CheckOpenGLError("FrameBuffer Texture 2D : " + renderTextureId);

        if (depthStencil) {
            rbo = GenDeleteResources.GenRenderBuffers();
            Logger.CheckOpenGLError("Generate RenderBuffer : " + rbo);
            glBindRenderbuffer(GL_RENDERBUFFER, rbo);
            Logger.CheckOpenGLError("Bind RenderBuffer : " + rbo);
            allocateDepthStencil();
            glFramebufferRenderbuffer(GL_FRAMEBUFFER, GL_DEPTH_STENCIL_ATTACHMENT, GL_RENDERBUFFER, rbo);
            Logger.CheckOpenGLError("FrameBuffer RenderBuffer : " + rbo);
        }

        checkComplete();
    }

    // Its texture bound
    private void allocateTexture() {
        // In sRGB (the default), a linear draw is encoded by the card (GL_FRAMEBUFFER_SRGB), a gamma draw is stored as
        // written; read back in linear (the final pass encodes it again)
        glTexImage2D(GL_TEXTURE_2D, 0, format.internalFormat(), width, height, 0, format.pixelFormat(),
                format.pixelType(), 0);
        Logger.CheckOpenGLError("Texture Image 2D : " + renderTextureId);
    }

    // Its renderbuffer bound
    private void allocateDepthStencil() {
        glRenderbufferStorage(GL_RENDERBUFFER, GL_DEPTH24_STENCIL8, width, height);
        Logger.CheckOpenGLError("RenderBuffer Storage : " + rbo);
    }

    private void checkComplete() {
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) != GL_FRAMEBUFFER_COMPLETE)
            Logger.Error(Logger.CATEGORY_GL, "The framebuffer " + fbo + " is not complete");
    }

    // Gives it another size, its image lost: the same OpenGL objects, so that those who hold it still draw and read it.
    // Not bound by the caller (the target bound before is given back)
    void resize(int width, int height) {
        if (width == this.width && height == this.height)
            return;

        this.width = width;
        this.height = height;
        bindFrameBuffer();
        IGlowSurface glow = owner.boundGlowSurface();
        if (glow != null)
            glow.resizing();
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, renderTextureId);
        allocateTexture();
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, 0);
        if (depthStencil) {
            glBindRenderbuffer(GL_RENDERBUFFER, rbo);
            allocateDepthStencil();
        }
        checkComplete();
        unbindFrameBuffer();
    }

    /** The filter of the texture when it is drawn, minified or magnified: GL_NEAREST or GL_LINEAR. */
    public void setFilter(int filter){
        if (filter != GL_NEAREST && filter != GL_LINEAR)
            throw new IllegalArgumentException("The filter of a framebuffer is GL_NEAREST or GL_LINEAR: " + filter);

        GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, renderTextureId);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, filter);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, filter);
        this.filter = filter;
        // Changed at each frame by the screen effects: no message built when checks are disabled
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Filter of the framebuffer texture : " + renderTextureId);
    }

    /** The filter of the texture when it is drawn minified: GL_NEAREST or GL_LINEAR. */
    public int getFilter() {
        return filter;
    }

    public void bindFrameBuffer(){
        if (Logger.isGLErrorCheck() && GLContext.current() != owner)
            throw new IllegalStateException("The framebuffer " + fbo + " belongs to the OpenGL context " + owner.getName()
                    + ", the current one is " + GLContext.current().getName());

        // The batched draws asked before go to the target they were asked for
        owner.bindFramebuffer(fbo);
        // Bound several times per frame by the effects: no message built when checks are disabled
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Bind FrameBuffer : " + fbo);
    }

    /** Binds again the target bound before this one: another framebuffer, or the window. */
    public void unbindFrameBuffer(){
        owner.unbindFramebuffer(fbo);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Unbind FrameBuffer : " + fbo);
    }

    /** True while the draws go to this framebuffer. */
    public boolean isBound() {
        return owner.boundFramebuffer() == fbo;
    }

    public EFrameBufferFormat getFormat() { return format; }

    /** True when it has a depth-stencil buffer. */
    public boolean hasDepthStencil() { return depthStencil; }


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

        if (rbo != 0) {
            owner.deleteRenderbuffer(rbo);
            Logger.CheckOpenGLError("Delete RenderBuffer : " + rbo);
        }
    }
}
