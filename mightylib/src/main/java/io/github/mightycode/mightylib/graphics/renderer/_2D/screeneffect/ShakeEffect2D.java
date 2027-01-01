package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect;

import io.github.mightycode.mightylib.graphics.utils.Shaking2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import org.joml.Vector2f;

import java.util.Objects;

/**
 * Moves the whole image by the offset of a {@link Shaking2D}, in pixels of the view, rounded to a whole pixel of its
 * surface (finer than a virtual one with ESurfaceResolution.WINDOW); the pixels of its edges fill what the move
 * uncovers. Unlike the shake of a camera (ShakeCamera2DComponent), it also moves what no camera follows. Its intensity
 * multiplies the offset. Skipped while the image does not move.
 */
public final class ShakeEffect2D extends ScreenEffect2D {
    /** The name of the effect in a chain, unless another one is given. */
    public static final String NAME = "shake";
    /** Parameter, vector of 2: the offset in pixels of the view, x to the right, y downwards. */
    public static final String OFFSET = "offset";

    private final ScreenEffectParameter offset = vector(OFFSET, "mlShakeOffset", 0f, 0f);
    private final Vector2f drawn = new Vector2f();
    // The shake in progress, null when none
    private Shaking2D shaking;

    public ShakeEffect2D() {
        this(NAME);
    }

    public ShakeEffect2D(String name) {
        super(name, EngineResources.SCREEN_SHAKE);
    }

    /**
     * Starts this shake, in pixels of the view, instead of the one in progress. The effect moves it at each tick by
     * the clock of the chain (the game does not call its update), and drops it once finished: the image is back in
     * its place.
     */
    public ShakeEffect2D play(Shaking2D shaking) {
        this.shaking = Objects.requireNonNull(shaking, "shaking");
        return this;
    }

    /** Ends the shake in progress: the image is back in its place. */
    public ShakeEffect2D stop() {
        shaking = null;
        offset.set(0f, 0f, 0f, 0f);
        return this;
    }

    /** True while a shake is in progress. */
    public boolean isShaking() {
        return shaking != null;
    }

    @Override
    protected void update(float seconds) {
        // A paused clock: the image stays where it is
        if (shaking == null || seconds <= 0f)
            return;

        shaking.update(seconds);
        if (shaking.isFinished()) {
            stop();
            return;
        }
        shaking.value(drawn);
        offset.set(drawn.x, drawn.y, 0f, 0f);
    }

    // The pixels are moved, not changed: no conversion
    @Override
    protected boolean linear() {
        return true;
    }

    @Override
    protected int passes() {
        // As its shader rounds it: to a pixel of the image
        float scale = getIntensity() * pixelScale();
        return Math.round(offset.get(0) * scale) == 0 && Math.round(offset.get(1) * scale) == 0 ? 0 : 1;
    }
}
