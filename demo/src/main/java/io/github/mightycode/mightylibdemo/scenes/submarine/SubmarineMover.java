package io.github.mightycode.mightylibdemo.scenes.submarine;

/** What moves by itself in Submarine2D: a torpedo, what the large enemy spits. Its center, in units of the world. */
public final class SubmarineMover {
    private float x, y;
    private float previousX, previousY;
    float speedX, speedY;

    SubmarineMover(float x, float y, float speedX, float speedY) {
        this.x = x;
        this.y = y;
        this.speedX = speedX;
        this.speedY = speedY;
        hold();
    }

    void move(float seconds) {
        hold();
        x += speedX * seconds;
        y += speedY * seconds;
    }

    // Drawn where it is, whatever the part of the tick
    void hold() {
        previousX = x;
        previousY = y;
    }

    float x() {
        return x;
    }

    float y() {
        return y;
    }

    /** Between the last two ticks: 0 for the one before, 1 for the last one. */
    public float x(float part) {
        return previousX + (x - previousX) * part;
    }

    public float y(float part) {
        return previousY + (y - previousY) * part;
    }

    /** Where it goes, in radians, clockwise on the screen from the right. */
    public float angle() {
        return (float) Math.atan2(speedY, speedX);
    }
}
