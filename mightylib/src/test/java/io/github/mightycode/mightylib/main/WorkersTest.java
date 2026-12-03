package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

// The workers of each engine on the pool of the process: the pool grows to the largest quota, each engine runs at most
// its quota at once with itself bound to the thread, its stop waits then interrupts its own tasks only. Engines that
// are not started; the test thread has no engine
class WorkersTest {
    private static final long WAIT_SECONDS = 10;

    private final List<LogEntry> entries = new CopyOnWriteArrayList<>();
    private final ILogListener listener = entries::add;

    @BeforeEach
    void noPool() {
        assertEquals(0, EngineProcess.runningEngines());
        assertNull(Engine.currentOrNull());
        EngineProcess.stopPoolWithoutEngine();
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopPool() {
        Logger.RemoveListener(listener);
        EngineProcess.stopPoolWithoutEngine();
    }

    private static Engine engine(int quota) {
        return new Engine(new EngineConfig().setMaxThreads(quota));
    }

    private List<LogEntry> errors(String start) {
        return entries.stream().filter(entry -> entry.level() == ELogLevel.ERROR && entry.message().startsWith(start))
                .collect(Collectors.toList());
    }

    // A task that holds its place until released; it gives whether it saw an interruption
    private static CompletableFuture<Boolean> holding(Workers workers, CountDownLatch started, CountDownLatch release) {
        CompletableFuture<Boolean> interrupted = new CompletableFuture<>();
        workers.execute(() -> {
            started.countDown();
            try {
                release.await();
                interrupted.complete(false);
            } catch (InterruptedException e) {
                interrupted.complete(true);
            }
        });
        return interrupted;
    }

    private static void await(CountDownLatch latch) throws InterruptedException {
        assertTrue(latch.await(WAIT_SECONDS, TimeUnit.SECONDS), "never reached");
    }

    @Test
    void thePoolGrowsToTheLargestQuota() throws Exception {
        assertEquals(0, Workers.ThreadCount());
        engine(2).workers().start(2);
        assertEquals(2, Workers.ThreadCount());
        engine(5).workers().start(5);
        assertEquals(5, Workers.ThreadCount());
        // Never shrunk
        engine(3).workers().start(3);
        assertEquals(5, Workers.ThreadCount());
        // 0 or less counts as 1
        assertEquals(1, engine(0).workers().quota());
        assertTrue(errors("Workers").isEmpty(), entries.toString());
    }

    @Test
    void withoutEngineThePoolHasTheDefaultSizeAndNoEngineIsBound() throws Exception {
        AtomicReference<Engine> seen = new AtomicReference<>(engine(1));
        Workers.Run(() -> seen.set(Engine.currentOrNull())).get(WAIT_SECONDS, TimeUnit.SECONDS);
        assertNull(seen.get());
        assertEquals(EngineProcess.DEFAULT_POOL_SIZE, Workers.ThreadCount());
    }

    @Test
    void aTaskRunsWithItsEngineBound() throws Exception {
        Engine engine = engine(2);
        assertSame(engine, engine.workers().supply(Engine::currentOrNull).get(WAIT_SECONDS, TimeUnit.SECONDS));
        // The convenience aims at the engine of the caller
        try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
            assertSame(engine.workers().executor(), Workers.Executor());
            assertSame(engine, Workers.Supply(Engine::currentOrNull).get(WAIT_SECONDS, TimeUnit.SECONDS));
        }
        // The thread of the pool is unbound after the task
        assertNull(Workers.Supply(Engine::currentOrNull).get(WAIT_SECONDS, TimeUnit.SECONDS));
    }

    @Test
    void eachEngineRespectsItsQuota() throws Exception {
        Engine blocked = engine(1);
        // The pool has the largest quota (3), one thread held by the blocked engine: two left for the other one
        Engine other = engine(3);
        other.workers().start(3);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holding(blocked.workers(), started, release);
        await(started);

        AtomicBoolean secondRan = new AtomicBoolean();
        blocked.workers().execute(() -> secondRan.set(true));
        assertEquals(1, blocked.workers().waitingTasks());
        assertEquals(1, blocked.workers().runningTasks());

        // The other engine goes on, two of its tasks at once
        CountDownLatch both = new CountDownLatch(2);
        CompletableFuture<Void> first = other.workers().run(() -> {
            both.countDown();
            awaitQuietly(both);
        });
        CompletableFuture<Void> second = other.workers().run(() -> {
            both.countDown();
            awaitQuietly(both);
        });
        CompletableFuture.allOf(first, second).get(WAIT_SECONDS, TimeUnit.SECONDS);
        assertFalse(secondRan.get());

        release.countDown();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (!secondRan.get() && System.nanoTime() < end)
            Thread.sleep(1);
        assertTrue(secondRan.get());
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            assertTrue(latch.await(WAIT_SECONDS, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void aTaskThatThrowsIsAnErrorAndGivesItsPlaceBack() throws Exception {
        Engine engine = engine(1);
        AtomicReference<Throwable> next = new AtomicReference<>();
        OutputCapture.errorsOf(() -> {
            engine.workers().execute(() -> {
                throw new IllegalStateException("expected by the test");
            });
            try {
                engine.workers().run(() -> { }).get(WAIT_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                next.set(e);
            }
        });

        assertNull(next.get());
        List<LogEntry> errors = errors("Uncaught exception in the thread MightyLibrary-Worker-");
        assertEquals(1, errors.size(), entries.toString());
        assertEquals("expected by the test", errors.get(0).error().getMessage());
    }

    @Test
    void theStopWaitsForTheTasksThatEndInTime() throws Exception {
        Engine engine = engine(1);
        AtomicInteger ran = new AtomicInteger();
        for (int i = 0; i < 3; ++i) {
            engine.workers().execute(() -> {
                sleepQuietly(20);
                ran.incrementAndGet();
            });
        }

        engine.workers().stop();
        assertEquals(3, ran.get());
        assertTrue(errors("Workers").isEmpty(), entries.toString());
        assertThrows(RejectedExecutionException.class, () -> engine.workers().execute(() -> { }));
        assertThrows(RejectedExecutionException.class, () -> engine.workers().run(() -> { }));
    }

    private static void sleepQuietly(long milliseconds) {
        try {
            Thread.sleep(milliseconds);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    void theStopInterruptsItsRunningTasksAndDropsItsQueueWhileTheOtherEngineGoesOn() throws Exception {
        Engine stopped = engine(1);
        Engine other = engine(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch never = new CountDownLatch(1);
        CompletableFuture<Boolean> interrupted = holding(stopped.workers(), started, never);
        await(started);
        AtomicInteger dropped = new AtomicInteger();
        stopped.workers().execute(dropped::incrementAndGet);
        stopped.workers().execute(dropped::incrementAndGet);

        OutputCapture.errorsOf(() -> stopped.workers().stop(50));

        assertTrue(interrupted.get(WAIT_SECONDS, TimeUnit.SECONDS));
        List<LogEntry> errors = errors("Workers of the engine");
        assertEquals(1, errors.size(), entries.toString());
        assertTrue(errors.get(0).message().contains("1 running task(s) interrupted, 2 waiting task(s) dropped"),
                errors.get(0).message());
        // The other engine goes on
        assertEquals("other", other.workers().supply(() -> "other").get(WAIT_SECONDS, TimeUnit.SECONDS));
        // The interrupted task ends on its own thread
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
        while (stopped.workers().runningTasks() > 0 && System.nanoTime() < end)
            Thread.sleep(1);
        assertEquals(0, stopped.workers().runningTasks());
        assertEquals(0, dropped.get());
    }

    @Test
    void theInterruptionOfTheStopIsNeverSeenByTheNextTaskOfTheThread() throws Exception {
        // One thread in the pool: the next task runs on the thread of the interrupted one
        Engine stopped = engine(1);
        Engine next = engine(1);
        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean release = new AtomicBoolean();
        AtomicBoolean sawInterruption = new AtomicBoolean();
        AtomicReference<Thread> firstThread = new AtomicReference<>();
        // Ignores the interruption: still running when the next task is given to the pool
        stopped.workers().execute(() -> {
            firstThread.set(Thread.currentThread());
            started.countDown();
            while (!release.get())
                Thread.onSpinWait();
            sawInterruption.set(Thread.currentThread().isInterrupted());
        });
        await(started);
        assertEquals(1, Workers.ThreadCount());

        OutputCapture.errorsOf(() -> stopped.workers().stop(20));
        CompletableFuture<Boolean> nextInterrupted = next.workers().supply(() -> Thread.currentThread().isInterrupted());
        CompletableFuture<Thread> nextThread = next.workers().supply(Thread::currentThread);
        release.set(true);

        assertFalse(nextInterrupted.get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertSame(firstThread.get(), nextThread.get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertTrue(sawInterruption.get());
    }

    @Test
    void aTaskGivenToTheBusyPoolButNotStartedIsDroppedByTheStop() throws Exception {
        // One thread in the pool, held by the other engine
        Engine busy = engine(1);
        Engine stopped = engine(1);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        holding(busy.workers(), started, release);
        await(started);

        AtomicBoolean ran = new AtomicBoolean();
        stopped.workers().execute(() -> ran.set(true));
        assertEquals(1, stopped.workers().runningTasks());
        OutputCapture.errorsOf(() -> stopped.workers().stop(20));
        assertEquals(0, stopped.workers().runningTasks());
        assertTrue(errors("Workers of the engine").get(0).message()
                .contains("0 running task(s) interrupted, 1 waiting task(s) dropped"), entries.toString());

        release.countDown();
        // The pool runs what was given after: the dropped task does not run
        assertEquals("after", busy.workers().supply(() -> "after").get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertFalse(ran.get());
    }

    @Test
    void thePoolStopsWithTheLastEngine() {
        EngineProcess.engineStarted();
        EngineProcess.engineStarted();
        try {
            engine(2).workers().start(2);
            assertEquals(2, Workers.ThreadCount());
            // A running engine keeps the pool: not stopped by the tests either
            EngineProcess.stopPoolWithoutEngine();
            assertEquals(2, Workers.ThreadCount());
        } finally {
            EngineProcess.engineStopped();
        }
        assertEquals(2, Workers.ThreadCount());

        EngineProcess.engineStopped();
        assertEquals(0, Workers.ThreadCount());
    }
}
