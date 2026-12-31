package io.github.mightycode.mightylib;

import java.lang.management.ManagementFactory;
import java.util.Locale;
import java.util.function.IntConsumer;

// A copy of io.github.mightycode.mightylib.test.Allocations (the test kit) for the tests of the library, which cannot
// depend on the kit (the kit depends on the library): change both together.
/**
 * Measures what code allocates on the heap, to check that an operation run at each frame (a draw, a frame change, a
 * hash read in a map) allocates nothing. The bytes are read from the allocation counter of the calling thread (the
 * one JMH reads for its {@code gc.alloc.rate.norm}): only what the thread that calls these methods allocates is
 * counted, and the code measured runs on that thread.
 * <p>
 * A fixed threshold of bytes is never stable: the code the JIT has not compiled yet, the read of the counter itself
 * and the warm-up of the buffers allocate a little whatever is measured. So the operations are run N times then 4N
 * times: the fixed costs cancel out, what grows with the count is allocated by each operation. The first pass warms
 * up and is ignored; the fewest bytes of N and of 4N operations over the other passes are kept (an allocation per
 * operation is in every pass, the noise is not). A real allocation costs at least 16 bytes: less than 1 byte per
 * operation is none.
 * <p>
 * The JVM itself allocates on the thread measured: a method that becomes hot has the classes of its signature looked up
 * there before it is compiled, a few strings each time. On a busy machine these compilations spread over many passes,
 * so passes are added while the measure is not under 1 byte, up to a limit: an operation that allocates still does in
 * all of them.
 * <p>
 * Usable without JUnit: the assertions throw an {@link AssertionError}. Needs a JVM whose
 * {@code com.sun.management.ThreadMXBean} counts the allocations (HotSpot, OpenJ9).
 */
public final class Allocations {
    // Passes of N then 4N operations, the first one warms up; more of them while the measure sees allocations
    private static final int PASSES = 4;
    private static final int MAX_PASSES = 40;
    // Below one byte per operation, nothing is allocated per operation (an object is at least 16 bytes)
    private static final double MAX_BYTES_PER_OPERATION = 1;

    private Allocations() {}

    /**
     * The bytes allocated per operation by the calling thread: {@code run.accept(count)} then
     * {@code run.accept(4 * count)} on several passes (40 at most when something is allocated), the gap between the
     * fewest bytes of each divided by {@code 3 * count}. {@code run} runs
     * that number of operations on the calling thread; what it does outside the operations (a set-up before the loop)
     * must not depend on the number. Below 1, nothing is allocated per operation; it may be a little negative.
     *
     * @param count N, at least 1: a few thousand operations make the measure stable
     */
    public static double bytesPerOperation(IntConsumer run, int count) {
        return measure(run, null, count).perOperation;
    }

    /**
     * Same as {@link #bytesPerOperation(IntConsumer, int)}, with {@code after} run after each measured run, outside
     * the measure: what clears the state the operations left (a batch ended, recorded calls cleared) so that the next
     * run starts from the same state.
     */
    public static double bytesPerOperation(IntConsumer run, Runnable after, int count) {
        return measure(run, after, count).perOperation;
    }

    /**
     * Fails with an {@link AssertionError} when the operations allocate 1 byte or more each
     * ({@link #bytesPerOperation(IntConsumer, int)}); the message gives the bytes of each pass.
     */
    public static void assertNoAllocationPerOperation(IntConsumer run, int count) {
        assertNoAllocation(measure(run, null, count));
    }

    /**
     * Same as {@link #assertNoAllocationPerOperation(IntConsumer, int)}, with {@code after} run after each measured
     * run, outside the measure ({@link #bytesPerOperation(IntConsumer, Runnable, int)}).
     */
    public static void assertNoAllocationPerOperation(IntConsumer run, Runnable after, int count) {
        assertNoAllocation(measure(run, after, count));
    }

    /**
     * The least bytes allocated by the calling thread in one run of {@code run}, over {@code windows} measured runs
     * after one run to warm up. For a measure of another dimension than a number of operations: the frames of a
     * scene of N objects against those of 4N objects, each measured by this method, then compared by the test.
     *
     * @param windows the measured runs, at least 1
     */
    public static long leastBytes(Runnable run, int windows) {
        if (windows < 1)
            throw new IllegalArgumentException("At least one window: " + windows);
        com.sun.management.ThreadMXBean threads = counter();
        long thread = Thread.currentThread().getId();
        run.run();
        long least = Long.MAX_VALUE;
        for (int window = 0; window < windows; ++window) {
            long before = threads.getThreadAllocatedBytes(thread);
            run.run();
            least = Math.min(least, threads.getThreadAllocatedBytes(thread) - before);
        }
        return least;
    }

    private static void assertNoAllocation(Measure measure) {
        if (!(measure.perOperation < MAX_BYTES_PER_OPERATION))
            throw new AssertionError(String.format(Locale.ROOT,
                    "%.2f bytes allocated per operation (at most %.0f): %s", measure.perOperation,
                    MAX_BYTES_PER_OPERATION, measure.passes));
    }

    private static Measure measure(IntConsumer run, Runnable after, int count) {
        if (count < 1 || count > Integer.MAX_VALUE / 4)
            throw new IllegalArgumentException("Count out of [1, " + Integer.MAX_VALUE / 4 + "]: " + count);
        com.sun.management.ThreadMXBean threads = counter();
        long thread = Thread.currentThread().getId();
        long leastOnce = Long.MAX_VALUE, leastFourTimes = Long.MAX_VALUE;
        double perOperation = 0;
        StringBuilder passes = new StringBuilder("bytes of ").append(count).append('/').append(4 * count)
                .append(" operations per pass (the first one warms up):");
        for (int pass = 0; pass < PASSES || (pass < MAX_PASSES && perOperation >= MAX_BYTES_PER_OPERATION);
             ++pass) {
            long once = allocated(threads, thread, run, after, count);
            long fourTimes = allocated(threads, thread, run, after, 4 * count);
            // The least of each, not of the gaps: noise in the N operations of a pass would hide what the 4N allocate
            if (pass > 0) {
                leastOnce = Math.min(leastOnce, once);
                leastFourTimes = Math.min(leastFourTimes, fourTimes);
                perOperation = (leastFourTimes - leastOnce) / (3.0 * count);
            }
            passes.append(' ').append(once).append('/').append(fourTimes);
        }
        return new Measure(perOperation, passes.toString());
    }

    // The bytes the thread allocates in run.accept(count); after runs outside the measure
    private static long allocated(com.sun.management.ThreadMXBean threads, long thread, IntConsumer run,
                                  Runnable after, int count) {
        long before = threads.getThreadAllocatedBytes(thread);
        run.accept(count);
        long allocated = threads.getThreadAllocatedBytes(thread) - before;
        if (after != null)
            after.run();
        return allocated;
    }

    private static com.sun.management.ThreadMXBean counter() {
        java.lang.management.ThreadMXBean bean = ManagementFactory.getThreadMXBean();
        if (!(bean instanceof com.sun.management.ThreadMXBean)
                || !((com.sun.management.ThreadMXBean) bean).isThreadAllocatedMemorySupported())
            throw new UnsupportedOperationException("This JVM does not count the bytes allocated by a thread");
        com.sun.management.ThreadMXBean threads = (com.sun.management.ThreadMXBean) bean;
        if (!threads.isThreadAllocatedMemoryEnabled())
            threads.setThreadAllocatedMemoryEnabled(true);
        return threads;
    }

    private static final class Measure {
        final double perOperation;
        final String passes;

        Measure(double perOperation, String passes) {
            this.perOperation = perOperation;
            this.passes = passes;
        }
    }
}
