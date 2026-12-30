package io.github.mightycode.mightylib.graphics.particles;

// The particles of an emitter that share a layer, a depth and a frame: simulated together, one draw
final class ParticlePool {
    // The most particles of a pool that grew for those born over an area
    static final int LARGEST = 16384;

    EmitterState state;
    ParticleBuffer buffer;
    // The most particles alive together: that of its emitter, or more once it grew; never less while it lives
    int capacity;
    int baseLayer;
    int layer;
    float depth;
    ParticleFrame2D frame;
    // The continuous emitter whose particles follow it (local space), null for a pool shared by every effect
    ParticleStream owner;
    // The stream whose speed its particles go at, taken from the others while it is not 1; null at the speed of those
    ParticleStream paced;

    // What its positions are counted from, at the last step and at the one before
    float offsetX;
    float offsetY;
    float previousOffsetX;
    float previousOffsetY;
    int frameJumps;

    // Box of its particles in its own space, their size included, for the culling
    float minX;
    float minY;
    float maxX;
    float maxY;

    // The pool of the follow-up of its emitter, looked for once
    ParticlePool then;
    int thenGeneration;
    boolean listed;
    int peak;
    long refused;
    // Seconds it has been empty for
    float emptyFor;

    // The speed of its time: a closed stream keeps the one it had, but one of 0 would hold its particles for ever
    float timeScale() {
        ParticleStream stream = owner != null ? owner : paced;
        return stream == null || (stream.closed && stream.timeScale() == 0) ? 1f : stream.timeScale();
    }

    int alive() {
        return buffer.end - buffer.first;
    }

    void resetBounds() {
        minX = Float.POSITIVE_INFINITY;
        minY = Float.POSITIVE_INFINITY;
        maxX = Float.NEGATIVE_INFINITY;
        maxY = Float.NEGATIVE_INFINITY;
    }

    void readOffset(boolean keepPrevious) {
        float x = 0;
        float y = 0;
        int jumps = 0;
        if (owner != null) {
            x = owner.x();
            y = owner.y();
            jumps = owner.jumps();
        } else if (frame != null) {
            x = frame.x();
            y = frame.y();
            jumps = frame.jumps();
        }
        boolean jumped = jumps != frameJumps;
        frameJumps = jumps;
        previousOffsetX = keepPrevious && !jumped ? offsetX : x;
        previousOffsetY = keepPrevious && !jumped ? offsetY : y;
        offsetX = x;
        offsetY = y;
    }
}
