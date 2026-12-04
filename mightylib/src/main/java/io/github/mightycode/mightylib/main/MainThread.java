package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * The main thread of an engine ({@link Engine#mainThread()}): the thread that owns its OpenGL context. Other threads
 * come back to it only through its queue, emptied by the engine at each frame within the time left in the frame.
 * The static methods (Execute, Run, Supply, IsMainThread, EXECUTOR) aim at the engine of the caller: the one of the
 * current view, otherwise the engine of the thread.
 */
public final class MainThread {
    // The thread of the engine, set by its setup; null before: every thread passes the checks, nothing to protect yet
    private volatile Thread thread;
    private final ConcurrentLinkedQueue<Runnable> tasks = new ConcurrentLinkedQueue<>();
    private final Executor executor = this::execute;
    // Set after the last pass of the engine: a task posted then never runs, it is counted
    private volatile boolean closed;
    private final AtomicInteger dropped = new AtomicInteger();

    /**
     * Runs a task on the main thread of the engine of the caller, at a next frame. Executes on the thread that
     * completes the future: when that thread may have no engine (a thread of the game), prefer
     * {@code engine.mainThread().executor()}.
     * To continue a future on the main thread: {@code future.thenAcceptAsync(action, MainThread.EXECUTOR)}.
     */
    public static final Executor EXECUTOR = task -> ofCaller().execute(task);

    MainThread() {}

    // The thread of the engine, null before its setup
    Thread thread() {
        return thread;
    }

    // Called by the setup of the engine, from the thread that creates its GL context
    void setCurrent() {
        thread = Thread.currentThread();
    }

    /** True on the main thread of this engine, and on any thread before its setup (nothing to protect yet). */
    public boolean isCurrent() {
        Thread main = thread;
        return main == null || main == Thread.currentThread();
    }

    /**
     * Runs the task at a next frame, on this main thread (also when called from it). The task runs with the view that
     * was current when it was posted (none from a worker thread). Posted after the last pass of the engine (its
     * shutdown): never run.
     */
    public void execute(Runnable task) {
        IView view = Views.currentOrNull();
        Runnable queued = view == null ? task : () -> {
            try (Views.Scope ignored = Views.enter(view)) {
                task.run();
            }
        };

        tasks.add(queued);
        // Closed between the check and the add: the closing pass may have missed it, it is taken back here.
        // Removed by one side only, counted once
        if (closed && tasks.remove(queued))
            dropped.incrementAndGet();
    }

    /** Runs the task on this main thread at a next frame; the future completes there (exceptionally if it throws). */
    public CompletableFuture<Void> run(Runnable task) {
        return supply(() -> {
            task.run();
            return null;
        });
    }

    /** Computes the value on this main thread at a next frame; the future completes there. */
    public <T> CompletableFuture<T> supply(Supplier<T> task) {
        CompletableFuture<T> future = new CompletableFuture<>();
        execute(() -> {
            try {
                future.complete(task.get());
            } catch (Throwable e) {
                future.completeExceptionally(e);
            }
        });

        return future;
    }

    /** Runs the tasks given to it on this main thread ({@link #execute}), from any thread. */
    public Executor executor() {
        return executor;
    }

    /** The tasks waiting for the next frame. */
    public int pendingTasks() {
        return tasks.size();
    }

    /**
     * Run the waiting tasks until the deadline (System.nanoTime), at least one.
     * Tasks added while processing wait for the next call, so a task that queues itself again can't loop forever.
     */
    void process(long deadlineNanos) {
        int count = tasks.size();
        for (int i = 0; i < count; ++i) {
            if (i > 0 && System.nanoTime() >= deadlineNanos)
                return;

            Runnable task = tasks.poll();
            if (task == null)
                return;

            try {
                task.run();
            } catch (Throwable e) {
                Logger.LogException("Main thread task failed", e);
            }
        }
    }

    // Run everything still waiting, at the exit
    void processAll() {
        process(Long.MAX_VALUE);
    }

    // After the last pass of the engine: what is still waiting, and what comes later, is dropped and counted
    void close() {
        closed = true;
        while (tasks.poll() != null)
            dropped.incrementAndGet();
    }

    // The tasks posted after the last pass, never run
    int droppedTasks() {
        return dropped.get();
    }

    // ---- Main thread of the caller ----

    // The engine of the current view, otherwise the one of the thread; null without engine
    static Engine engineOfCaller() {
        IView view = Views.currentOrNull();
        if (view != null) {
            Engine engine = view.engine();
            if (engine != null)
                return engine;
        }
        return Engine.currentOrNull();
    }

    private static MainThread ofCaller() {
        Engine engine = engineOfCaller();
        if (engine == null)
            throw new IllegalStateException("No engine on this thread (" + Thread.currentThread().getName()
                    + "): use engine.mainThread()");
        return engine.mainThread();
    }

    /**
     * Runs the task on the main thread of the engine of the caller, at a next frame (see {@link #execute}).
     * @throws IllegalStateException on a thread without engine (a thread of the game): use engine.mainThread()
     */
    public static void Execute(Runnable task) {
        ofCaller().execute(task);
    }

    /** {@link #run} on the main thread of the engine of the caller (see {@link #Execute}). */
    public static CompletableFuture<Void> Run(Runnable task) {
        return ofCaller().run(task);
    }

    /** {@link #supply} on the main thread of the engine of the caller (see {@link #Execute}). */
    public static <T> CompletableFuture<T> Supply(Supplier<T> task) {
        return ofCaller().supply(task);
    }

    /**
     * On a thread with an engine: whether it is the main thread of this engine. On a thread without engine: true only
     * when no engine runs in the process (code without engine: tools, tests).
     */
    public static boolean IsMainThread() {
        Engine engine = engineOfCaller();
        if (engine != null)
            return engine.mainThread().isCurrent();
        return EngineProcess.runningEngines() == 0;
    }
}
