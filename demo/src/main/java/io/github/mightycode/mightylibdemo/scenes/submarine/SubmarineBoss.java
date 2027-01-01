package io.github.mightycode.mightylibdemo.scenes.submarine;

/**
 * The large enemy at the end of a dive: it waits in the water, the view comes to it, then it stays in front of the
 * submarine, goes up and down and spits at it. Placed by the distance of the dive, as the other enemies.
 */
public final class SubmarineBoss {
    static final int STRENGTH = 12;
    /** Its size, and half the sides of the box it is hit in. */
    public static final float WIDTH = 5, HEIGHT = 4;
    private static final float REACH_X = 1.9f, REACH_Y = 1.4f;
    // Of its center from the left of the view, once it goes with the view
    private static final float PLACE = 24;
    private static final float MIDDLE_Y = 8, WAVE = 14, WAVE_HEIGHT = 3.5f;
    private static final float HURT_SECONDS = 0.12f;

    // The distance at which it starts to go with the view
    private final float joined;
    private int strength = STRENGTH;
    private float hurt;

    SubmarineBoss(float joined) {
        this.joined = joined;
    }

    /** Of its center when the view is at this distance, in units of the world. */
    public float x(float distance) {
        return PLACE + Math.max(distance, joined);
    }

    public float y(float distance) {
        float gone = Math.max(0, distance - joined);
        return MIDDLE_Y + WAVE_HEIGHT * (float) Math.sin(2 * Math.PI * gone / WAVE);
    }

    boolean isWithView(float distance) {
        return distance >= joined;
    }

    boolean touches(float distance, float otherX, float otherY, float reachX, float reachY) {
        return isAlive() && Math.abs(otherX - x(distance)) < REACH_X + reachX
                && Math.abs(otherY - y(distance)) < REACH_Y + reachY;
    }

    void hit() {
        --strength;
        hurt = HURT_SECONDS;
    }

    void update(float seconds) {
        hurt = Math.max(0, hurt - seconds);
    }

    public boolean isAlive() {
        return strength > 0;
    }

    /** What is left of its strength, from 1 to 0. */
    public float strengthPart() {
        return Math.max(0, strength) / (float) STRENGTH;
    }

    /** Just hit: drawn white. */
    public boolean isHurt() {
        return hurt > 0;
    }
}
