package io.github.mightycode.mightylib.main;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// GLFW of the process without GLFW: a fake library records the calls
class GlfwProcessTest {
    private static final class FakeLibrary implements GlfwProcess.ILibrary {
        final List<String> calls = new ArrayList<>();
        boolean initSucceeds = true;

        @Override
        public void setErrorCallback() { calls.add("callback"); }

        @Override
        public void freeErrorCallback() { calls.add("free"); }

        @Override
        public boolean init() {
            // The platform hints are applied before each glfwInit
            calls.add("init");
            return initSucceeds;
        }

        @Override
        public void initialized() { calls.add("initialized"); }

        @Override
        public void terminate() { calls.add("terminate"); }
    }

    private final FakeLibrary library = new FakeLibrary();
    private final GlfwProcess glfw = new GlfwProcess(library);

    private static Engine engine() {
        return new Engine(new EngineConfig());
    }

    @Test
    void theFirstEngineInitializesAndTheLastOneTerminates() {
        Engine first = engine();
        Engine second = engine();

        assertTrue(glfw.acquire(first));
        assertTrue(glfw.acquire(second));
        // The callback is set once, before the only glfwInit
        assertEquals(List.of("callback", "init", "initialized"), library.calls);
        assertSame(Thread.currentThread(), glfw.thread());
        assertEquals(2, glfw.engines());

        glfw.release(first);
        assertEquals(3, library.calls.size());
        glfw.release(second);
        // Freed after the last glfwTerminate
        assertEquals(List.of("callback", "init", "initialized", "terminate", "free"), library.calls);
        assertNull(glfw.thread());
        assertEquals(0, glfw.engines());
    }

    @Test
    void anEngineAcquiresOnceAndAReleaseWithoutAcquireDoesNothing() {
        Engine first = engine();

        assertTrue(glfw.acquire(first));
        assertTrue(glfw.acquire(first));
        glfw.release(engine());
        assertEquals(1, glfw.engines());

        glfw.release(first);
        glfw.release(first);
        assertEquals(1, library.calls.stream().filter("terminate"::equals).count());
    }

    @Test
    void GLFWIsInitializedAgainAfterTheLastEngine() {
        Engine first = engine();
        glfw.acquire(first);
        glfw.release(first);
        glfw.acquire(engine());

        // Each glfwInit goes through the hints (libdecor at the first one of the process only: WindowPlatform)
        assertEquals(2, library.calls.stream().filter("init"::equals).count());
        assertEquals(2, library.calls.stream().filter("callback"::equals).count());
    }

    @Test
    void anotherThreadIsRefusedWhileGLFWRuns() throws InterruptedException {
        Engine first = engine();
        glfw.acquire(first);

        AtomicReference<Throwable> refused = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                glfw.acquire(engine());
            } catch (IllegalStateException e) {
                refused.set(e);
            }
        }, "other-thread");
        other.start();
        other.join();

        assertNotNull(refused.get());
        assertTrue(refused.get().getMessage().contains("other-thread"), refused.get().getMessage());
        assertTrue(refused.get().getMessage().contains(Thread.currentThread().getName()), refused.get().getMessage());
        assertEquals(1, glfw.engines());

        // Once GLFW is terminated, any thread may become the GLFW thread
        glfw.release(first);
        Thread next = new Thread(() -> assertTrue(glfw.acquire(engine())));
        next.start();
        next.join();
        assertEquals(1, glfw.engines());
        assertSame(next, glfw.thread());
    }

    @Test
    void aFailedInitCountsNothingAndFreesTheCallback() {
        library.initSucceeds = false;

        assertFalse(glfw.acquire(engine()));
        assertEquals(List.of("callback", "init", "free"), library.calls);
        assertEquals(0, glfw.engines());
        assertNull(glfw.thread());

        library.initSucceeds = true;
        assertTrue(glfw.acquire(engine()));
        assertEquals(1, glfw.engines());
    }

    @Test
    void theEventsAreReadForEveryEngineAndANestedReadingKeepsTheOuterOne() {
        assertFalse(glfw.isReadingEvents());
        List<Boolean> seen = new ArrayList<>();
        glfw.readEvents(() -> {
            // A refresh callback of any window of the process, whichever engine reads the events
            seen.add(glfw.isReadingEvents());
            glfw.readEvents(() -> seen.add(glfw.isReadingEvents()));
            seen.add(glfw.isReadingEvents());
        });
        assertEquals(List.of(true, true, true), seen);
        assertFalse(glfw.isReadingEvents());

        // Also when the reading throws
        assertThrows(IllegalStateException.class, () -> glfw.readEvents(() -> {
            throw new IllegalStateException("callback");
        }));
        assertFalse(glfw.isReadingEvents());
    }
}
