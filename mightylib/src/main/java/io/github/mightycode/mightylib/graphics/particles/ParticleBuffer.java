package io.github.mightycode.mightylib.graphics.particles;

/**
 * The particles of one group of an emitter (same layer, depth and frame), from the oldest (index 0) to the newest,
 * read and changed by an {@link IParticleBehavior}. Positions are in the space of the group: the world, or from its
 * emitter or its frame. Valid during the call that received it only.
 */
public final class ParticleBuffer {
    // Floats of a particle, in data
    static final int X = 0;
    static final int Y = 1;
    static final int PREVIOUS_X = 2;
    static final int PREVIOUS_Y = 3;
    static final int VELOCITY_X = 4;
    static final int VELOCITY_Y = 5;
    // Below 0: ended, its place free at the next compaction
    static final int AGE = 6;
    static final int LIFE = 7;
    static final int WIDTH = 8;
    static final int HEIGHT = 9;
    static final int ROTATION = 10;
    static final int PREVIOUS_ROTATION = 11;
    static final int SPIN = 12;
    static final int GRAVITY_X = 13;
    static final int GRAVITY_Y = 14;
    static final int FLOATS = 15;

    // Integers of a particle, in meta: tint (red in the low byte, then green, blue, alpha), image, flags, the stream
    // it comes from
    static final int TINT = 0;
    static final int IMAGE = 1;
    static final int FLAGS = 2;
    // The number of that stream (ParticleStream.number), 0 for a burst; a follow-up has the one of its parent
    static final int STREAM = 3;
    static final int INTS = 4;
    // Stopped where it touched the grid: it no longer moves
    static final int STOPPED = 1;
    // Born over an area (ParticleOptions.fill), or from one that was: its group grows for it
    static final int FILLS = 2;
    // The clip it plays, among those of its emitter (EmitterState.clips): the flags above this bit
    static final int CLIP_SHIFT = 8;

    // Words of the instance of a particle, in instances: the values of the batch format, ready but its center, its
    // rotation and its region
    static final int INSTANCE_WORDS = 10;
    static final int INSTANCE_COLOR = 9;

    static final float ENDED = -1;

    float[] data;
    int[] meta;
    int[] instances;
    // Places before it are ended: the oldest ones, replaced by newer ones since the last compaction
    int first;
    // End of the places used, ended ones included
    int end;
    // A behavior changed a tint: the colors are computed again at this step
    boolean tinted;

    ParticleBuffer(int places) {
        allocate(places);
    }

    void allocate(int places) {
        data = new float[places * FLOATS];
        meta = new int[places * INTS];
        instances = new int[places * INSTANCE_WORDS];
        first = 0;
        end = 0;
    }

    int places() {
        return meta.length / INTS;
    }

    /** How many particles the group holds; some may have ended during this step ({@link #isAlive(int)}). */
    public int count() {
        return end - first;
    }

    /** Whether the particle has not ended; the values of an ended one mean nothing. */
    public boolean isAlive(int index) {
        return data[(first + index) * FLOATS + AGE] >= 0;
    }

    public float x(int index) {
        return data[(first + index) * FLOATS + X];
    }

    public float y(int index) {
        return data[(first + index) * FLOATS + Y];
    }

    /** Moves the particle; drawn smoothly from where it was at the last step. */
    public void setPosition(int index, float x, float y) {
        int at = (first + index) * FLOATS;
        data[at + X] = x;
        data[at + Y] = y;
    }

    /** In units per second. */
    public float velocityX(int index) {
        return data[(first + index) * FLOATS + VELOCITY_X];
    }

    /** In units per second, downwards. */
    public float velocityY(int index) {
        return data[(first + index) * FLOATS + VELOCITY_Y];
    }

    public void setVelocity(int index, float x, float y) {
        int at = (first + index) * FLOATS;
        data[at + VELOCITY_X] = x;
        data[at + VELOCITY_Y] = y;
    }

    /** Seconds since its birth. */
    public float age(int index) {
        return data[(first + index) * FLOATS + AGE];
    }

    /** How long it lives in all, in seconds; infinite for a particle that never ends by itself. */
    public float lifetime(int index) {
        return data[(first + index) * FLOATS + LIFE];
    }

    /** Where it is in its life, from 0 (birth) to 1 (end); 0 for a particle that never ends by itself. */
    public float life(int index) {
        int at = (first + index) * FLOATS;
        float life = data[at + LIFE];
        return life == Float.POSITIVE_INFINITY || !(life > 0) ? 0 : Math.min(1, data[at + AGE] / life);
    }

    /** Its width before the scale of its emitter over its life. */
    public float width(int index) {
        return data[(first + index) * FLOATS + WIDTH];
    }

    /** Its height before the scale of its emitter over its life. */
    public float height(int index) {
        return data[(first + index) * FLOATS + HEIGHT];
    }

    public void setSize(int index, float width, float height) {
        int at = (first + index) * FLOATS;
        data[at + WIDTH] = width;
        data[at + HEIGHT] = height;
    }

    /** In radians. */
    public float rotation(int index) {
        return data[(first + index) * FLOATS + ROTATION];
    }

    /** In radians. */
    public void setRotation(int index, float radians) {
        data[(first + index) * FLOATS + ROTATION] = radians;
    }

    /** In radians per second. */
    public float spin(int index) {
        return data[(first + index) * FLOATS + SPIN];
    }

    /** In radians per second. */
    public void setSpin(int index, float radiansPerSecond) {
        data[(first + index) * FLOATS + SPIN] = radiansPerSecond;
    }

    /**
     * What multiplies the color its emitter gives it, each component from 0 to 1 (clamped), kept with a precision
     * of 1/255.
     */
    public void setTint(int index, float red, float green, float blue, float alpha) {
        meta[(first + index) * INTS + TINT] = Pack(red, green, blue, alpha);
        tinted = true;
    }

    /** Ends the particle at this step, as at the end of its life: the follow-up of its emitter starts there. */
    public void kill(int index) {
        data[(first + index) * FLOATS + LIFE] = 0;
    }

    static int Pack(float red, float green, float blue, float alpha) {
        return Byte(red) | Byte(green) << 8 | Byte(blue) << 16 | Byte(alpha) << 24;
    }

    private static int Byte(float component) {
        // Written so that NaN gives 0
        if (!(component > 0))
            return 0;
        return component >= 1 ? 255 : (int) (component * 255 + 0.5f);
    }
}
