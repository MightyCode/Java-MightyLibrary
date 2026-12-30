package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.Engine;

import java.util.Objects;

/**
 * A number the game changes at each tick (an angle, an opacity, the value of a tweening) and draws between its two last
 * values, as the engine does for bodies and entities:
 * <pre>
 * angle.set(tweening.value());      // in the update
 * renderer.setAngle(angle.drawn()); // in the display
 * </pre>
 * Drawn at its value once a tick passed without {@link #set}, and held in a pause or a freeze of its clock
 * ({@link #setClock}: the game clock of its engine by default). Allocates nothing; thread of its engine.
 */
public final class DrawnValue {
    private final GameTime time;
    private IClock clock;
    private final DrawFraction fraction = new DrawFraction();
    // The time of the clock at the last tick that set the value
    private double setAt = Double.NaN;

    private double previous;
    private double value;

    /**
     * At this value, in the time of the game of the engine of the current thread.
     *
     * @throws IllegalStateException outside the thread of an engine
     */
    public DrawnValue(double value) {
        time = Engine.current().time();
        clock = time.game();
        previous = value;
        this.value = value;
    }

    /** The clock whose ticks set the value: the real one for a menu that moves in a pause. Never null. */
    public DrawnValue setClock(IClock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        setAt = Double.NaN;
        fraction.reset();
        return this;
    }

    /**
     * The value of this tick, reached from the one of the tick before by the frames drawn; the last one given in a tick
     * counts. At once while the clock stands still.
     */
    public void set(double value) {
        if (!clock.advanced()) {
            jumpTo(value);
            return;
        }
        double now = clock.now();
        if (now != setAt) {
            setAt = now;
            previous = this.value;
            fraction.updated(clock, clock.delta());
        }
        this.value = value;
    }

    /** This value, drawn at once (a jump, not a move). */
    public void jumpTo(double value) {
        previous = value;
        this.value = value;
    }

    /** The value of the last tick, for the rules of the game. */
    public double value() {
        return value;
    }

    /** The value as the frame drawn now shows it; {@link #value()} outside of a frame or without interpolation. */
    public float drawn() {
        float at = fraction.get(time, clock);
        return (float) (at < 1f ? previous + (value - previous) * at : value);
    }
}
