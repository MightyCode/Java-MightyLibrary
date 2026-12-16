package io.github.mightycode.mightylib.main;

// Gives tests access to the package-private parts of MainThread
public final class MainThreadTestAccess {
    private MainThreadTestAccess() {}

    // The test thread plays the main thread of the engine bound to it (BareEngineExtension): without it, every thread
    // would be considered as its main one
    public static void setCurrentAsMain() {
        Engine engine = Engine.currentOrNull();
        if (engine == null)
            throw new IllegalStateException("No engine bound to the test thread: extend the test with BareEngineExtension");
        engine.mainThread().setCurrent();
    }

    // Runs the code on a new thread bound to the engine of the test thread (like a worker of this engine), and waits
    // for its end: what it throws is given back (null when nothing)
    public static Throwable onOtherThreadOfTheEngine(Runnable code) throws InterruptedException {
        Engine engine = Engine.current();
        Throwable[] error = new Throwable[1];
        Thread other = new Thread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                code.run();
            } catch (Throwable e) {
                error[0] = e;
            }
        }, "MainThreadTestAccess-other");
        other.start();
        other.join();
        return error[0];
    }

    // Runs the code on a new thread bound to another engine, not started, whose main thread it plays, and waits for its
    // end: what it throws is given back (null when nothing)
    public static Throwable onOtherEngine(Runnable code) throws InterruptedException {
        Engine engine = new Engine(new EngineConfig());
        Throwable[] error = new Throwable[1];
        Thread other = new Thread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(engine)) {
                engine.mainThread().setCurrent();
                code.run();
            } catch (Throwable e) {
                error[0] = e;
            }
        }, "MainThreadTestAccess-other-engine");
        other.start();
        other.join();
        return error[0];
    }

    // Runs the tasks posted to the main thread of the engine bound to the test thread
    public static void processAll() {
        Engine.current().mainThread().processAll();
    }
}
