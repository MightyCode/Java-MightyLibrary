package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.*;

// Acceptance of the main thread and the workers per engine: two engines without window, each on its own thread, run
// at the same time. Each one posts to its own main thread and its own workers; the shutdown of one neither waits for
// nor interrupts the tasks of the other; the pool stops with the last one. The thresholds of the Logger and the
// problems are not checked: still shared by the process
class TwoEnginesHeadlessTest {
    private static final long WAIT_SECONDS = 10;
    // The stop of the workers of an engine waits at most this long for its own tasks
    private static final long STOP_WAIT_MILLISECONDS = 1000;

    // An engine and the thread that drives it: its main thread, where its setup, ticks, frames and shutdown run
    private static final class Driven {
        final ExecutorService thread;
        Engine engine;
        Engine.Activation view;

        Driven(String name) {
            thread = Executors.newSingleThreadExecutor(task -> {
                Thread created = new Thread(task, name);
                created.setDaemon(true);
                return created;
            });
        }

        <T> T on(Callable<T> code) throws Exception {
            return thread.submit(code).get(WAIT_SECONDS, TimeUnit.SECONDS);
        }

        <T> Future<T> start(Callable<T> code) {
            return thread.submit(code);
        }

        // On its thread: created, bound to it, set up without window
        int setup(Path resources, Path player) {
            EngineConfig config = new EngineConfig()
                    .setResourcesFolder(resources.toString())
                    .setPlayerDataFolder(player.toString())
                    .setLogFile(false)
                    .setMaxThreads(2);
            engine = new Engine(config);
            // Silent sound, neither standard input nor debug server
            engine.setUnderTest(false);
            // Activated from setup to shutdown, as the test kit does
            view = engine.activate();
            return engine.setupHeadless(new HeadlessEngineTest.RecordingSink());
        }

        // On its thread: ticks and frames, the tasks posted to its main thread run there
        boolean play(int count) {
            for (int i = 0; i < count; ++i) {
                MainLoop.tick(engine);
                MainLoop.frame(engine, System.nanoTime());
            }
            return true;
        }

        int shutdown() {
            try {
                return engine.shutdown(ListError.NO_ERROR);
            } finally {
                view.close();
                view = null;
            }
        }
    }

    private Driven first;
    private Driven second;

    @AfterEach
    void stop() throws Exception {
        for (Driven driven : new Driven[] { first, second }) {
            if (driven == null)
                continue;
            if (driven.view != null)
                driven.on(driven::shutdown);
            driven.thread.shutdownNow();
        }
    }

    // On the thread of the engine: a worker of this engine posts to the main thread of its engine (the convenience),
    // the task runs on the thread of the engine at its next frame
    private static Thread mainThreadSeenFromAWorker(Driven driven) throws Exception {
        CompletableFuture<Thread> ranOn = new CompletableFuture<>();
        Engine seenByWorker = driven.engine.workers().supply(() -> {
            MainThread.Execute(() -> ranOn.complete(Thread.currentThread()));
            return Engine.current();
        }).get(WAIT_SECONDS, TimeUnit.SECONDS);
        assertSame(driven.engine, seenByWorker);

        driven.on(() -> driven.play(1));
        return ranOn.get(WAIT_SECONDS, TimeUnit.SECONDS);
    }

    @Test
    void twoEnginesRunInParallelOnTheirOwnThreads(@TempDir Path resourcesA, @TempDir Path playerA,
                                                  @TempDir Path resourcesB, @TempDir Path playerB) throws Exception {
        assertEquals(0, EngineProcess.runningEngines());
        first = new Driven("TwoEngines-first");
        second = new Driven("TwoEngines-second");

        // Both set up and play at the same time
        Future<Integer> setupA = first.start(() -> first.setup(resourcesA, playerA));
        Future<Integer> setupB = second.start(() -> second.setup(resourcesB, playerB));
        assertEquals(ListError.NO_ERROR, setupA.get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertEquals(ListError.NO_ERROR, setupB.get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertEquals(2, EngineProcess.runningEngines());
        assertNotSame(first.engine, second.engine);

        Future<Boolean> playA = first.start(() -> first.play(50));
        Future<Boolean> playB = second.start(() -> second.play(50));
        assertTrue(playA.get(WAIT_SECONDS, TimeUnit.SECONDS));
        assertTrue(playB.get(WAIT_SECONDS, TimeUnit.SECONDS));

        // Each engine is the one of its thread, its main thread is its own
        Thread threadA = first.on(Thread::currentThread);
        Thread threadB = second.on(Thread::currentThread);
        assertSame(first.engine, first.on(Engine::current));
        assertSame(second.engine, second.on(Engine::current));
        assertTrue(first.on(MainThread::IsMainThread));
        assertTrue(second.on(MainThread::IsMainThread));
        assertFalse(second.on(() -> first.engine.mainThread().isCurrent()));
        assertFalse(first.on(() -> second.engine.mainThread().isCurrent()));
        // The test thread has no engine while engines run: not a main thread
        assertNull(Engine.currentOrNull());
        assertFalse(MainThread.IsMainThread());

        // A task posted by a worker of an engine runs on the thread of this engine only
        assertSame(threadA, mainThreadSeenFromAWorker(first));
        assertSame(threadB, mainThreadSeenFromAWorker(second));

        // A slow task of the second engine runs while the first one stops
        CountDownLatch slowStarted = new CountDownLatch(1);
        CountDownLatch releaseSlow = new CountDownLatch(1);
        AtomicBoolean slowInterrupted = new AtomicBoolean();
        CompletableFuture<Void> slow = second.engine.workers().run(() -> {
            slowStarted.countDown();
            try {
                assertTrue(releaseSlow.await(WAIT_SECONDS, TimeUnit.SECONDS));
            } catch (InterruptedException e) {
                slowInterrupted.set(true);
            }
        });
        assertTrue(slowStarted.await(WAIT_SECONDS, TimeUnit.SECONDS));

        long start = System.nanoTime();
        assertEquals(ListError.NO_ERROR, (int) first.on(first::shutdown));
        long shutdownMilliseconds = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
        // It did not wait for the task of the other engine (that would last the whole delay), nor touched it
        assertTrue(shutdownMilliseconds < STOP_WAIT_MILLISECONDS, shutdownMilliseconds + " ms");
        assertFalse(slow.isDone());
        assertEquals(1, EngineProcess.runningEngines());
        assertTrue(Workers.ThreadCount() > 0);
        assertNull(first.on(Engine::currentOrNull));

        // The second engine goes on
        assertTrue(second.on(() -> second.play(10)));
        assertSame(threadB, mainThreadSeenFromAWorker(second));
        releaseSlow.countDown();
        slow.get(WAIT_SECONDS, TimeUnit.SECONDS);
        assertFalse(slowInterrupted.get());

        // The last engine stops the pool
        assertEquals(ListError.NO_ERROR, (int) second.on(second::shutdown));
        assertEquals(0, EngineProcess.runningEngines());
        assertEquals(0, Workers.ThreadCount());
        assertTrue(MainThread.IsMainThread());
    }
}
