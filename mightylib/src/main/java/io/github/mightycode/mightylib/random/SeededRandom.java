package io.github.mightycode.mightylib.random;

import io.github.mightycode.mightylib.random.internal.RandomAccess;

import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.List;
import java.util.Objects;
import java.util.Random;

/**
 * A {@link Random} whose draws depend on its seed only: the same seed and the same calls give the same values on every
 * machine and every version of Java, and close seeds give unrelated values. Its whole state is one number, that a game
 * saves ({@link #state()}) and gives back ({@link #setState}).
 *
 * <p>The guarantee covers the methods declared here and what the JDK builds on them ({@code Collections.shuffle}), not
 * the streams ({@code ints()}...) nor the methods that later versions of Java add to {@code Random}.
 *
 * <p>Unlike {@code Random}, for one thread at a time: give a task its own generator ({@link #fork()}). Predictable:
 * never for a secret. Not serializable by Java: save {@link #state()}.
 */
// SplitMix64: a counter that advances by a constant step, each value scrambled into a draw. Frozen: a change of any
// draw breaks the saves and the replays of the games (SeededRandomTest holds the values).
@SuppressWarnings("UnsynchronizedOverridesSynchronized") // one thread, said by the Javadoc: a lock per draw is waste
public final class SeededRandom extends Random {
    private static final long serialVersionUID = 1L;

    // 2^64 / golden ratio, odd: the counter goes through every long before it repeats
    private static final long STEP = 0x9E3779B97F4A7C15L;
    private static final long TWO_POW_32 = 1L << 32;

    // No initial value on these fields, even the default one: the constructor of Random calls setSeed before the
    // initializers of this class, which would erase what it set
    private long seed;
    private long state;
    // See RandomAccess
    private int runs;

    static {
        RandomAccess.setSeeded(random -> random.runs);
    }

    public SeededRandom(long seed) {
        super(seed);
    }

    // The bits of the value spread over the whole long, one to one
    static long Mix(long value) {
        long z = value;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** Goes back to the start of the draws of this seed. */
    @Override
    public void setSeed(long seed) {
        this.seed = seed;
        state = seed;
        ++runs;
    }

    /** The seed of the constructor or of the last {@link #setSeed}. */
    public long seed() { return seed; }

    /** Where the generator is in its draws: given to {@link #setState}, the same draws follow. */
    public long state() { return state; }

    /** Goes back to a saved {@link #state()}; {@link #seed()} stays the same. */
    public void setState(long state) {
        this.state = state;
        ++runs;
    }

    /** A new generator with its own draws, to give to a task or a worker; takes one draw from this one. */
    public SeededRandom fork() {
        return new SeededRandom(nextLong());
    }

    // ---- The draws of Random ----

    @Override
    protected int next(int bits) {
        return (int) (nextLong() >>> (64 - bits));
    }

    @Override
    public long nextLong() {
        state += STEP;
        return Mix(state);
    }

    @Override
    public int nextInt() {
        return (int) (nextLong() >>> 32);
    }

    /** An integer from 0 to {@code bound} excluded, each as likely as the others. */
    @Override
    public int nextInt(int bound) {
        if (bound <= 0)
            throw new IllegalArgumentException("The bound of a draw is above 0, not " + bound);
        return (int) below(bound);
    }

    // From 0 to count excluded, count from 1 to 2^32. The high half of (32 random bits * count) is the draw; the low
    // half tells the few products that would make some values more likely, drawn again
    private long below(long count) {
        long product = (nextLong() >>> 32) * count;
        long low = product & (TWO_POW_32 - 1);
        if (low < count) {
            long excess = TWO_POW_32 % count;
            while (low < excess) {
                product = (nextLong() >>> 32) * count;
                low = product & (TWO_POW_32 - 1);
            }
        }
        return product >>> 32;
    }

    @Override
    public boolean nextBoolean() {
        return nextLong() < 0;
    }

    /** A number from 0 to 1 excluded. */
    @Override
    public float nextFloat() {
        return (nextLong() >>> 40) * 0x1p-24f;
    }

    /** A number from 0 to 1 excluded. */
    @Override
    public double nextDouble() {
        return (nextLong() >>> 11) * 0x1p-53;
    }

    /** A number of the normal distribution of mean 0 and standard deviation 1. */
    // Polar method. It gives two values: the second one is dropped, kept it would be a state outside of state().
    // StrictMath: the same bits on every machine
    @Override
    public double nextGaussian() {
        double x;
        double squared;
        do {
            x = 2 * nextDouble() - 1;
            double y = 2 * nextDouble() - 1;
            squared = x * x + y * y;
        } while (squared >= 1 || squared == 0);
        return x * StrictMath.sqrt(-2 * StrictMath.log(squared) / squared);
    }

    @Override
    public void nextBytes(byte[] bytes) {
        long bits = 0;
        for (int i = 0; i < bytes.length; ++i) {
            if (i % Long.BYTES == 0)
                bits = nextLong();
            bytes[i] = (byte) bits;
            bits >>>= Byte.SIZE;
        }
    }

    // ---- The draws of a game ----

    /**
     * An integer from {@code min} to {@code max}, both included, each as likely as the others.
     * @throws IllegalArgumentException if {@code min} is above {@code max}
     */
    public int range(int min, int max) {
        return (int) range(min, (long) max);
    }

    /**
     * An integer from {@code min} to {@code max}, both included, each as likely as the others.
     * @throws IllegalArgumentException if {@code min} is above {@code max}
     */
    public long range(long min, long max) {
        if (min > max)
            throw new IllegalArgumentException("Empty range: " + min + " to " + max);

        // Unsigned: from 0 to 2^64 - 1
        long span = max - min;
        if (span >= 0 && span < TWO_POW_32)
            return min + below(span + 1);

        // As many bits as the span has, drawn again above it (less than two draws on average)
        int unusedBits = Long.numberOfLeadingZeros(span);
        long drawn;
        do {
            drawn = nextLong() >>> unusedBits;
        } while (Long.compareUnsigned(drawn, span) > 0);
        return min + drawn;
    }

    /**
     * A number from {@code min} to {@code max} excluded ({@code min} when they are equal).
     * @throws IllegalArgumentException if {@code min} is above {@code max}, or one of them is not a finite number
     */
    public float range(float min, float max) {
        if (!Float.isFinite(min) || !Float.isFinite(max) || min > max)
            throw new IllegalArgumentException("Empty or infinite range: " + min + " to " + max);

        // In double: the difference of two floats may be above the greatest float
        float drawn = (float) (min + ((double) max - min) * nextFloat());
        // The rounding to a float may reach the bound
        return drawn < max || min == max ? drawn : Math.nextDown(max);
    }

    /** True with this probability: never at 0, always at 1. Takes one draw whatever the probability. */
    public boolean chance(float probability) {
        return nextFloat() < probability;
    }

    /**
     * An element of the list, each as likely as the others.
     * @throws IllegalArgumentException if the list is empty
     */
    public <T> T pick(List<T> list) {
        if (Objects.requireNonNull(list, "list").isEmpty())
            throw new IllegalArgumentException("Nothing to pick in an empty list");
        return list.get(nextInt(list.size()));
    }

    // ---- Java serialization: refused, the one of Random would lose the state ----

    private void writeObject(ObjectOutputStream stream) throws NotSerializableException {
        throw new NotSerializableException(SeededRandom.class.getName() + ": save state()");
    }

    private void readObject(ObjectInputStream stream) throws NotSerializableException {
        throw new NotSerializableException(SeededRandom.class.getName() + ": save state()");
    }
}
