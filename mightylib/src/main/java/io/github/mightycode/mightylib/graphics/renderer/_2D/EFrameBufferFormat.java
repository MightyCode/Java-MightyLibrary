package io.github.mightycode.mightylib.graphics.renderer._2D;

import static org.lwjgl.opengl.GL11.GL_RED;
import static org.lwjgl.opengl.GL11.GL_RGBA;
import static org.lwjgl.opengl.GL11.GL_RGBA8;
import static org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE;
import static org.lwjgl.opengl.GL21.GL_SRGB8_ALPHA8;
import static org.lwjgl.opengl.GL30.GL_HALF_FLOAT;
import static org.lwjgl.opengl.GL30.GL_R8;
import static org.lwjgl.opengl.GL30.GL_RGBA16F;

/**
 * The format of the texture of a FrameBuffer: what it stores and how it is read back by a shader.
 */
public enum EFrameBufferFormat {
    /**
     * 8 bits per channel encoded in sRGB: a linear draw is encoded by the card, a gamma draw stored as written; read
     * back in linear. The format of the surface of a view.
     */
    SRGB8_ALPHA8(GL_SRGB8_ALPHA8, GL_RGBA, GL_UNSIGNED_BYTE),
    /** 8 bits per channel, stored and read back as written, from 0 to 1. */
    RGBA8(GL_RGBA8, GL_RGBA, GL_UNSIGNED_BYTE),
    /** 16-bit floats per channel: values above 1 and below 0 are kept, fine steps in the dark. */
    RGBA16F(GL_RGBA16F, GL_RGBA, GL_HALF_FLOAT),
    /** One channel of 8 bits, red, from 0 to 1 (a mask: the occlusion image of the 2D lighting). */
    R8(GL_R8, GL_RED, GL_UNSIGNED_BYTE);

    private final int internalFormat;
    private final int pixelFormat;
    private final int type;

    EFrameBufferFormat(int internalFormat, int pixelFormat, int type) {
        this.internalFormat = internalFormat;
        this.pixelFormat = pixelFormat;
        this.type = type;
    }

    /** The internal format given to glTexImage2D. */
    public int internalFormat() { return internalFormat; }

    // The pixel format and type given to glTexImage2D with no data
    int pixelFormat() { return pixelFormat; }

    int pixelType() { return type; }
}
