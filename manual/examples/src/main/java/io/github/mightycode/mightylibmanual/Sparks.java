package io.github.mightycode.mightylibmanual;

/**
 * Sparks that fly and fall, updated at each tick. Their positions and speeds live in arrays allocated once: an update
 * allocates nothing, so the garbage collector never has to pause the game for it.
 */
public final class Sparks {
    // Pixels per second², downwards
    private static final float GRAVITY = -400f;

    private final float[] x;
    private final float[] y;
    private final float[] speedX;
    private final float[] speedY;

    /** Count sparks thrown from (0, 0) in a fan. */
    public Sparks(int count) {
        x = new float[count];
        y = new float[count];
        speedX = new float[count];
        speedY = new float[count];
        for (int i = 0; i < count; ++i) {
            double angle = Math.PI * (i + 0.5) / count;
            speedX[i] = (float) (Math.cos(angle) * 200);
            speedY[i] = (float) (Math.sin(angle) * 300);
        }
    }

    /** Moves each spark by its speed during these seconds, then lets it fall. */
    public void update(float seconds) {
        for (int i = 0; i < x.length; ++i) {
            x[i] += speedX[i] * seconds;
            y[i] += speedY[i] * seconds;
            speedY[i] += GRAVITY * seconds;
        }
    }

    /** The height of the spark at this index, in pixels. */
    public float y(int index) {
        return y[index];
    }
}
