package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

// The loop of a thread on fake engines, with a manual clock: no GLFW, no engine
class EngineLoopTest {
    private static final long MS = 1_000_000L;

    private final AtomicLong clock = new AtomicLong(1_000 * MS);
    private final List<Long> sleeps = new ArrayList<>();
    // Each reading of the clock lasts 0.1 ms, the sleep moves it: the loop wakes up when it asked
    private final EngineLoop loop = new EngineLoop(() -> clock.addAndGet(MS / 10), milliseconds -> {
        sleeps.add(milliseconds);
        clock.addAndGet(milliseconds * MS);
    });
    // What every entry did, in order
    private final List<String> events = new ArrayList<>();

    private class FakeEntry implements EngineLoop.ILoopEntry {
        final String name;
        final double tickTime;
        final double frameTime;
        int ticks;
        int frames;
        int setupStatus = ListError.NO_ERROR;
        // Stops itself after this many ticks
        int stopAfterTicks = Integer.MAX_VALUE;
        int exitStatus = ListError.NO_ERROR;
        RuntimeException tickFailure;
        Runnable onTick;
        boolean shutDown;

        FakeEntry(String name, int tps, int fps) {
            this.name = name;
            tickTime = EngineLoop.NANO_IN_SECOND / tps;
            frameTime = EngineLoop.NANO_IN_SECOND / fps;
        }

        @Override
        public int setup() {
            events.add(name + " setup");
            return setupStatus;
        }

        @Override
        public double tickTime() { return tickTime; }

        @Override
        public double frameTime() { return frameTime; }

        @Override
        public boolean isStopped() { return ticks >= stopAfterTicks; }

        @Override
        public int exitStatus() { return exitStatus; }

        @Override
        public long tick() {
            if (tickFailure != null)
                throw tickFailure;
            ++ticks;
            events.add(name + " tick");
            if (onTick != null) {
                Runnable action = onTick;
                onTick = null;
                action.run();
            }
            return 0;
        }

        @Override
        public long frame(long deadline) {
            ++frames;
            return 0;
        }

        @Override
        public void secondEnded(int frames, int ticks, long frameNanos, long tickNanos) {}

        @Override
        public int shutdown(int status) {
            shutDown = true;
            events.add(name + " shutdown " + status);
            return status;
        }

        @Override
        public String name() { return name; }
    }

    // Turns until the clock moved by this much
    private void runFor(long nanoseconds) {
        long end = clock.get() + nanoseconds;
        while (clock.get() < end)
            loop.turn();
    }

    @Test
    void eachEntryRunsAtItsOwnRate() {
        FakeEntry fast = new FakeEntry("fast", 60, 120);
        FakeEntry slow = new FakeEntry("slow", 10, 30);
        loop.launch(fast);
        loop.launch(slow);

        runFor(1_000 * MS);

        assertEquals(60, fast.ticks, 2);
        assertEquals(10, slow.ticks, 1);
        assertEquals(120, fast.frames, 4);
        assertEquals(30, slow.frames, 2);
    }

    @Test
    void theSleepIsTheNearestStepOfAllTheEntries() {
        // Steps every 100 ms and every 10 ms: the loop sleeps 0.7 of 10 ms, never of 100 ms
        loop.launch(new FakeEntry("slow", 10, 10));
        loop.launch(new FakeEntry("fast", 100, 100));

        runFor(200 * MS);

        assertFalse(sleeps.isEmpty());
        assertTrue(sleeps.stream().allMatch(sleep -> sleep <= 7), sleeps.toString());
    }

    @Test
    void anEntryLaunchedDuringAStepIsSetUpAtTheNextTurn() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 60, 60);
        FakeEntry third = new FakeEntry("third", 60, 60);
        // Launched from the tick of the first one, then from the tick of the third one before the second one ran
        first.onTick = () -> {
            loop.launch(second);
            events.add("launched");
        };
        loop.launch(first);
        loop.launch(third);
        loop.turn();
        assertEquals(List.of("first setup", "third setup"), events);

        events.clear();
        clock.addAndGet(20 * MS);
        loop.turn();
        // The tick of the first then the one of the third: the second is not set up in the middle of the turn
        assertEquals(List.of("first tick", "launched", "third tick"), events);

        events.clear();
        loop.turn();
        assertEquals("second setup", events.get(0));
    }

    @Test
    void anExceptionStopsItsEntryOnly() {
        FakeEntry broken = new FakeEntry("broken", 60, 60);
        broken.tickFailure = new IllegalStateException("broken tick");
        FakeEntry other = new FakeEntry("other", 60, 60);
        CompletableFuture<Integer> brokenExit = loop.launch(broken);
        CompletableFuture<Integer> otherExit = loop.launch(other);

        List<LogEntry> errors = new ArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level() == ELogLevel.ERROR)
                errors.add(entry);
        };
        Logger.AddListener(listener);
        try {
            runFor(100 * MS);
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(ListError.UNCAUGHT_EXCEPTION, (int) brokenExit.getNow(-1));
        assertTrue(broken.shutDown);
        assertEquals(1, errors.size());
        assertTrue(errors.get(0).message().contains("broken"), errors.get(0).message());
        assertEquals("broken tick", errors.get(0).error().getMessage());
        // The other one goes on
        assertFalse(otherExit.isDone());
        assertTrue(other.ticks > 3);
        assertEquals(1, loop.engines());
    }

    @Test
    void aFailedSetupCompletesItsFutureWithItsError() {
        FakeEntry failing = new FakeEntry("failing", 60, 60);
        failing.setupStatus = ListError.WINDOW_CREATION_FAIL;
        CompletableFuture<Integer> exit = loop.launch(failing);

        loop.run();

        assertEquals(ListError.WINDOW_CREATION_FAIL, (int) exit.getNow(-1));
        assertEquals(List.of("failing setup", "failing shutdown " + ListError.WINDOW_CREATION_FAIL), events);
    }

    @Test
    void theLoopEndsWithItsLastEntryAndEachFutureHasItsStatus() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        first.stopAfterTicks = 3;
        first.exitStatus = 42;
        FakeEntry second = new FakeEntry("second", 60, 60);
        second.stopAfterTicks = 10;
        CompletableFuture<Integer> firstExit = loop.launch(first);
        CompletableFuture<Integer> secondExit = loop.launch(second);

        loop.run();

        assertEquals(42, (int) firstExit.getNow(-1));
        assertEquals(ListError.NO_ERROR, (int) secondExit.getNow(-1));
        assertEquals(0, loop.engines());
        assertNull(EngineLoop.currentOrNull());
        // The first stopped, the second went on alone
        assertTrue(events.indexOf("first shutdown 42") < events.lastIndexOf("second tick"));
    }

    @Test
    void aLaunchFromAnotherThreadAndANestedRunAreRefused() throws InterruptedException {
        AtomicReference<Throwable> refused = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                loop.launch(new FakeEntry("other", 60, 60));
            } catch (IllegalStateException e) {
                refused.set(e);
            }
        });
        other.start();
        other.join();
        assertNotNull(refused.get());

        FakeEntry entry = new FakeEntry("nested", 60, 60);
        entry.stopAfterTicks = 1;
        AtomicReference<Throwable> nested = new AtomicReference<>();
        entry.onTick = () -> nested.set(assertThrows(IllegalStateException.class,
                () -> new EngineLoop(clock::get, milliseconds -> {}).run()));
        loop.launch(entry);
        loop.run();
        assertTrue(nested.get().getMessage().contains("MainLoop.launch"), nested.get().getMessage());
    }

    @Test
    void mainLoopLaunchIsRefusedWithoutLoop() {
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> MainLoop.launch(new EngineConfig()));
        assertTrue(e.getMessage().contains("MainLoop.run"), e.getMessage());
    }
}
