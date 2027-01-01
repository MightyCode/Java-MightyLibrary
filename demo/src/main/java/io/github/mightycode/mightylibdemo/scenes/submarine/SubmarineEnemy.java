package io.github.mightycode.mightylibdemo.scenes.submarine;

/**
 * A mine or a jellyfish of Submarine2D, at its place of the rock. A jellyfish goes up and down with the distance of the
 * dive, not with a time: a dive placed somewhere has all of them where they would be.
 */
public final class SubmarineEnemy {
    public enum EKind { MINE, JELLYFISH }

    // A jellyfish goes up and down once by this distance, by this height. At an even distance, from an even place, it
    // is a whole number of virtual pixels away from its middle
    private static final float WAVE = 8, WAVE_HEIGHT = 1;

    private final EKind kind;
    private final float x;
    private final float middleY;
    private boolean alive = true;

    SubmarineEnemy(EKind kind, float x, float middleY) {
        this.kind = kind;
        this.x = x;
        this.middleY = middleY;
    }

    public EKind kind() {
        return kind;
    }

    /** Of its center, in units. */
    public float x() {
        return x;
    }

    /** Of its center when the view is at this distance. */
    public float y(float distance) {
        if (kind == EKind.MINE)
            return middleY;
        return middleY + WAVE_HEIGHT * (float) Math.sin(2 * Math.PI * (distance - x) / WAVE);
    }

    /** Half the side of the square it is hit in. */
    float reach() {
        return kind == EKind.MINE ? 0.4f : 0.45f;
    }

    int points() {
        return kind == EKind.MINE ? 50 : 100;
    }

    public boolean isAlive() {
        return alive;
    }

    void die() {
        alive = false;
    }
}
