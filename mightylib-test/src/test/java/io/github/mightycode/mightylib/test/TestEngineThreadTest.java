package io.github.mightycode.mightylib.test;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// A test engine is driven and closed from the thread that started it: any other thread throws, naming both threads,
// and the engine stays usable from its own thread
class TestEngineThreadTest {
    private static final String OTHER_THREAD = "kit-other-thread";

    // The failure of the call on another thread, null if it passed
    private static Throwable onOtherThread(Executable call) throws InterruptedException {
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                call.execute();
            } catch (Throwable e) {
                thrown.set(e);
            }
        }, OTHER_THREAD);
        other.start();
        other.join();
        return thrown.get();
    }

    private static void assertNamesBothThreads(Throwable thrown) {
        assertInstanceOf(IllegalStateException.class, thrown);
        String message = thrown.getMessage();
        assertTrue(message.contains("\"" + Thread.currentThread().getName() + "\""), message);
        assertTrue(message.contains("\"" + OTHER_THREAD + "\""), message);
        assertTrue(message.contains("forkCount"), message);
        assertTrue(message.contains("assertTimeoutPreemptively"), message);
    }

    @Test
    void anotherThreadCanNeitherDriveNorCloseTheEngine(@TempDir Path game) throws InterruptedException {
        TestEngine engine = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        try {
            assertNamesBothThreads(onOtherThread(engine::step));
            assertNamesBothThreads(onOtherThread(() -> engine.execute("kitgame:time")));
            assertNamesBothThreads(onOtherThread(() -> engine.frames(1)));
            assertNamesBothThreads(onOtherThread(() -> engine.advance(1)));
            assertNamesBothThreads(onOtherThread(engine::loadUntilDone));
            assertNamesBothThreads(onOtherThread(engine::resources));
            assertNamesBothThreads(onOtherThread(engine::engine));
            assertNamesBothThreads(onOtherThread(engine::close));
            assertFalse(engine.isClosed());

            // Still usable from its own thread
            assertTrue(engine.step(2).execute("kitgame:time").isSuccess());
        } finally {
            // No problem, nothing left: a new engine starts
            engine.close();
        }
        // Closed: a second close does nothing, from any thread
        assertNull(onOtherThread(engine::close));
        try (TestEngine next = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
            assertTrue(next.step().execute("kitgame:time").isSuccess());
        }
    }

    @Test
    void aKeptEngineIsNotTakenOverByAnotherThread(@TempDir Path game) throws InterruptedException {
        TestEngine kept = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        kept.markShared();
        try {
            // The next engine would close it: refused on another thread, the kept engine stays open
            assertNamesBothThreads(onOtherThread(() -> MightyTest.headless(HeadlessTestEngineTest.config(game))
                    .start()));
            assertFalse(kept.isClosed());
            assertTrue(kept.step().execute("kitgame:time").isSuccess());

            // The scene extension closes it from its own thread only, and keeps it otherwise
            MightySceneExtension.Kept store = new MightySceneExtension.Kept();
            store.engine = kept;
            assertNamesBothThreads(onOtherThread(() -> store.closeEngine(true)));
            assertSame(kept, store.engine);
            assertFalse(kept.isClosed());
        } finally {
            kept.close();
        }
        assertNull(kept.takeSharedShutdownFailure());

        // On its own thread, the next engine closes a kept one
        TestEngine again = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        again.markShared();
        try (TestEngine next = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
            assertTrue(again.isClosed());
            assertTrue(next.step().execute("kitgame:time").isSuccess());
        }
    }
}
