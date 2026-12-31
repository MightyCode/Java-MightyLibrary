package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLStateCache;
import io.github.mightycode.mightylib.graphics.internal.IGlowSurface;
import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.IRenderTextureBindable;
import io.github.mightycode.mightylib.graphics.utils.GenDeleteResources;
import io.github.mightycode.mightylib.utils.Logger;
import org.lwjgl.BufferUtils;

import java.nio.IntBuffer;
import java.util.function.BooleanSupplier;

import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL12.GL_CLAMP_TO_EDGE;
import static org.lwjgl.opengl.GL20.glDrawBuffers;
import static org.lwjgl.opengl.GL30.*;

/**
 * What glows of the image of a view, chosen by its draws (Material.setGlow): a second color image of its surface,
 * linear and in floats, written by the 2D shaders with the color (mlGlowColor of utils/light2D.glsl) and read by the
 * effects that ask for it (ScreenEffect2D.readsGlow). Mixed as the colors are, so that what is drawn over a glow hides
 * it. Nothing of it is made nor written until a draw glows: it is opened then, black, in the middle of the frame (what
 * was drawn before does not glow), and closed when the effects are applied. Main thread.
 */
public final class GlowImage implements IGlowSurface, IRenderTextureBindable {
    private static final float[] BLACK = new float[4];

    private final GLContext owner = GLContext.current();
    private final FrameBuffer surface;
    // Whether an effect will read it this frame, asked at the first draw that glows
    private final BooleanSupplier wanted;
    private final IntBuffer both = BufferUtils.createIntBuffer(2).put(0, GL_COLOR_ATTACHMENT0)
            .put(1, GL_COLOR_ATTACHMENT1);
    // 0 until a draw glows, of the size of the surface when it was made
    private int texture;
    private int textureWidth;
    private int textureHeight;
    private boolean open;
    // The draws write it now, with the colors
    private boolean written;
    private boolean failed;

    public GlowImage(FrameBuffer surface, BooleanSupplier wanted) {
        this.surface = surface;
        this.wanted = wanted;
        owner.addGlowSurface(this);
    }

    /** A draw glowed since the image was last closed. */
    public boolean isOpen() {
        return open;
    }

    public boolean isCreated() {
        return texture != 0;
    }

    @Override
    public boolean isBound() {
        return surface.isBound();
    }

    @Override
    public float beforeDraw(boolean writes, float glow) {
        if (!open) {
            if (!writes || glow <= 0f || failed || !wanted.getAsBoolean() || !open())
                return 0f;
        } else if (writes != written) {
            write(writes);
        }
        return writes ? glow : 0f;
    }

    @Override
    public void cleared() {
        if (!open)
            return;
        if (!written)
            write(true);
        glClearBufferfv(GL_COLOR, 1, BLACK);
    }

    /**
     * No draw writes it anymore, its surface bound: read by the effects until forget. Taken off the surface: the last
     * pass of an effect may write there while it reads this image.
     */
    public void close() {
        if (!open)
            return;
        if (written)
            write(false);
        attach(0);
    }

    /** The effects are applied: nothing glows until the next draw that does. */
    public void forget() {
        open = false;
    }

    // Two images of different sizes attached together are drawn in the smaller one
    @Override
    public void resizing() {
        close();
        forget();
    }

    // Its surface bound, called between the draws of a batch being sent: no other framebuffer is bound here
    private boolean open() {
        if (texture != 0 && (textureWidth != surface.getWidth() || textureHeight != surface.getHeight()))
            deleteTexture();
        if (texture == 0) {
            if (!create())
                return false;
        } else {
            attach(texture);
        }

        open = true;
        write(true);
        GLStateCache state = owner.state();
        boolean scissor = state.isEnabled(GLStateCache.SCISSOR_TEST);
        if (scissor)
            state.capability(GLStateCache.SCISSOR_TEST, false);
        glClearBufferfv(GL_COLOR, 1, BLACK);
        if (scissor)
            state.capability(GLStateCache.SCISSOR_TEST, true);
        if (Logger.isGLErrorCheck())
            Logger.CheckOpenGLError("Open the glow image");
        return true;
    }

    private void write(boolean write) {
        written = write;
        if (write)
            glDrawBuffers(both);
        else
            glDrawBuffer(GL_COLOR_ATTACHMENT0);
    }

    private static void attach(int texture) {
        glFramebufferTexture2D(GL_FRAMEBUFFER, GL_COLOR_ATTACHMENT1, GL_TEXTURE_2D, texture, 0);
    }

    private boolean create() {
        texture = GenDeleteResources.GenTexture();
        textureWidth = surface.getWidth();
        textureHeight = surface.getHeight();
        GLStateCache state = owner.state();
        state.bindTexture(GL_TEXTURE_2D, texture);
        glTexImage2D(GL_TEXTURE_2D, 0, EFrameBufferFormat.RGBA16F.internalFormat(), textureWidth, textureHeight, 0,
                GL_RGBA, GL_HALF_FLOAT, 0);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
        state.bindTexture(GL_TEXTURE_2D, 0);
        attach(texture);
        Logger.CheckOpenGLError("Create the glow image");
        if (glCheckFramebufferStatus(GL_FRAMEBUFFER) == GL_FRAMEBUFFER_COMPLETE)
            return true;

        failed = true;
        attach(0);
        deleteTexture();
        Logger.Error(Logger.CATEGORY_GL, "The surface of a view takes no glow image on this card: nothing glows by "
                + "Material.setGlow");
        return false;
    }

    private void deleteTexture() {
        if (texture != 0)
            GenDeleteResources.DeleteTexture(texture);
        texture = 0;
    }

    /** Its view is left. */
    public void release() {
        if (surface.isBound())
            close();
        written = false;
        open = false;
        owner.removeGlowSurface(this);
        deleteTexture();
    }

    // ---- Texture ----

    @Override
    public void bindRenderTexture(int position) {
        GLContext.currentState().activeTexture(position);
        GLContext.currentState().bindTexture(GL_TEXTURE_2D, texture);
    }

    @Override
    public int getRenderTextureId() {
        return texture;
    }

    @Override
    public int getWidth() {
        return surface.getWidth();
    }

    @Override
    public int getHeight() {
        return surface.getHeight();
    }
}
