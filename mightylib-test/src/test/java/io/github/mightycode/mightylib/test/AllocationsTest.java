package io.github.mightycode.mightylib.test;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The measure of the allocations: N against 4N, an allocation per operation found, none without
class AllocationsTest {
    // Read by the operations so that the JIT keeps them
    private static volatile Object sink;
    private static volatile int sum;

    @Test
    void anAllocationPerOperationIsFound() {
        double perOperation = Allocations.bytesPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                sink = new byte[16];
        }, 2000);
        // An array of 16 bytes and its header: 32 bytes with compressed headers, more without
        assertTrue(perOperation >= 16, perOperation + " bytes per operation");

        AssertionError error = assertThrows(AssertionError.class,
                () -> Allocations.assertNoAllocationPerOperation(count -> {
                    for (int i = 0; i < count; ++i)
                        sink = new byte[16];
                }, 2000));
        assertTrue(error.getMessage().contains("bytes allocated per operation"), error.getMessage());
        assertTrue(error.getMessage().contains("2000/8000 operations per pass"), error.getMessage());
    }

    @Test
    void operationsWithoutAllocationPass() {
        Allocations.assertNoAllocationPerOperation(count -> {
            int total = 0;
            for (int i = 0; i < count; ++i)
                total += Integer.hashCode(i * 31);
            sum = total;
        }, 2000);
    }

    // A set-up of a fixed cost whatever the count cancels out
    @Test
    void aFixedCostIsNotAnAllocationPerOperation() {
        Allocations.assertNoAllocationPerOperation(count -> sink = new byte[4096], 2000);
    }

    // A JVM busy compiling allocates on the thread during the first passes, less than one object per operation
    @Test
    void theNoiseOfTheFirstPassesIsWaitedOut() {
        int[] runs = {0};
        Allocations.assertNoAllocationPerOperation(count -> {
            ++runs[0];
            // The seven first passes, in their 4N operations only
            if (runs[0] <= 14 && count == 400)
                sink = new byte[4000];
        }, 100);
        assertEquals(16, runs[0], "the first pass without noise ends the measure");
    }

    // Noise in the N operations of a pass does not hide what each operation allocates
    @Test
    void theNoiseOfOnePassHidesNoAllocation() {
        int[] runs = {0};
        double perOperation = Allocations.bytesPerOperation(count -> {
            // The N operations of the second pass
            if (++runs[0] == 3)
                sink = new byte[1_000_000];
            for (int i = 0; i < count; ++i)
                sink = new byte[16];
        }, 2000);
        assertTrue(perOperation >= 16, perOperation + " bytes per operation");
        assertEquals(80, runs[0], "all the passes before it is said");
    }

    // What after does is not measured (here, as much as the last count of operations), and it runs after each measured
    // run
    @Test
    void afterRunsOutsideTheMeasure() {
        List<Object> kept = new ArrayList<>();
        int[] lastCount = {0};
        int[] afters = {0};
        Allocations.assertNoAllocationPerOperation(count -> lastCount[0] = count, () -> {
            for (int i = 0; i < lastCount[0]; ++i)
                kept.add(new byte[64]);
            kept.clear();
            ++afters[0];
        }, 100);
        // Two runs per pass, four passes
        assertEquals(8, afters[0]);
    }

    @Test
    void leastBytesKeepsTheSmallestWindow() {
        int[] runs = {0};
        long least = Allocations.leastBytes(() -> {
            // The warm-up and the first window allocate, the others nothing
            if (runs[0]++ < 2)
                sink = new byte[100_000];
        }, 4);
        assertEquals(5, runs[0], "a warm-up run and four windows");
        assertTrue(least < 1_000, least + " bytes");
    }

    @Test
    void invalidCountsAreRefused() {
        assertThrows(IllegalArgumentException.class, () -> Allocations.bytesPerOperation(count -> {}, 0));
        assertThrows(IllegalArgumentException.class,
                () -> Allocations.bytesPerOperation(count -> {}, Integer.MAX_VALUE / 4 + 1));
        assertThrows(IllegalArgumentException.class, () -> Allocations.leastBytes(() -> {}, 0));
    }
}
