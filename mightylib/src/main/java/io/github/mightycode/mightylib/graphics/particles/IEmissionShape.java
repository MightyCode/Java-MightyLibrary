package io.github.mightycode.mightylib.graphics.particles;

import java.util.Random;

/**
 * Where the particles of an emitter are born, and where they go unless the emitter gives its own directions. The
 * shapes of the engine: {@link EmissionShapes}. Called on the main thread of the engine, once per particle: allocate
 * nothing, and neither play an effect nor clear the particles there. A shape that throws is reported once and the
 * particles of its emitter are removed.
 */
@FunctionalInterface
public interface IEmissionShape {
    /**
     * Writes into {@code point} the birth of one particle, drawn from {@code random} alone (the same seed then gives
     * the same particles).
     */
    void emit(Random random, EmissionPoint point);
}
