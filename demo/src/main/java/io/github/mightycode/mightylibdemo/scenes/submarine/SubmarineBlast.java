package io.github.mightycode.mightylibdemo.scenes.submarine;

/** An explosion of Submarine2D, which does not move. */
public final class SubmarineBlast {
    static final float SECONDS = 0.4f;

    private final float x, y;
    private float age;

    SubmarineBlast(float x, float y) {
        this.x = x;
        this.y = y;
    }

    void update(float seconds) {
        age += seconds;
    }

    boolean isOver() {
        return age >= SECONDS;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    /** From 0 at its start to 1 at its end. */
    public float part() {
        return Math.min(1, age / SECONDS);
    }
}
