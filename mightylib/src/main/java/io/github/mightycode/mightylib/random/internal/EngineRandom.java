package io.github.mightycode.mightylib.random.internal;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.random.RandomStreams;
import io.github.mightycode.mightylib.random.SeededRandom;

import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

// Where the objects of the engine that draw at random take their generator when nobody gives them one
public final class EngineRandom {
    private EngineRandom() {}

    // A seed nobody chose: positive, 31 bits, short enough to be copied by hand from a log
    public static long DrawSeed() {
        return ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
    }

    // What is only seen (particles, shakes): the stream of the engine of this thread, else (a test, a tool) a generator
    // of its own that is not replayable
    public static Random Effects() {
        RandomStreams streams = CurrentStreams();
        return streams != null ? streams.effects() : new SeededRandom(DrawSeed());
    }

    // The variants of the sounds, same rule
    public static Random Sounds() {
        RandomStreams streams = CurrentStreams();
        return streams != null ? streams.sounds() : new SeededRandom(DrawSeed());
    }

    private static RandomStreams CurrentStreams() {
        Engine engine = Engine.currentOrNull();
        // Null streams: an engine not started yet
        return engine != null ? engine.random() : null;
    }
}
