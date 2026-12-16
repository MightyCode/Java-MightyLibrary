package io.github.mightycode.mightylib.utils.internal;

import org.junit.jupiter.api.Test;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

// A value per thread read through the cached entry (thread, value) or the ThreadLocal
class ThreadValueTest {
    // Runs on a thread of its own: nothing set there before
    private static <T> T onNewThread(Supplier<T> code) throws InterruptedException {
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                result.set(code.get());
            } catch (Throwable e) {
                failure.set(e);
            }
        }, "thread-value-test");
        thread.start();
        thread.join(10_000);
        assertFalse(thread.isAlive());
        if (failure.get() != null)
            fail(failure.get());
        return result.get();
    }

    @Test
    void aNewThreadHasNoValue() throws InterruptedException {
        ThreadValue<String> value = new ThreadValue<>();
        value.set("main");

        assertNull(onNewThread(value::getOrNull));
        assertEquals("main", value.getOrNull());
        value.set(null);
        assertNull(value.getOrNull());
    }

    @Test
    void swapRestoresThePreviousValueNested() throws InterruptedException {
        ThreadValue<String> value = new ThreadValue<>();

        assertEquals("", onNewThread(() -> {
            String outer = value.swap("a");
            assertNull(outer);
            String inner = value.swap("b");
            assertEquals("a", inner);
            assertEquals("b", value.getOrNull());
            value.set(inner);
            assertEquals("a", value.getOrNull());
            value.set(outer);
            assertNull(value.getOrNull());
            return "";
        }));
    }

    // The cached entry belongs to the last thread that set the value: another thread reads its own through the
    // ThreadLocal, while both keep their value
    @Test
    void twoThreadsKeepTheirOwnValue() throws InterruptedException {
        ThreadValue<String> value = new ThreadValue<>();
        CountDownLatch firstSet = new CountDownLatch(1);
        CountDownLatch secondSet = new CountDownLatch(1);
        AtomicReference<String> seenByFirst = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Thread first = new Thread(() -> {
            try {
                value.set("first");
                firstSet.countDown();
                assertTrue(secondSet.await(10, TimeUnit.SECONDS));
                // The entry is now the one of the second thread
                seenByFirst.set(value.getOrNull());
            } catch (Throwable e) {
                failure.set(e);
            }
        }, "thread-value-first");
        first.start();

        String seenBySecond = onNewThread(() -> {
            try {
                assertTrue(firstSet.await(10, TimeUnit.SECONDS));
                // The entry is the one of the first thread: ignored
                assertNull(value.getOrNull());
                value.set("second");
                secondSet.countDown();
                return value.getOrNull();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        });
        first.join(10_000);

        assertNull(failure.get());
        assertEquals("second", seenBySecond);
        assertEquals("first", seenByFirst.get());
    }
}
