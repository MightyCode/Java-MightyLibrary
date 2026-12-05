package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.utils.GameTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// A test engine is driven and closed from the thread that started it: any other thread throws, naming both threads,
// and the engine stays usable from its own thread. Several engines on one thread: the last started rests, each call
// runs under its engine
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
        assertTrue(message.contains("SAME_THREAD"), message);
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
            assertNamesBothThreads(onOtherThread(() -> engine.run(() -> { })));
            assertNamesBothThreads(onOtherThread(() -> engine.supply(() -> 1)));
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
            // Another thread starts its own engine: the kept one stays open, never driven nor closed from there
            assertNull(onOtherThread(() -> {
                try (TestEngine other = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
                    other.step();
                }
            }));
            assertNamesBothThreads(onOtherThread(kept::step));
            assertFalse(kept.isClosed());
            assertTrue(kept.step().execute("kitgame:time").isSuccess());

            // The scene extension closes it from its own thread only, and keeps it otherwise
            MightySceneExtension.Kept store = new MightySceneExtension.Kept();
            store.engine = kept;
            assertNamesBothThreads(onOtherThread(() -> store.closeEngine(true)));
            assertSame(kept, store.engine);
            assertFalse(kept.isClosed());

            // On its own thread, the next engine leaves it open
            try (TestEngine next = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
                assertFalse(kept.isClosed());
                assertTrue(next.step().execute("kitgame:time").isSuccess());
            }
            assertFalse(kept.isClosed());
        } finally {
            kept.close();
        }
        assertNull(kept.takeSharedShutdownFailure());
    }

    // ---- Several engines on one thread ----

    // The time of the engine that runs the command (GameTime of the engine of the thread)
    private static String timeSeenBy(TestEngine engine) {
        return engine.execute("kitgame:time").getMessage();
    }

    @Test
    void theLastStartedRestsAndEachCallRunsUnderItsEngine(@TempDir Path game) {
        Engine before = Engine.currentOrNull();
        try (TestEngine a = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
            assertSame(a.engine(), Engine.current());
            try (TestEngine b = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
                // B rests: the code of the test runs under it
                assertSame(b.engine(), Engine.current());
                a.advance(10);
                b.advance(1);

                // A call of A runs under A (its time), then the thread rests on B again
                a.step();
                assertEquals(Double.toString(a.time()), timeSeenBy(a));
                assertSame(b.engine(), Engine.current());
                b.step();
                assertEquals(b.time(), GameTime.CurrentTime(), 1e-5);
                assertEquals(Double.toString(b.time()), timeSeenBy(b));
                assertNotEquals(a.time(), b.time());

                // run and supply: code of the test under A, nested calls under their engine
                assertSame(a.engine(), a.supply(Engine::current));
                a.run(() -> {
                    assertSame(a.engine(), Engine.current());
                    assertEquals(a.time(), GameTime.CurrentTime(), 1e-5);
                    assertSame(b.engine(), b.supply(Engine::current));
                    assertSame(a.engine(), Engine.current());
                });
                assertSame(b.engine(), b.supply(Engine::current));
                assertSame(b.engine(), Engine.current());

                // What the code throws comes as is, the thread given back
                IllegalArgumentException thrown = new IllegalArgumentException("from the test");
                assertSame(thrown, assertThrows(IllegalArgumentException.class, () -> a.run(() -> {
                    throw thrown;
                })));
                assertSame(b.engine(), Engine.current());
            }
            // B closed: A rests
            assertSame(a.engine(), Engine.current());
            assertEquals(Double.toString(a.time()), timeSeenBy(a));
        }
        assertSame(before, Engine.currentOrNull());
    }

    @Test
    void theEnginesCloseInAnyOrder(@TempDir Path game) {
        Engine before = Engine.currentOrNull();
        // The first one closed first: the resting one stays
        TestEngine a = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        TestEngine b = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        a.close();
        assertSame(b.engine(), Engine.current());
        assertTrue(b.step().execute("kitgame:time").isSuccess());
        assertThrows(IllegalStateException.class, a::step);
        b.close();
        assertSame(before, Engine.currentOrNull());

        // The last one closed first: the thread rests on the one before
        TestEngine c = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        TestEngine d = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
        d.close();
        assertSame(c.engine(), Engine.current());
        assertTrue(c.step().execute("kitgame:time").isSuccess());
        c.close();
        assertSame(before, Engine.currentOrNull());
    }

    // Started or closed inside a call of another engine: the resting engine changes once the call ends
    @Test
    void anEngineStartedOrClosedInsideACallRestsAfterIt(@TempDir Path game) {
        Engine before = Engine.currentOrNull();
        try (TestEngine a = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
             TestEngine b = MightyTest.headless(HeadlessTestEngineTest.config(game)).start()) {
            TestEngine[] started = new TestEngine[1];
            a.run(() -> {
                started[0] = MightyTest.headless(HeadlessTestEngineTest.config(game)).start();
                assertSame(a.engine(), Engine.current());
                assertTrue(started[0].step().execute("kitgame:time").isSuccess());
                assertSame(a.engine(), Engine.current());
            });
            TestEngine c = started[0];
            assertSame(c.engine(), Engine.current());

            a.run(c::close);
            assertSame(b.engine(), Engine.current());
        }
        assertSame(before, Engine.currentOrNull());
    }
}
