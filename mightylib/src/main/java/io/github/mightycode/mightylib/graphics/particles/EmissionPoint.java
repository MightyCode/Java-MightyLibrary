package io.github.mightycode.mightylib.graphics.particles;

/** Where a particle is born and where it goes, written by an {@link IEmissionShape}. */
public final class EmissionPoint {
    private float x;
    private float y;
    private float direction;

    EmissionPoint() {}

    /**
     * @param x         from the emitter, in units of the world
     * @param y         from the emitter, in units of the world, downwards
     * @param direction where the particle goes, in radians: 0 to the right, a quarter turn downwards
     */
    public void set(float x, float y, float direction) {
        this.x = x;
        this.y = y;
        this.direction = direction;
    }

    public float x() {
        return x;
    }

    public float y() {
        return y;
    }

    /** In radians: 0 to the right, a quarter turn downwards. */
    public float direction() {
        return direction;
    }
}
