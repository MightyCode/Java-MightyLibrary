package io.github.mightycode.mightylib.scenes.transition;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.Tweening;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.internal.Durations;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.apiguardian.api.API;
import org.joml.Vector2f;

import java.util.Objects;
import java.util.function.BooleanSupplier;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * A fade of the whole screen to a color and back, for a change of room: play goes out to the color, calls its action
 * once at the tick the screen is covered (change the room there), waits while holdWhile is true (the next room is
 * not loaded yet), then comes back. The game calls update each tick and draw where it wants it (after the world,
 * before or after its interface). It follows the real time of the engine by default: it goes on while the game is
 * paused, and the game decides whether to pause during it. Nothing allocated per tick.
 */
@API(status = EXPERIMENTAL)
public final class ScreenFade2D {
    /** Where a fade is: nothing drawn (IDLE), going to the color (OUT), covered (COVERED), coming back (IN). */
    public enum EState {
        IDLE, OUT, COVERED, IN
    }

    private EState state = EState.IDLE;
    private float alpha;
    // Opacity when the current step started, and its length in seconds
    private float from;
    private float duration;
    private float elapsed;
    private float inSeconds;
    private Runnable onCovered;
    private BooleanSupplier hold;
    private IClock clock;
    private ETweeningType curve = ETweeningType.Linear;
    private ETweeningBehaviour behaviour = ETweeningBehaviour.InOut;

    private final Color4f color = new Color4f(0, 0, 0, 0);
    private RectangleRenderer renderer;
    private Camera2D screen;
    private ShaderValue colorValue;
    private final Vector2f size = new Vector2f();

    /**
     * Goes to the color in outSeconds, calls onCovered (may be null) at the tick the screen is covered, then comes
     * back in inSeconds once holdWhile is false. Played during a fade: goes to the color again from the current
     * opacity, in the part of outSeconds that remains; the previous action is dropped if it was not called yet.
     * @throws IllegalArgumentException if a duration is negative
     */
    public ScreenFade2D play(float outSeconds, float inSeconds, Runnable onCovered) {
        if (outSeconds < 0 || inSeconds < 0)
            throw new IllegalArgumentException("Negative duration " + outSeconds + " / " + inSeconds);

        this.onCovered = onCovered;
        this.inSeconds = inSeconds;
        start(EState.OUT, outSeconds * (1 - alpha));
        return this;
    }

    /**
     * While this is true once the screen is covered, the fade stays covered (the next room still loads). Read each
     * tick until it is false; null (the default) for no wait.
     */
    public ScreenFade2D holdWhile(BooleanSupplier condition) {
        this.hold = condition;
        return this;
    }

    /** Stops the fade at once: nothing drawn, the action of play not called if it was not yet. */
    public void cancel() {
        state = EState.IDLE;
        alpha = 0;
        onCovered = null;
    }

    /** The color of the fade, components from 0 to 1 (black by default); its opacity is the one of the fade. */
    public ScreenFade2D setColor(float red, float green, float blue) {
        color.setR(red);
        color.setG(green);
        color.setB(blue);
        return this;
    }

    /** The curve of the opacity in each direction (linear by default). */
    public ScreenFade2D setCurve(ETweeningType type, ETweeningBehaviour behaviour) {
        this.curve = Objects.requireNonNull(type, "type");
        this.behaviour = Objects.requireNonNull(behaviour, "behaviour");
        return this;
    }

    /** The clock the fade follows: the real clock of the engine of the thread by default (read at the first update). */
    public ScreenFade2D setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        return this;
    }

    public EState state() {
        return state;
    }

    /** Opacity of the color drawn now, from 0 (nothing) to 1 (covered). */
    public float alpha() {
        return alpha;
    }

    // True from play until the fade is back to nothing
    public boolean isPlaying() {
        return state != EState.IDLE;
    }

    /** Each tick, main thread: moves by the delta of its clock, and calls the action of play once covered. */
    public void update() {
        if (state == EState.IDLE)
            return;

        if (clock == null)
            clock = Engine.current().time().real();
        update(clock.delta());
    }

    /** Moves the fade by these seconds (calls the action of play once covered); for a game that keeps its own time. */
    public void update(float seconds) {
        switch (state) {
            case OUT:
                if (advance(seconds)) {
                    alpha = 1;
                    state = EState.COVERED;
                    Runnable action = onCovered;
                    onCovered = null;
                    if (action != null)
                        action.run();
                } else {
                    alpha = from + (1 - from) * eased();
                }
                break;
            case COVERED:
                if (hold == null || !hold.getAsBoolean()) {
                    start(EState.IN, inSeconds * alpha);
                    update(seconds);
                }
                break;
            case IN:
                if (advance(seconds)) {
                    alpha = 0;
                    state = EState.IDLE;
                } else {
                    alpha = from * (1 - eased());
                }
                break;
            default:
                break;
        }
    }

    private void start(EState step, float seconds) {
        state = step;
        from = alpha;
        duration = seconds;
        elapsed = 0;
    }

    // True once the step is over
    private boolean advance(float seconds) {
        elapsed += seconds;
        return Durations.IsOver(duration - elapsed);
    }

    // Progress of the step through the curve, kept from 0 to 1 (an elastic curve goes beyond)
    private float eased() {
        float value = Tweening.Evaluate(curve, behaviour, Math.min(elapsed, duration), 0, 1, duration);
        return Math.max(0, Math.min(1, value));
    }

    /**
     * Draws the color over the whole virtual screen of the current view (its screen camera), nothing at opacity 0.
     * Main thread; its GL resources are made at the first draw, released by release.
     */
    public void draw() {
        if (alpha <= 0)
            return;

        if (renderer == null) {
            screen = Views.current().screenCamera2D();
            renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
            renderer.setReferenceCamera(screen);
            renderer.setPosition(new Vector2f(0, 0));
            colorValue = renderer.setColorMode(color);
        }

        if (size.x != screen.getViewWidth() || size.y != screen.getViewHeight()) {
            size.set(screen.getViewWidth(), screen.getViewHeight());
            renderer.setSizePix(size.x, size.y);
        }
        color.setA(alpha);
        colorValue.markChanged();
        renderer.display();
    }

    /** Releases the GL resources draw made (main thread, the unload of the scene); a later draw makes them again. */
    public void release() {
        if (renderer == null)
            return;

        renderer.unload();
        renderer = null;
        screen = null;
        colorValue = null;
        size.set(0, 0);
    }
}
