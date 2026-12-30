package io.github.mightycode.mightylib.main.utils;

import io.github.mightycode.mightylib.main.utils.internal.MainUtilsAccess;
import io.github.mightycode.mightylib.registry.Identifier;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A clock that can be paused, slowed down, sped up or frozen: the time of the game of an engine
 * ({@link GameTime#game()}), or a child of a clock ({@link #child()}), which follows the pause, the freeze and the scale
 * of its parent, multiplied by its own. Moved by the engine at the start of each tick; a setting changed during a tick
 * applies from the next one. Used on the thread of its engine.
 */
public final class Clock implements IClock {
    /** The pause of {@link #pause()} and {@link #resume()}, which give no name. */
    public static final Identifier DEFAULT_PAUSE = Identifier.of(Identifier.ENGINE_NAMESPACE, "default");

    private static final double NANO_TO_SEC = 1_000_000_000.0;
    private static final double MAX_FREEZE_SECONDS = 24 * 3600;

    // Null for the time of the game of an engine
    private final Clock parent;

    // Moved with this clock; a child nobody uses any more is forgotten
    private final List<WeakReference<Clock>> children = new ArrayList<>();

    // The pauses asked and not lifted, in their order: paused while one is left. A list: rarely more than two
    private final List<Identifier> pauses = new ArrayList<>(2);
    private float scale = 1;

    // Real time left to the freeze, in nanoseconds
    private long freezeLeft;

    // Ticks that move during the pause (step)
    private int stepsLeft;

    // Seconds moved at the last tick, and since the start
    private float delta;
    private double now;

    // Root only: real seconds since the last tick kept for the frame drawn (capped as the delta), 0 outside of a frame
    private float frameSeconds;

    Clock(Clock parent) {
        this.parent = parent;
    }

    @Override
    public float delta() {
        return delta;
    }

    @Override
    public double now() {
        return now;
    }

    @Override
    public float scale() {
        return scale;
    }

    @Override
    public float speed() {
        return parent == null ? scale : scale * parent.speed();
    }

    @Override
    public boolean isPaused() {
        return !pauses.isEmpty() || (parent != null && parent.isPaused());
    }

    @Override
    public boolean isFrozen() {
        return freezeLeft > 0 || (parent != null && parent.isFrozen());
    }

    @Override
    public float sinceAdvance() {
        if (!pauses.isEmpty() || freezeLeft > 0)
            return 0;

        double base = parent == null ? frameSeconds : parent.sinceAdvance();
        return (float) (base * scale);
    }

    /** Real seconds left to the freeze of this clock itself (0 when it is not frozen). */
    public float freezeLeft() {
        return (float) (freezeLeft / NANO_TO_SEC);
    }

    /** Pauses this clock (and its children) from the next tick, until {@link #resume()}: {@link #DEFAULT_PAUSE}. */
    public void pause() {
        pause(DEFAULT_PAUSE);
    }

    /**
     * Pauses this clock (and its children) from the next tick, until {@link #resume(Identifier)} with the same name. The
     * pauses of different names add up (a menu over a lost gamepad): the clock moves again once all are lifted. A name
     * that already pauses it changes nothing.
     */
    public void pause(Identifier name) {
        if (!isPausedBy(name))
            pauses.add(name);
    }

    /**
     * Lifts the pause of {@link #pause()} from the next tick. The clock stays paused while a pause of another name is
     * left, or while its parent is paused.
     */
    public void resume() {
        resume(DEFAULT_PAUSE);
    }

    /** Lifts the pause of this name only, from the next tick; nothing when it does not pause this clock. */
    public void resume(Identifier name) {
        pauses.remove(Objects.requireNonNull(name, "name"));
        if (pauses.isEmpty())
            stepsLeft = 0;
    }

    /** Lifts every pause of this clock itself, whoever asked them (it still follows the pause of its parent). */
    public void resumeAll() {
        pauses.clear();
        stepsLeft = 0;
    }

    /** Whether the pause of this name holds this clock itself (not its parent). */
    public boolean isPausedBy(Identifier name) {
        return pauses.contains(Objects.requireNonNull(name, "name"));
    }

    /** The names that pause this clock itself, in the order they were asked: a copy, empty when it is not paused. */
    public List<Identifier> pauses() {
        return List.copyOf(pauses);
    }

    /**
     * While paused, the next ticks move this clock by one tick each (1 / TPS for the time of the game, the delta of its
     * parent for a child, times its scale), then it stays paused: to look at the game tick by tick. It stays paused meanwhile
     * ({@link #isPaused()}): the sounds and the rumble that follow the pause stay paused.
     * @throws IllegalStateException when this clock itself is not paused
     * @throws IllegalArgumentException when ticks is not positive
     */
    public void step(int ticks) {
        if (pauses.isEmpty())
            throw new IllegalStateException("A clock steps only while paused");
        if (ticks <= 0)
            throw new IllegalArgumentException("Steps a positive number of ticks: " + ticks);
        stepsLeft += ticks;
    }

    /** Ticks still to move during the pause ({@link #step(int)}). */
    public int stepsLeft() {
        return stepsLeft;
    }

    /**
     * Sets the speed of this clock relative to the one it follows, from the next tick: 1 = same speed, 0.5 = half,
     * 2 = double, 0 = stopped (without being paused).
     * @throws IllegalArgumentException when negative or not finite
     */
    public void setScale(float scale) {
        if (!(scale >= 0) || Float.isInfinite(scale))
            throw new IllegalArgumentException("The scale of a clock must be positive or zero: " + scale);
        this.scale = scale;
    }

    /**
     * Stops this clock (and its children) for so many real seconds from the next tick: a short stop on a hit. Freezes
     * that overlap do not add up: the one that ends the latest wins. The time of the pause counts.
     * @throws IllegalArgumentException when negative or not finite
     */
    public void freeze(float realSeconds) {
        if (!(realSeconds >= 0) || Float.isInfinite(realSeconds))
            throw new IllegalArgumentException("The duration of a freeze must be positive or zero: " + realSeconds);
        // Rounded to the microsecond: 0.06f is not a whole number of nanoseconds, and a remainder of one nanosecond
        // would move the clock by almost nothing at the end of the freeze
        // (a day at most: a longer freeze is a pause)
        long nanos = Math.round(Math.min(realSeconds, MAX_FREEZE_SECONDS) * 1_000_000.0) * 1000;
        freezeLeft = Math.max(freezeLeft, nanos);
    }

    /** Ends the freeze of this clock itself from the next tick (a menu opened during a hit stop). */
    public void unfreeze() {
        freezeLeft = 0;
    }

    /**
     * A new clock that follows this one: paused, frozen and scaled with it, then by its own settings. Moved with this
     * clock as long as it is used; to give its own time to a world (a row of crates paused alone, a slowed enemy).
     */
    public Clock child() {
        Clock child = new Clock(this);
        children.add(new WeakReference<>(child));
        return child;
    }

    // ---- Moved by the time of the engine ----

    // One tick: realNanos passed in real time, the delta of the game capped to maxSeconds and a tick of fixedSeconds
    // (root only)
    void advance(long realNanos, float maxSeconds, float fixedSeconds) {
        // A source that goes back (a manual one) never moves the clock backward
        realNanos = Math.max(0, realNanos);
        double base = parent == null ? Math.min(realNanos / NANO_TO_SEC, maxSeconds) : parent.delta;
        double moved;
        if (!pauses.isEmpty()) {
            moved = 0;
            if (stepsLeft > 0) {
                --stepsLeft;
                moved = parent == null ? fixedSeconds : base;
            }
        } else if (realNanos <= 0) {
            moved = base;
        } else if (freezeLeft >= realNanos) {
            moved = 0;
        } else {
            // The freeze ends during this tick: only the rest of it moves, capped (the time of the game) or in the
            // share of the delta of the parent (already capped)
            long rest = realNanos - freezeLeft;
            moved = parent == null ? Math.min(rest / NANO_TO_SEC, maxSeconds)
                                   : base * rest / (double) realNanos;
        }
        delta = (float) (moved * scale);
        now += delta;
        freezeLeft = Math.max(0, freezeLeft - realNanos);

        for (int i = children.size() - 1; i >= 0; i--) {
            Clock child = children.get(i).get();
            if (child == null)
                children.remove(i);
            else
                child.advance(realNanos, maxSeconds, fixedSeconds);
        }
    }

    MainUtilsAccess.GameClockState state(float realDelta) {
        return new MainUtilsAccess.GameClockState(now, delta, realDelta, scale, freezeLeft, stepsLeft, pauses);
    }

    void setState(MainUtilsAccess.GameClockState state) {
        now = state.now;
        delta = state.delta;
        scale = state.scale;
        freezeLeft = state.freezeNanos;
        stepsLeft = state.steps;
        pauses.clear();
        pauses.addAll(state.pauses());
    }

    // Root only: the real seconds since the last tick of the frame drawn, capped; 0 outside of a frame
    void setFrameSeconds(float seconds) {
        frameSeconds = seconds;
    }

    // The time starts again at 0 (settings kept), with the children
    void restart() {
        delta = 0;
        now = 0;
        frameSeconds = 0;
        for (WeakReference<Clock> reference : children) {
            Clock child = reference.get();
            if (child != null)
                child.restart();
        }
    }
}
