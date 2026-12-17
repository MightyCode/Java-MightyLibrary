package io.github.mightycode.mightylib.main.utils;

// A clock moved by a test, as a game could give one (replay, network): tick moves it, unless paused
public final class ManualClock implements IClock {
    private float delta;
    private double now;
    private boolean paused;
    // Seconds since the last tick at the frame drawn (sinceAdvance)
    private float since;

    // One tick of so many seconds (0 while paused)
    public ManualClock tick(float seconds) {
        delta = paused ? 0 : seconds;
        now += delta;
        return this;
    }

    // The time of the clock passed since its last tick at the frame drawn
    public ManualClock setSinceAdvance(float seconds) {
        since = seconds;
        return this;
    }

    @Override
    public float sinceAdvance() {
        return paused ? 0 : since;
    }

    public ManualClock setPaused(boolean paused) {
        this.paused = paused;
        return this;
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
        return 1;
    }

    @Override
    public boolean isPaused() {
        return paused;
    }

    @Override
    public boolean isFrozen() {
        return false;
    }
}
