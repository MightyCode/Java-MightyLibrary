package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.algorithms.OutputCapture;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The main thread of each engine: its own queue, the convenience methods aimed at the engine of the caller, the check
// of the main thread with and without engine. Engines that are not started, bound to the thread of the test
class MainThreadTest {
    private static Engine bare() {
        return new Engine(new EngineConfig());
    }

    // Runs the code on a new thread and returns what it gives
    private static <T> T onOtherThread(Supplier<T> code) throws Exception {
        CompletableFuture<T> result = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            try {
                result.complete(code.get());
            } catch (Throwable e) {
                result.completeExceptionally(e);
            }
        }, "MainThreadTest-other");
        thread.start();
        return result.get(10, TimeUnit.SECONDS);
    }

    @Test
    void eachEngineReceivesItsOwnTasks() {
        Engine first = bare();
        Engine second = bare();
        List<String> ran = new ArrayList<>();

        try (Engine.ThreadBinding ignored = Engine.bind(first)) {
            MainThread.Execute(() -> ran.add("first"));
        }
        try (Engine.ThreadBinding ignored = Engine.bind(second)) {
            MainThread.Execute(() -> ran.add("second"));
            MainThread.Execute(() -> ran.add("second again"));
        }

        assertEquals(1, first.mainThread().pendingTasks());
        assertEquals(2, second.mainThread().pendingTasks());

        second.mainThread().processAll();
        assertEquals(List.of("second", "second again"), ran);
        assertEquals(1, first.mainThread().pendingTasks());

        first.mainThread().processAll();
        assertEquals(List.of("second", "second again", "first"), ran);
    }

    @Test
    void theConvenienceAimsAtTheEngineOfTheView() {
        Engine bound = bare();
        Engine ofView = bare();
        IView view = new IView() {
            @Override
            public Engine engine() { return ofView; }

            @Override
            public WindowContext context() { return null; }

            @Override
            public Camera2D camera2D() { return null; }

            @Override
            public Camera3D camera3D() { return null; }
        };

        try (Engine.ThreadBinding ignored = Engine.bind(bound);
             Views.Scope ignoredView = Views.enter(view)) {
            MainThread.Execute(() -> { });
        }

        assertEquals(0, bound.mainThread().pendingTasks());
        assertEquals(1, ofView.mainThread().pendingTasks());
    }

    @Test
    void withoutEngineTheConvenienceThrows() {
        assertNull(Engine.currentOrNull());
        IllegalStateException error = assertThrows(IllegalStateException.class, () -> MainThread.Execute(() -> { }));
        assertTrue(error.getMessage().contains("engine.mainThread()"), error.getMessage());
        assertThrows(IllegalStateException.class, () -> MainThread.Supply(() -> 1));
        assertThrows(IllegalStateException.class, () -> MainThread.EXECUTOR.execute(() -> { }));
    }

    @Test
    void supplyCompletesOnTheMainThread() throws Exception {
        Engine engine = bare();
        CompletableFuture<Thread> ranOn = engine.mainThread().supply(Thread::currentThread);
        CompletableFuture<Void> failing = engine.mainThread().run(() -> {
            throw new IllegalStateException("expected");
        });
        assertFalse(ranOn.isDone());

        engine.mainThread().processAll();
        assertSame(Thread.currentThread(), ranOn.get());
        ExecutionException error = assertThrows(ExecutionException.class, failing::get);
        assertInstanceOf(IllegalStateException.class, error.getCause());
    }

    @Test
    void aTaskPostedAfterTheLastPassNeverRunsAndIsCounted() {
        Engine engine = bare();
        MainThread main = engine.mainThread();
        AtomicBoolean ran = new AtomicBoolean();

        main.execute(() -> { });
        main.processAll();
        main.execute(() -> ran.set(true));
        // The last pass: what is still waiting is dropped
        main.close();
        main.execute(() -> ran.set(true));
        main.executor().execute(() -> ran.set(true));

        main.processAll();
        assertFalse(ran.get());
        assertEquals(0, main.pendingTasks());
        assertEquals(3, main.droppedTasks());
    }

    @Test
    void isMainThreadOnTheMainThreadAndAnotherThreadOfTheEngine() throws Exception {
        Engine engine = bare();
        // Before its setup, every thread passes: nothing to protect yet
        assertTrue(engine.mainThread().isCurrent());
        assertTrue(onOtherThread(() -> engine.mainThread().isCurrent()));

        engine.mainThread().setCurrent();
        try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
            assertTrue(MainThread.IsMainThread());
        }

        // Another thread bound to the same engine is not its main thread
        assertFalse(onOtherThread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                return MainThread.IsMainThread();
            }
        }));
        assertFalse(onOtherThread(() -> engine.mainThread().isCurrent()));
    }

    @Test
    void isMainThreadWithoutEngineDependsOnTheRunningEngines() throws Exception {
        assertNull(Engine.currentOrNull());
        assertEquals(0, EngineProcess.runningEngines());
        // No engine runs: code without engine (tools, tests) is free
        assertTrue(MainThread.IsMainThread());
        assertTrue(onOtherThread(MainThread::IsMainThread));

        EngineProcess.engineStarted();
        try {
            assertFalse(MainThread.IsMainThread());
            assertFalse(onOtherThread(MainThread::IsMainThread));
        } finally {
            EngineProcess.engineStopped();
        }
        assertTrue(MainThread.IsMainThread());
    }

    @Test
    void processStopsAtTheDeadlineAfterAtLeastOneTask() {
        MainThread main = bare().mainThread();
        AtomicReference<Integer> count = new AtomicReference<>(0);
        for (int i = 0; i < 5; ++i)
            main.execute(() -> count.set(count.get() + 1));

        // A deadline already passed: one task anyway
        main.process(System.nanoTime() - 1);
        assertEquals(1, count.get());
        assertEquals(4, main.pendingTasks());

        main.process(Long.MAX_VALUE);
        assertEquals(5, count.get());
    }

    @Test
    void aTaskAddedDuringThePassWaitsForTheNext() {
        MainThread main = bare().mainThread();
        List<String> ran = new ArrayList<>();
        main.execute(() -> {
            ran.add("first");
            main.execute(() -> ran.add("added"));
        });

        main.processAll();
        assertEquals(List.of("first"), ran);
        assertEquals(1, main.pendingTasks());

        main.processAll();
        assertEquals(List.of("first", "added"), ran);
    }

    @Test
    void aFailingTaskDoesNotStopThePass() {
        MainThread main = bare().mainThread();
        AtomicBoolean second = new AtomicBoolean();
        main.execute(() -> {
            throw new IllegalStateException("expected by the test");
        });
        main.execute(() -> second.set(true));

        String errors = OutputCapture.errorsOf(main::processAll);
        assertTrue(second.get());
        assertTrue(errors.contains("expected by the test"), errors);
    }
}
