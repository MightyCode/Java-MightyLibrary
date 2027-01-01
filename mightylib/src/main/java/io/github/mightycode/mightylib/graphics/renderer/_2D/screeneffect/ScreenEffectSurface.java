package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.renderer._2D.EFrameBufferFormat;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * A work surface of a full screen effect, declared in its constructor ({@link ScreenEffect2D#surface}): a part of
 * the size of the view in virtual pixels (the same when its surface is as fine as its window), in the format of its
 * surface unless another is given, read with a linear filter. The passes of the effect write into it and read it
 * ({@link ScreenEffectRoute}). It is made at the first frame a pass uses it, transparent black, and keeps its content
 * from a frame to the next; made again when the view changes size, deleted when the effect leaves its chain. Main
 * thread.
 */
public final class ScreenEffectSurface {
    // The multiple of a rounded scale (270 * (1 / 3f)) is not pushed to the next pixel
    private static final double ROUNDING = 1e-3;
    private static final float[] TRANSPARENT = new float[4];

    private final ScreenEffect2D effect;
    private final float scale;
    // Null: the one of the surface of the view
    private final EFrameBufferFormat format;
    private int width;
    private int height;
    // Null until a pass uses it
    private FrameBuffer buffer;

    ScreenEffectSurface(ScreenEffect2D effect, float scale, EFrameBufferFormat format) {
        if (!(scale > 0f && scale <= 1f))
            throw new IllegalArgumentException("The scale of a work surface is above 0, at most 1: " + scale);
        this.effect = effect;
        this.scale = scale;
        this.format = format;
    }

    /** Its part of the width and of the height of the view, above 0 and at most 1. */
    public float scale() {
        return scale;
    }

    /**
     * Its width in pixels, rounded up; known from the first frame of the effect in a chain (from its passes() hook
     * on), 0 before.
     */
    public int width() {
        return width;
    }

    /** Its height in pixels, rounded up; 0 before the first frame of the effect in a chain. */
    public int height() {
        return height;
    }

    /** True once a pass has used it: it takes memory on the card. */
    public boolean isCreated() {
        return buffer != null;
    }

    // ---- Chain ----

    ScreenEffect2D effect() {
        return effect;
    }

    // Follows the size of the view in virtual pixels, before the passes of a frame are asked; without GL
    void size(int viewWidth, int viewHeight) {
        width = Scaled(viewWidth, scale);
        height = Scaled(viewHeight, scale);
    }

    private static int Scaled(int size, float scale) {
        return Math.max(1, (int) Math.ceil((double) size * scale - ROUNDING));
    }

    // Its framebuffer, of its size and format; the scissor is disabled
    void ensure(FrameBuffer view) {
        EFrameBufferFormat wanted = format == null ? view.getFormat() : format;
        if (buffer != null && buffer.getWidth() == width && buffer.getHeight() == height
                && buffer.getFormat() == wanted)
            return;

        release();
        buffer = new FrameBuffer(new BasicBindableObject().setQualityTexture(TextureParameters.LINEAR_PARAMETERS),
                width, height, wanted, false);
        // A new texture holds anything: a pass may read it, or mix into it, before one replaces it
        buffer.bindFrameBuffer();
        GL30.glClearBufferfv(GL11.GL_COLOR, 0, TRANSPARENT);
        buffer.unbindFrameBuffer();
    }

    FrameBuffer buffer() {
        return buffer;
    }

    void release() {
        if (buffer != null) {
            buffer.unload();
            buffer = null;
        }
    }
}
