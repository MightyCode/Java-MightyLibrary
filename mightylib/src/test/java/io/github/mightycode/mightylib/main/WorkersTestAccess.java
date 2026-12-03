package io.github.mightycode.mightylib.main;

// Gives tests access to the package-private parts of Workers
public final class WorkersTestAccess {
    private WorkersTestAccess() {}

    // The default quota is (cores - 2): tests that count on parallel tasks of the engine bound to the test thread
    // (BareEngineExtension) must not depend on the machine
    public static void ensureThreads(int count) {
        Workers workers = Engine.current().workers();
        if (workers.quota() < count)
            workers.start(count);
    }

    // A test that created the pool without a running engine stops it: each test class starts without pool
    public static void stop() {
        EngineProcess.stopPoolWithoutEngine();
    }
}
