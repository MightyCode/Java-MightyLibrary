package io.github.mightycode.mightylib.random;

import io.github.mightycode.mightylib.registry.Identifier;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Named generators that all derive from one master seed: what draws in one stream changes nothing in the others. The
 * ones of an engine are given by {@code Engine.random()}; a test or a tool makes its own.
 *
 * <p>A stream depends on the master seed and on its name only, never on the order the streams are asked in: a stream
 * added to a game leaves the draws of the others as they were. For one thread: the main one for the streams of an
 * engine (a worker gets a {@link SeededRandom#fork()} made there).
 */
public final class RandomStreams {
    /** The name of {@link #game()}. */
    public static final Identifier GAME = Identifier.of(Identifier.ENGINE_NAMESPACE, "game");
    /** The name of {@link #effects()}. */
    public static final Identifier EFFECTS = Identifier.of(Identifier.ENGINE_NAMESPACE, "effects");
    /** The name of {@link #sounds()}. */
    public static final Identifier SOUNDS = Identifier.of(Identifier.ENGINE_NAMESPACE, "sounds");

    // FNV-1a, 64 bits
    private static final long FNV_BASIS = 0xCBF29CE484222325L;
    private static final long FNV_PRIME = 0x100000001B3L;

    private final Map<Identifier, SeededRandom> streams = new LinkedHashMap<>();
    private final Map<Identifier, SeededRandom> view = Collections.unmodifiableMap(streams);
    private final SeededRandom game;
    private final SeededRandom effects;
    private final SeededRandom sounds;
    private long seed;

    public RandomStreams(long seed) {
        this.seed = seed;
        game = stream(GAME);
        effects = stream(EFFECTS);
        sounds = stream(SOUNDS);
    }

    /** What counts for the game: the rules, the enemies, the loot. */
    public SeededRandom game() { return game; }

    /** What is only seen: the particles and the shakes of the engine draw here. */
    public SeededRandom effects() { return effects; }

    /** What is only heard: the engine draws the variants of the sounds here. */
    public SeededRandom sounds() { return sounds; }

    /** The stream of this name, made at the first call, then always the same object. */
    public SeededRandom stream(Identifier name) {
        SeededRandom stream = streams.get(Objects.requireNonNull(name, "name"));
        if (stream == null) {
            stream = new SeededRandom(SeedOf(seed, name));
            streams.put(name, stream);
        }
        return stream;
    }

    /** Every stream made so far, by name, in the order they were made (read only view). */
    public Map<Identifier, SeededRandom> streams() { return view; }

    /** The master seed: the one of the constructor or of the last {@link #setSeed}. */
    public long seed() { return seed; }

    /**
     * Changes the master seed and puts every stream at the start of its draws; the generators stay the same objects,
     * and the streams made later derive from this seed.
     */
    public void setSeed(long seed) {
        this.seed = seed;
        for (Map.Entry<Identifier, SeededRandom> stream : streams.entrySet())
            stream.getValue().setSeed(SeedOf(seed, stream.getKey()));
    }

    // Frozen like the draws of SeededRandom. The hash of the text is written here: the one of the JDK is on 32 bits,
    // two names would too easily share their draws
    private static long SeedOf(long master, Identifier name) {
        long hash = FNV_BASIS;
        for (byte b : name.toString().getBytes(StandardCharsets.UTF_8))
            hash = (hash ^ (b & 0xFF)) * FNV_PRIME;
        // The master seed scrambled first: two close ones do not give the same seeds to two close names
        return SeededRandom.Mix(SeededRandom.Mix(master) ^ hash);
    }
}
