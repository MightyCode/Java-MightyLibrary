package io.github.mightycode.mightylib.random;

import io.github.mightycode.mightylib.Allocations;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.NotSerializableException;
import java.io.ObjectOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SeededRandomTest {
    private static final long OTHER_SEED = -123456789;

    // The values below were computed by another program, from the description of the algorithm. They never change: the
    // saves and the replays of the games depend on them
    private static <T> void assertDraws(long seed, Function<SeededRandom, T> draw, List<T> expected) {
        SeededRandom random = new SeededRandom(seed);
        List<T> drawn = new ArrayList<>();
        for (int i = 0; i < expected.size(); ++i)
            drawn.add(draw.apply(random));
        assertEquals(expected, drawn);
    }

    @Test
    void theDrawsOfASeedNeverChange() {
        assertDraws(0, SeededRandom::nextLong,
                List.of(-2152535657050944081L, 7960286522194355700L, 487617019471545679L, -537132696929009172L));
        assertDraws(0, SeededRandom::nextInt, List.of(-501176263, 1853398634, 113532184));
        assertDraws(0, r -> r.nextInt(10), List.of(8, 4, 0, 9, 1, 3, 1, 7));
        assertDraws(0, SeededRandom::nextBoolean, List.of(true, false, false, true, false, false));
        assertDraws(0, SeededRandom::nextFloat, List.of(0.8833107948303223f, 0.4315279722213745f, 0.02643376588821411f));
        assertDraws(0, SeededRandom::nextDouble,
                List.of(0.8833108082136426, 0.43152799704850997, 0.026433771592597743));
        assertDraws(0, r -> r.range(1, 10), List.of(9, 5, 1, 10, 2, 4, 2, 8));
        assertDraws(0, r -> r.range(1L, 10L), List.of(9L, 5L, 1L, 10L, 2L, 4L, 2L, 8L));

        // More values than 32 bits: drawn again above the bound
        assertDraws(0, r -> r.range(0L, 1L << 40), List.of(948940100931L, 58128478464L, 233858847907L, 719796967656L, 382339480638L));
        assertDraws(5, r -> r.range(Long.MIN_VALUE, Long.MAX_VALUE),
                List.of(-2088760876700417190L, 4654242949169100536L));
        assertDraws(0, r -> r.range(-1f, 2f), List.of(1.6499323844909668f, 0.29458391666412354f, -0.9206987023353577f));

        assertDraws(OTHER_SEED, SeededRandom::nextLong,
                List.of(5762647331939305697L, 9105081355932538568L, 8380502598680467259L, -1414117782165864174L));
        assertDraws(OTHER_SEED, SeededRandom::nextInt, List.of(1341720887, 2119941952, 1951237814));
        assertDraws(OTHER_SEED, r -> r.nextInt(10), List.of(3, 4, 4, 9, 4, 2, 0, 6));
        assertDraws(OTHER_SEED, SeededRandom::nextFloat,
                List.of(0.3123937249183655f, 0.4935874342918396f, 0.4543079137802124f));
        assertDraws(OTHER_SEED, SeededRandom::nextDouble,
                List.of(0.31239373782781954, 0.49358744933796594, 0.4543079562004888));
    }

    @Test
    void theGaussianAndTheBytesOfASeedNeverChange() {
        double[] expected = {0.9845279121083984, -0.712066156240293, -0.6223807147869015};
        SeededRandom random = new SeededRandom(0);
        for (double value : expected)
            assertEquals(value, random.nextGaussian(), 1e-14);

        byte[] bytes = new byte[10];
        new SeededRandom(0).nextBytes(bytes);
        assertArrayEquals(new byte[] {-81, -51, 29, 123, 57, -88, 32, -30, -12, 101}, bytes);
        new SeededRandom(OTHER_SEED).nextBytes(bytes);
        assertArrayEquals(new byte[] {-31, 72, 24, 114, 55, 9, -7, 79, -56, 22}, bytes);
    }

    // java.util.Random gives 0.7305 to 0.7311 there
    @Test
    void closeSeedsGiveUnrelatedFirstDraws() {
        for (long first = 0; first <= 5; ++first) {
            for (long second = first + 1; second <= 5; ++second) {
                float gap = Math.abs(new SeededRandom(first).nextFloat() - new SeededRandom(second).nextFloat());
                assertTrue(gap > 0.005f, "seeds " + first + " and " + second + ": " + gap);
            }
        }
    }

    @Test
    void theBoundsAreReachedAndNeverPassed() {
        SeededRandom random = new SeededRandom(3);
        int[] counts = new int[7];
        for (int i = 0; i < 70_000; ++i)
            ++counts[random.range(-3, 3) + 3];
        // 10 000 each, standard deviation 93
        for (int count : counts)
            assertEquals(10_000, count, 500);

        for (int i = 0; i < 10_000; ++i) {
            float value = random.range(-1f, 2f);
            assertTrue(value >= -1f && value < 2f);
        }
        assertEquals(5, random.range(5, 5));
        assertEquals(5L, random.range(5L, 5L));
        assertEquals(5f, random.range(5f, 5f));
    }

    // Two floats next to each other: the rounding would give the bound one time out of two
    @Test
    void theGreatestFloatIsExcludedWhateverTheRounding() {
        SeededRandom random = new SeededRandom(1);
        for (int i = 0; i < 100; ++i)
            assertEquals(1f, random.range(1f, Math.nextUp(1f)));
        for (int i = 0; i < 100; ++i)
            assertTrue(Float.isFinite(random.range(-Float.MAX_VALUE, Float.MAX_VALUE)));
    }

    @Test
    void theWidestRangesStayInTheirBounds() {
        SeededRandom random = new SeededRandom(9);
        boolean negative = false;
        boolean positive = false;
        for (int i = 0; i < 1_000; ++i) {
            long any = random.range(Long.MIN_VALUE, Long.MAX_VALUE);
            negative |= any < 0;
            positive |= any > 0;
            assertTrue(random.range(Long.MIN_VALUE, Long.MAX_VALUE - 1) < Long.MAX_VALUE);
            assertTrue(random.range(-1L, Long.MAX_VALUE) >= -1);
            long above32Bits = random.range(0L, 1L << 32);
            assertTrue(above32Bits >= 0 && above32Bits <= 1L << 32);
        }
        assertTrue(negative && positive);

        negative = false;
        positive = false;
        for (int i = 0; i < 1_000; ++i) {
            int any = random.range(Integer.MIN_VALUE, Integer.MAX_VALUE);
            negative |= any < 0;
            positive |= any > 0;
        }
        assertTrue(negative && positive);
    }

    // 2^32 is not a multiple of 3 * 2^29: a draw without rejection gives some of the values twice as often, all with
    // the same remainder by 3
    @Test
    void aLargeBoundIsNotBiased() {
        SeededRandom random = new SeededRandom(4);
        int bound = 3 << 29;
        int low = 0;
        for (int i = 0; i < 90_000; ++i) {
            int drawn = random.nextInt(bound);
            assertTrue(drawn >= 0 && drawn < bound);
            if (drawn % 3 == 0)
                ++low;
        }
        assertEquals(30_000, low, 700);
    }

    @Test
    void anEmptyRangeIsRefused() {
        SeededRandom random = new SeededRandom(0);
        assertThrows(IllegalArgumentException.class, () -> random.range(2, 1));
        assertThrows(IllegalArgumentException.class, () -> random.range(2L, 1L));
        assertThrows(IllegalArgumentException.class, () -> random.range(2f, 1f));
        assertThrows(IllegalArgumentException.class, () -> random.range(0f, Float.NaN));
        assertThrows(IllegalArgumentException.class, () -> random.range(0f, Float.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> random.nextInt(0));
        assertThrows(IllegalArgumentException.class, () -> random.pick(List.of()));
        assertEquals(0, random.state(), "a refused draw takes nothing");
    }

    @Test
    void chanceAndPick() {
        SeededRandom random = new SeededRandom(5);
        int won = 0;
        for (int i = 0; i < 10_000; ++i) {
            assertFalse(random.chance(0));
            assertTrue(random.chance(1));
            if (random.chance(0.25f))
                ++won;
        }
        assertEquals(2_500, won, 250);

        List<String> list = List.of("a", "b", "c");
        List<String> missing = new ArrayList<>(list);
        for (int i = 0; i < 100; ++i)
            missing.remove(random.pick(list));
        assertTrue(missing.isEmpty());
    }

    // The gaussian is in the middle: java.util.Random keeps a second value that its state does not tell
    @Test
    void aSavedStateGivesTheSameDraws() {
        SeededRandom random = new SeededRandom(11);
        random.nextGaussian();
        long state = random.state();
        double gaussian = random.nextGaussian();
        long next = random.nextLong();

        SeededRandom loaded = new SeededRandom(99);
        loaded.setState(state);
        assertEquals(gaussian, loaded.nextGaussian());
        assertEquals(next, loaded.nextLong());
        assertEquals(99, loaded.seed(), "the seed is not the state");

        random.setSeed(11);
        assertEquals(11, random.seed());
        assertEquals(new SeededRandom(11).nextLong(), random.nextLong());
    }

    @Test
    void aForkHasItsOwnDraws() {
        SeededRandom random = new SeededRandom(12);
        SeededRandom fork = random.fork();
        SeededRandom sameParent = new SeededRandom(12);
        SeededRandom sameFork = sameParent.fork();

        for (int i = 0; i < 10; ++i)
            assertEquals(sameFork.nextLong(), fork.nextLong());
        // The draws of the fork took nothing from its parent
        long next = random.nextLong();
        assertEquals(sameParent.nextLong(), next);
        assertNotEquals(next, new SeededRandom(12).fork().nextLong());
    }

    @Test
    void aShuffleIsReplayed() {
        List<Integer> first = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7, 8));
        List<Integer> second = new ArrayList<>(first);
        Collections.shuffle(first, new SeededRandom(21));
        Collections.shuffle(second, new SeededRandom(21));
        assertEquals(first, second);
        assertNotEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8), first);
    }

    @Test
    void theJavaSerializationIsRefused() throws IOException {
        try (ObjectOutputStream stream = new ObjectOutputStream(new ByteArrayOutputStream())) {
            assertThrows(NotSerializableException.class, () -> stream.writeObject(new SeededRandom(1)));
        }
    }

    private double sink;

    @Test
    void aDrawAllocatesNothing() {
        SeededRandom random = new SeededRandom(1);
        List<String> list = List.of("a", "b", "c");
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i) {
                sink += random.nextFloat() + random.nextGaussian() + random.nextInt(7) + random.range(1, 6)
                        + random.range(0f, 3f) + random.range(0L, 1L << 40);
                sink += random.chance(0.5f) ? 1 : random.pick(list).length();
            }
        }, 10_000);
    }
}
