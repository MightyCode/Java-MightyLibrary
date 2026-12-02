package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// The engine of the thread: bound by a scope (the setup of an engine to its shutdown), none on another thread
class EngineCurrentTest {
    // Not started: binding a thread needs no setup
    private static Engine engine() {
        return new Engine(new EngineConfig());
    }

    // Runs on a thread of its own: no previous test can have left an engine there
    private static <T> T onNewThread(Supplier<T> code) throws InterruptedException {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                result.set(code.get());
            } catch (Throwable e) {
                failure.set(e);
            }
        }, "engine-current-test");
        thread.start();
        thread.join(10_000);
        assertFalse(thread.isAlive());
        if (failure.get() != null)
            fail(failure.get());
        return result.get();
    }

    @Test
    void aNewThreadHasNoEngine() throws InterruptedException {
        IllegalStateException e = onNewThread(() -> {
            assertNull(Engine.currentOrNull());
            return assertThrows(IllegalStateException.class, Engine::current);
        });

        assertTrue(e.getMessage().contains("No engine on this thread (engine-current-test)"), e.getMessage());
        assertTrue(e.getMessage().contains("given the engine explicitly"), e.getMessage());
    }

    @Test
    void theEngineIsBoundInsideTheScopeOnly() throws InterruptedException {
        Engine bound = engine();

        assertNull(onNewThread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(bound)) {
                assertSame(bound, Engine.current());
                assertSame(bound, Engine.currentOrNull());
            }
            return Engine.currentOrNull();
        }));
    }

    @Test
    void nestedScopesRestoreTheOuterEngine() throws InterruptedException {
        Engine outer = engine();
        Engine inner = engine();

        assertNull(onNewThread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(outer)) {
                try (Engine.ThreadBinding ignoredInner = Engine.bind(inner)) {
                    assertSame(inner, Engine.current());
                }
                assertSame(outer, Engine.current());
            }
            return Engine.currentOrNull();
        }));
    }

    @Test
    void theScopeIsRestoredWhenTheCodeThrows() throws InterruptedException {
        Engine bound = engine();

        assertNull(onNewThread(() -> {
            assertThrows(IllegalStateException.class, () -> {
                try (Engine.ThreadBinding ignored = Engine.bind(bound)) {
                    throw new IllegalStateException("boom");
                }
            });
            return Engine.currentOrNull();
        }));
    }

    // The first thread reads after the second one bound its engine: through the ThreadLocal, not the entry of the
    // last binding; the second one reads its own entry
    @Test
    void twoThreadsKeepTheirOwnEngine() throws InterruptedException {
        Engine first = engine();
        Engine second = engine();
        CountDownLatch firstBound = new CountDownLatch(1);
        CountDownLatch secondBound = new CountDownLatch(1);
        AtomicReference<Engine> seenByFirst = new AtomicReference<>();
        AtomicReference<Engine> seenBySecond = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread a = new Thread(() -> {
            try (Engine.ThreadBinding ignored = Engine.bind(first)) {
                firstBound.countDown();
                assertTrue(secondBound.await(10, TimeUnit.SECONDS));
                seenByFirst.set(Engine.current());
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        Thread b = new Thread(() -> {
            try {
                assertTrue(firstBound.await(10, TimeUnit.SECONDS));
                try (Engine.ThreadBinding ignored = Engine.bind(second)) {
                    seenBySecond.set(Engine.current());
                    secondBound.countDown();
                }
            } catch (Throwable e) {
                failure.set(e);
            }
        });
        a.start();
        b.start();
        a.join(10_000);
        b.join(10_000);

        if (failure.get() != null)
            fail(failure.get());
        assertSame(first, seenByFirst.get());
        assertSame(second, seenBySecond.get());
    }
}
