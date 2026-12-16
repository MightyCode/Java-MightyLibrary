package io.github.mightycode.mightylibdemo.scenes.sprites;

/**
 * The round of the knight of the zone aseprite, without GL: walks between two x, stops at each border for a pause, then
 * turns back; does not move while it attacks. It starts at the left border, facing it, in its pause.
 */
final class KnightPatrol {
    private final float left;
    private final float right;
    private final float speed;
    private final float pause;

    private float x;
    // The way it faces: 1 right, -1 left
    private int heading = -1;
    // Seconds of pause left at a border
    private float waiting;
    private int direction;

    // left < right in units of the world, speed in units per second, pause in seconds
    KnightPatrol(float left, float right, float speed, float pause) {
        if (left >= right || speed <= 0 || pause < 0)
            throw new IllegalArgumentException("Patrol between " + left + " and " + right + ", speed " + speed
                    + ", pause " + pause);
        this.left = left;
        this.right = right;
        this.speed = speed;
        this.pause = pause;
        x = left;
        waiting = pause;
    }

    // seconds = the time of the frame; attacking = the knight attacks: no move, the pause waits too
    void update(float seconds, boolean attacking) {
        if (attacking) {
            direction = 0;
            return;
        }
        if (waiting > 0) {
            waiting -= seconds;
            direction = 0;
            if (waiting <= 0) {
                waiting = 0;
                heading = -heading;
            }
            return;
        }

        x += heading * speed * seconds;
        if (heading > 0 && x >= right) {
            x = right;
            stopAtBorder();
        } else if (heading < 0 && x <= left) {
            x = left;
            stopAtBorder();
        }
        direction = waiting > 0 ? 0 : heading;
    }

    private void stopAtBorder() {
        waiting = pause;
        if (waiting <= 0)
            heading = -heading;
    }

    float x() {
        return x;
    }

    // -1 walks left, 1 right, 0 stands (pause or attack)
    int direction() {
        return direction;
    }

    boolean isTurnedLeft() {
        return heading < 0;
    }
}
