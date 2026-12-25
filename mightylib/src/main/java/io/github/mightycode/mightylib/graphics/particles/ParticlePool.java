package io.github.mightycode.mightylib.graphics.particles;

// The particles of an emitter that share a layer, a depth and a frame: simulated together, one draw
final class ParticlePool {
    EmitterState state;
    ParticleBuffer buffer;
    int baseLayer;
    int layer;
    float depth;
    ParticleFrame2D frame;
    // The continuous emitter whose particles follow it (local space), null for a pool shared by every effect
    ParticleStream owner;
    // Order of creation: draws the pools of the same layer and depth in a stable order
    long order;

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
