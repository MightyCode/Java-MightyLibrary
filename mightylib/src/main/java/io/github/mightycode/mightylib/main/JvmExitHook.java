package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/*
 * Stops a loop properly when the JVM exits under it: Ctrl+C, SIGTERM, a console closed, System.exit called by another
 * thread. The JVM ends as soon as its shutdown hooks return, whatever its threads do: without this one, the writes of
 * the player still waiting would be lost, and the engines never freed. The hook asks the loop to stop and waits for its
 * end, for a bounded time.
 * When the thread of the loop cannot stop it (it called System.exit itself, or it is blocked), the hook only waits for
 * the writes already asked. Installed by MainLoop.run for the time of the loop: a loop that ended has no hook.
 */
final class JvmExitHook implements AutoCloseable {
    // A loop looks at the request at each step: past this time without an answer, its thread is blocked
    static final long ANSWER_MILLISECONDS = 5_000;
    // The time to free the engines, once the loop answered: above the wait for the writes of the player in
    // Engine.shutdown (30 s), which names the files not written
    static final long STOP_MILLISECONDS = 40_000;
    // The writes awaited without the loop
    static final long WRITES_MILLISECONDS = 30_000;
    // Between two looks at the state of the loop; its end is seen at once
    private static final long LOOK_MILLISECONDS = 20;

    private final EngineLoop loop;
    private final long answerMilliseconds;
    private final long stopMilliseconds;
    private final CountDownLatch ended = new CountDownLatch(1);
    // Null when the JVM already exits (nothing to remove), or when a test calls stopLoop itself
    private Thread hook;

    JvmExitHook(EngineLoop loop, long answerMilliseconds, long stopMilliseconds) {
        this.loop = loop;
        this.answerMilliseconds = answerMilliseconds;
        this.stopMilliseconds = stopMilliseconds;
    }

    // Closed once the loop ended, on any path
    static JvmExitHook Install(EngineLoop loop) {
        JvmExitHook exitHook = new JvmExitHook(loop, ANSWER_MILLISECONDS, STOP_MILLISECONDS);
        Thread hook = new Thread(exitHook::stopLoop, "mightylib-jvm-exit");
        try {
            Runtime.getRuntime().addShutdownHook(hook);
            exitHook.hook = hook;
        } catch (IllegalStateException e) {
            // The JVM already exits: the loop stops before its first setup
            loop.requestStop();
        }
        return exitHook;
    }

    // The loop ended: releases the hook if it waits, else removes it
    @Override
    public void close() {
        ended.countDown();
        if (hook == null)
            return;

        try {
            Runtime.getRuntime().removeShutdownHook(hook);
        } catch (IllegalStateException ignored) {
            // The JVM exits: the hook runs, and ends by itself
        }
    }

    // The hook: returns once the loop ended, or cannot end
    void stopLoop() {
        loop.requestStop();
        long start = System.nanoTime();
        try {
            while (!ended.await(LOOK_MILLISECONDS, TimeUnit.MILLISECONDS)) {
                if (IsExitingTheJvm(loop.thread())) {
                    awaitWrites("System.exit was called on the thread of the engine, which cannot be stopped properly:"
                            + " a game exits by its scene manager (exit)");
                    return;
                }

                long waited = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
                if (waited >= (loop.isStopping() ? stopMilliseconds : answerMilliseconds)) {
                    awaitWrites("The JVM exits and the thread of the engine is still busy after " + waited
                            + " ms: the engine is not stopped properly");
                    return;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // Runtime.exit never returns: its thread waits there for the hooks, so for this one. Read from its stack, the only
    // trace of it
    private static boolean IsExitingTheJvm(Thread thread) {
        for (StackTraceElement frame : thread.getStackTrace()) {
            if ("java.lang.Runtime".equals(frame.getClassName()) && "exit".equals(frame.getMethodName()))
                return true;
        }
        return false;
    }

    // The writes already asked to the engines of the process. The message comes after them: an ERROR sends to the disk
    // the log file, which nothing closes here
    private static void awaitWrites(String reason) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(WRITES_MILLISECONDS);
        List<String> missing = new ArrayList<>();
        for (Engine engine : EngineProcess.runningEnginesArray())
            missing.addAll(engine.awaitPlayerData(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS));

        Logger.Error(Logger.CATEGORY_ENGINE, reason + (missing.isEmpty() ? "; the files of the player are written"
                : "; files of the player not written: " + String.join(", ", missing)));
    }
}
