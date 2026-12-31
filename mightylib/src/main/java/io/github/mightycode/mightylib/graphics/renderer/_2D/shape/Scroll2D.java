package io.github.mightycode.mightylib.graphics.renderer._2D.shape;

import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.DrawFraction;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import org.apiguardian.api.API;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.apiguardian.api.API.Status.EXPERIMENTAL;

/**
 * An offset that moves at a speed, in units: what scrolls together, a ground ({@link RepeatedImageRenderer#setScroll}),
 * the marks left on it ({@link #drive}) and what the game places from {@link #x()} and {@link #y()}.
 * <pre>
 * Scroll2D scroll = new Scroll2D().setSpeed(0, 60);
 * addUpdatable(scroll);
 * ground.setScroll(scroll);
 * </pre>
 * Moved by its update, at each tick, by the time its clock moved ({@link #setClock}: the game clock of its engine by
 * default), as a world of entities or particles: what moves at the same speed in both stays together, however long the
 * ticks are. Still in a pause or a freeze, slower in a slow motion. Add it to the scene before what reads it in its own
 * update. Without GL; main thread of its engine.
 */
public final class Scroll2D implements IUpdatable {
    private final GameTime time;
    private IClock clock;

    private float speedX, speedY;
    // At the last tick and at the one before: a frame is drawn between them
    private double x, y;
    private double previousX, previousY;
    private final DrawFraction drawFraction = new DrawFraction();
    private final List<ParticleFrame2D> frames = new ArrayList<>();

    /**
     * At (0, 0) and still until a speed is given, at the pace of the game of the engine of the current thread.
     *
     * @throws IllegalStateException outside the thread of an engine
     */
    public Scroll2D() {
        time = Engine.current().time();
        clock = time.game();
    }

    /**
     * The speed, in units per second: to the right and to the bottom. Changed at each tick for a scroll that starts
     * or stops smoothly.
     *
     * @throws IllegalArgumentException when a value is not finite
     */
    public Scroll2D setSpeed(float x, float y) {
        if (!Float.isFinite(x) || !Float.isFinite(y))
            throw new IllegalArgumentException("A finite speed expected, got " + x + ", " + y);
        speedX = x;
        speedY = y;
        return this;
    }

    public float speedX() {
        return speedX;
    }

    public float speedY() {
        return speedY;
    }

    /**
     * The clock it moves at the pace of: a child clock that pauses or slows down with a world, the real clock for a
     * scroll that goes on in a pause. Never null.
     */
    public Scroll2D setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        drawFraction.reset();
        return this;
    }

    public IClock clock() {
        return clock;
    }

    /**
     * Jumps to this offset, in units, drawn there at once; the frames it drives jump with it.
     *
     * @throws IllegalArgumentException when a value is not finite
     */
    public Scroll2D setOffset(double x, double y) {
        if (!Double.isFinite(x) || !Double.isFinite(y))
            throw new IllegalArgumentException("A finite offset expected, got " + x + ", " + y);
        this.x = previousX = x;
        this.y = previousY = y;
        for (ParticleFrame2D frame : frames)
            frame.teleport((float) x, (float) y);
        return this;
    }

    /**
     * The horizontal offset, in units: during a frame, between the last two ticks (as the world is drawn); that of the
     * last tick otherwise.
     */
    public double x() {
        return drawn(previousX, x);
    }

    /** The vertical offset, in units, see {@link #x()}. */
    public double y() {
        return drawn(previousY, y);
    }

    private double drawn(double previous, double current) {
        float fraction = drawFraction.get(time, clock);
        return fraction < 1f ? previous + (current - previous) * fraction : current;
    }

    /**
     * Moves this frame of particles with the scroll from now on, at its offset: a mark left on a ground that has this
     * scroll stays on the same pixel of it. The frame goes there at once, with the particles it already carries.
     */
    @API(status = EXPERIMENTAL)
    public Scroll2D drive(ParticleFrame2D frame) {
        Objects.requireNonNull(frame, "frame");
        if (!frames.contains(frame))
            frames.add(frame);
        frame.teleport((float) x, (float) y);
        return this;
    }

    /** Stops moving this frame, left where it is; nothing when it is not driven. */
    @API(status = EXPERIMENTAL)
    public Scroll2D release(ParticleFrame2D frame) {
        frames.remove(frame);
        return this;
    }

    /** Moves the offset by the time its clock moved at the last tick, and the frames it drives. */
    @Override
    public void update() {
        // In a pause or a freeze, the frames stay where the last one was, as the worlds
        if (!clock.advanced())
            return;
        double seconds = clock.delta();
        drawFraction.updated(clock, (float) seconds);
        previousX = x;
        previousY = y;
        x += speedX * seconds;
        y += speedY * seconds;
        for (ParticleFrame2D frame : frames)
            frame.setPosition((float) x, (float) y);
    }

    /** Does nothing: the offset moves in {@link #update()}. */
    @Override
    public void postUpdate() {}

    /** Lets go of the frames it drives. */
    @Override
    public void unload() {
        frames.clear();
    }
}
