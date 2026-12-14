package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.Allocations;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// SDL of the process for the gamepads: started by the first engine, quit after the last, its events given to each
// engine with its engine activated; without SDL
class SdlProcessTest {
    private static final class FakeLibrary implements SdlProcess.ILibrary {
        boolean fails;
        int inits;
        int quits;
        int pumps;
        // The dispatcher of the last pump
        MainAccess.ISdlGamepadListener dispatcher;
        // Events given at the next pump
        final List<java.util.function.Consumer<MainAccess.ISdlGamepadListener>> queued = new ArrayList<>();

        @Override
        public boolean init() {
            ++inits;
            return !fails;
        }

        @Override
        public void quit() {
            ++quits;
        }

        @Override
        public void pump(MainAccess.ISdlGamepadListener dispatcher) {
            ++pumps;
            this.dispatcher = dispatcher;
            for (java.util.function.Consumer<MainAccess.ISdlGamepadListener> event : queued)
                event.accept(dispatcher);
            queued.clear();
        }
    }

    // Writes what it is told, with the engine bound at that time
    private static class Recorder implements MainAccess.ISdlGamepadListener {
        final String name;
        final Engine engine;
        final List<String> told;

        Recorder(String name, Engine engine, List<String> told) {
            this.name = name;
            this.engine = engine;
            this.told = told;
        }

        private void add(String event) {
            assertSame(engine, Engine.currentOrNull());
            told.add(name + " " + event);
        }

        @Override public void gamepadAdded(int instanceId) { add("gamepad " + instanceId); }
        @Override public void joystickAdded(int instanceId) { add("joystick " + instanceId); }
        @Override public void removed(int instanceId) { add("removed " + instanceId); }
        // Without activation: only stored
        @Override public void sensor(int instanceId, int sensor, long timestampNs, float x, float y, float z) {
            told.add(name + " sensor " + instanceId + " " + sensor + " " + timestampNs + " " + x);
        }
    }

    private final FakeLibrary library = new FakeLibrary();
    private final SdlProcess process = new SdlProcess(library);

    @Test
    void eachEngineIsGivenTheEventsWithItsEngineActivated() {
        Engine first = new Engine(new EngineConfig());
        Engine second = new Engine(new EngineConfig());
        List<String> told = new ArrayList<>();
        assertNotNull(process.subscribe(first, new Recorder("first", first, told)));
        assertNotNull(process.subscribe(second, new Recorder("second", second, told)));
        // One SDL for the process
        assertEquals(1, library.inits);

        library.queued.add(listener -> listener.gamepadAdded(3));
        library.queued.add(listener -> listener.sensor(3, 2, 1000L, 0.5f, 0, 0));
        // Any engine reading its gamepads reads the events of every one
        process.pump();
        assertEquals(List.of("first gamepad 3", "second gamepad 3", "first sensor 3 2 1000 0.5",
                "second sensor 3 2 1000 0.5"), told);
        assertNull(Engine.currentOrNull());
    }

    @Test
    void aListenerThatThrowsDoesNotStopTheOthers() {
        List<String> told = new ArrayList<>();
        process.subscribe(null, new Recorder("first", null, told) {
            @Override public void removed(int instanceId) { throw new IllegalStateException("broken"); }
        });
        process.subscribe(null, new Recorder("second", null, told));

        library.queued.add(listener -> listener.removed(1));
        process.pump();
        assertEquals(List.of("second removed 1"), told);
    }

    @Test
    void aSensorSampleAllocatesNothing() {
        float[] sum = new float[1];
        MainAccess.ISdlGamepadListener storing = new Recorder("storing", null, new ArrayList<>()) {
            @Override public void sensor(int instanceId, int sensor, long timestampNs, float x, float y, float z) {
                sum[0] += x;
            }
        };
        process.subscribe(new Engine(new EngineConfig()), storing);
        process.subscribe(null, storing);
        process.pump();
        MainAccess.ISdlGamepadListener dispatcher = library.dispatcher;

        // Hundreds of samples per second, given to every listener
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                dispatcher.sensor(1, 2, i, 0.5f, 0, 0);
        }, 4000);
        assertTrue(sum[0] > 0);
    }

    @Test
    void quitAfterTheLastEngine() {
        Runnable first = process.subscribe(null, new Recorder("first", null, new ArrayList<>()));
        Runnable second = process.subscribe(null, new Recorder("second", null, new ArrayList<>()));

        first.run();
        first.run();
        assertEquals(0, library.quits);
        second.run();
        assertEquals(1, library.quits);
        assertEquals(0, process.listeners());
        assertNull(process.thread());

        // Nothing read while SDL is not started
        process.pump();
        assertEquals(0, library.pumps);

        // Started again for the next one
        process.subscribe(null, new Recorder("third", null, new ArrayList<>()));
        assertEquals(2, library.inits);
    }

    @Test
    void anSdlThatCannotStartCountsNothing() {
        library.fails = true;
        assertNull(process.subscribe(null, new Recorder("first", null, new ArrayList<>())));
        assertEquals(0, process.listeners());
        assertNull(process.thread());

        library.fails = false;
        assertNotNull(process.subscribe(null, new Recorder("second", null, new ArrayList<>())));
        assertEquals(2, library.inits);
    }

    @Test
    void anotherThreadIsRefused() throws InterruptedException {
        process.subscribe(null, new Recorder("first", null, new ArrayList<>()));
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                // Not read from another thread
                process.pump();
                process.subscribe(null, new Recorder("second", null, new ArrayList<>()));
            } catch (Throwable e) {
                thrown.set(e);
            }
        }, "sdl-other");
        other.start();
        other.join();

        assertInstanceOf(IllegalStateException.class, thrown.get());
        assertEquals(0, library.pumps);
        assertEquals(1, process.listeners());
    }
}
