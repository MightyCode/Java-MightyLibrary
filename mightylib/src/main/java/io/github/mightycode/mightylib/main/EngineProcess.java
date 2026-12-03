package io.github.mightycode.mightylib.main;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * What the engines of the process share: how many run (from the start of their setup to the end of their shutdown).
 * The only static state of the threads of the engine.
 */
final class EngineProcess {
    private static final AtomicInteger RUNNING_ENGINES = new AtomicInteger();

    private EngineProcess() {}

    // At the start of the setup of an engine
    static void engineStarted() {
        RUNNING_ENGINES.incrementAndGet();
    }

    // At the end of the shutdown of an engine that started
    static void engineStopped() {
        RUNNING_ENGINES.decrementAndGet();
    }

    static int runningEngines() {
        return RUNNING_ENGINES.get();
    }
}
