package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.Allocations;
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
    // The sleep with this number (from 1) throws InterruptedException, as an interruption of the thread would; 0: none
    private int interruptedSleep;
    // Each reading of the clock lasts 0.1 ms, the sleep moves it: the loop wakes up when it asked
    private final EngineLoop loop = new EngineLoop(() -> clock.addAndGet(MS / 10), milliseconds -> {
        sleeps.add(milliseconds);
        if (sleeps.size() == interruptedSleep)
            throw new InterruptedException("sleep");
        clock.addAndGet(milliseconds * MS);
    });
    // What every entry did, in order
    private final List<String> events = new ArrayList<>();

    private class FakeEntry implements EngineLoop.ILoopEntry {
        final String name;
        final double tickTime;
        double frameTime;
        int ticks;
        int frames;
        int setupStatus = ListError.NO_ERROR;
        // Stops itself after this many ticks
        int stopAfterTicks = Integer.MAX_VALUE;
        int exitStatus = ListError.NO_ERROR;
        RuntimeException tickFailure;
        Runnable onTick;
        Runnable onShutdown;
        Runnable onSetup;
        boolean shutDown;
        // The flag of the thread during the shutdown
        boolean interruptedInShutdown;
        // "status exception" of each failure received
        final List<String> failures = new ArrayList<>();

        FakeEntry(String name, int tps, int fps) {
            this.name = name;
            tickTime = EngineLoop.NANO_IN_SECOND / tps;
            frameTime = EngineLoop.NANO_IN_SECOND / fps;
        }

        @Override
        public int setup() {
            events.add(name + " setup");
            if (onSetup != null)
                onSetup.run();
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
        public void failed(int status, Throwable error) {
            assertFalse(shutDown);
            failures.add(status + " " + (error == null ? "" : error.getMessage()));
        }

        @Override
        public int shutdown(int status) {
            shutDown = true;
            interruptedInShutdown = Thread.currentThread().isInterrupted();
            events.add(name + " shutdown " + status);
            if (onShutdown != null)
                onShutdown.run();
            return status;
        }

        @Override
        public String name() { return name; }
    }

    // Runs the loop, returns the flag of the thread after it, cleared: it never leaks to the next test of the thread
    private boolean runAndClearTheFlag() {
        boolean interrupted;
        try {
            loop.run();
        } finally {
            interrupted = Thread.interrupted();
        }
        return interrupted;
    }

    // The entries of the log received while the action runs
    private static List<LogEntry> logOf(Runnable action) {
        List<LogEntry> entries = new ArrayList<>();
        ILogListener listener = entries::add;
        Logger.AddListener(listener);
        try {
            action.run();
        } finally {
            Logger.RemoveListener(listener);
        }
        return entries;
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

    // The frame time is read at each turn: a rate that changes (the screen of the window) is followed at once
    @Test
    void aFrameTimeThatChangesIsFollowed() {
        FakeEntry entry = new FakeEntry("screen", 60, 60);
        loop.launch(entry);
        runFor(1_000 * MS);
        assertEquals(60, entry.frames, 2);

        entry.frameTime = EngineLoop.NANO_IN_SECOND / 144;
        int before = entry.frames;
        runFor(1_000 * MS);
        assertEquals(144, entry.frames - before, 4);
    }

    // SCREEN_RATE: the refresh rate of the screen, the ticks per second when it is unknown
    @Test
    void theFramesFollowTheScreenWhenAsked() {
        assertEquals(EngineLoop.NANO_IN_SECOND / 75, MainLoop.FrameNanos(75, 144, 60), 1e-6);
        assertEquals(EngineLoop.NANO_IN_SECOND / 144, MainLoop.FrameNanos(EngineConfig.SCREEN_RATE, 144, 60), 1e-6);
        assertEquals(EngineLoop.NANO_IN_SECOND / 60, MainLoop.FrameNanos(EngineConfig.SCREEN_RATE, 0, 60), 1e-6);
    }

    @Test
    void negativeFramesOrTicksPerSecondAreRefused() {
        EngineConfig config = new EngineConfig();
        assertThrows(IllegalArgumentException.class, () -> config.setFps(-1));
        assertThrows(IllegalArgumentException.class, () -> config.setTps(0));
        assertThrows(IllegalArgumentException.class, () -> config.setTps(-60));
        assertEquals(EngineConfig.SCREEN_RATE, config.setFps(EngineConfig.SCREEN_RATE).getFps());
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
    void aFailureOfTheSetupOrOfAStepIsToldOnce() {
        FakeEntry refused = new FakeEntry("refused", 60, 60);
        refused.setupStatus = ListError.WINDOW_CREATION_FAIL;
        FakeEntry brokenSetup = new FakeEntry("setup", 60, 60);
        brokenSetup.onSetup = () -> {
            throw new IllegalStateException("broken setup");
        };
        FakeEntry brokenTick = new FakeEntry("tick", 60, 60);
        brokenTick.tickFailure = new IllegalStateException("broken tick");
        loop.launch(refused);
        loop.launch(brokenSetup);
        loop.launch(brokenTick);

        loop.run();

        assertEquals(List.of(ListError.WINDOW_CREATION_FAIL + " "), refused.failures);
        assertEquals(List.of(ListError.UNCAUGHT_EXCEPTION + " broken setup"), brokenSetup.failures);
        assertEquals(List.of(ListError.UNCAUGHT_EXCEPTION + " broken tick"), brokenTick.failures);
    }

    // A scene gives any number, also the one of an error
    @Test
    void aStopThatWasAskedIsNotAFailure() {
        FakeEntry exited = new FakeEntry("exited", 60, 60);
        exited.stopAfterTicks = 1;
        exited.exitStatus = ListError.WINDOW_CREATION_FAIL;
        FakeEntry interrupted = new FakeEntry("interrupted", 60, 60);
        // The last one running: the interruption finds it alone
        interrupted.onTick = () -> exited.onShutdown = () -> Thread.currentThread().interrupt();
        loop.launch(interrupted);
        loop.launch(exited);

        assertTrue(runAndClearTheFlag());

        assertTrue(events.contains("exited shutdown " + ListError.WINDOW_CREATION_FAIL), events.toString());
        assertTrue(events.contains("interrupted shutdown " + ListError.INTERRUPTED), events.toString());
        assertEquals(List.of(), exited.failures);
        assertEquals(List.of(), interrupted.failures);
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

    // ---- Interruption of the thread ----

    @Test
    void anInterruptedSleepStopsEveryEntry() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 30, 30);
        CompletableFuture<Integer> firstExit = loop.launch(first);
        CompletableFuture<Integer> secondExit = loop.launch(second);
        interruptedSleep = 3;

        List<LogEntry> log = logOf(() -> assertTrue(runAndClearTheFlag()));

        assertEquals(ListError.INTERRUPTED, (int) firstExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) secondExit.getNow(-1));
        // Each shut down without the flag: its waits are not cut short
        assertTrue(first.shutDown && second.shutDown);
        assertFalse(first.interruptedInShutdown || second.interruptedInShutdown);
        assertTrue(events.indexOf("first shutdown " + ListError.INTERRUPTED)
                < events.indexOf("second shutdown " + ListError.INTERRUPTED), events.toString());
        assertEquals(0, loop.engines());
        assertNull(EngineLoop.currentOrNull());
        // One INFO, no problem
        assertEquals(1, log.stream().filter(entry -> entry.level() == ELogLevel.INFO
                && entry.message().startsWith("Main loop interrupted: stopping its 2 engine(s)")).count(), log.toString());
        assertTrue(log.stream().noneMatch(entry -> entry.level().compareTo(ELogLevel.WARNING) >= 0), log.toString());
    }

    @Test
    void anInterruptionDuringAStepStopsTheLoopBeforeTheNextStep() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 60, 60);
        first.onTick = () -> Thread.currentThread().interrupt();
        CompletableFuture<Integer> firstExit = loop.launch(first);
        CompletableFuture<Integer> secondExit = loop.launch(second);

        assertTrue(runAndClearTheFlag());

        // The second does not run its step of this turn, nor any sleep happens
        assertEquals(List.of("first setup", "second setup", "first tick", "first shutdown " + ListError.INTERRUPTED,
                "second shutdown " + ListError.INTERRUPTED), events);
        assertEquals(ListError.INTERRUPTED, (int) firstExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) secondExit.getNow(-1));
        assertFalse(first.interruptedInShutdown || second.interruptedInShutdown);
    }

    @Test
    void anEntryNotSetUpYetIsNeverSetUpOnceInterrupted() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry launchedByATick = new FakeEntry("tick", 60, 60);
        FakeEntry launchedByAShutdown = new FakeEntry("shutdown", 60, 60);
        List<CompletableFuture<Integer>> exits = new ArrayList<>();
        first.onTick = () -> {
            exits.add(loop.launch(launchedByATick));
            Thread.currentThread().interrupt();
        };
        // A shutdown hook that launches an engine while the loop stops
        first.onShutdown = () -> exits.add(loop.launch(launchedByAShutdown));
        CompletableFuture<Integer> firstExit = loop.launch(first);

        assertTrue(runAndClearTheFlag());

        assertEquals(List.of("first setup", "first tick", "first shutdown " + ListError.INTERRUPTED), events);
        assertEquals(ListError.INTERRUPTED, (int) firstExit.getNow(-1));
        assertEquals(2, exits.size());
        for (CompletableFuture<Integer> exit : exits)
            assertEquals(ListError.INTERRUPTED, (int) exit.getNow(-1));
        assertFalse(launchedByATick.shutDown || launchedByAShutdown.shutDown);
        assertEquals(0, loop.engines());
    }

    @Test
    void aFlagRaisedBeforeRunStopsEverythingBeforeAnySetup() {
        FakeEntry entry = new FakeEntry("entry", 60, 60);
        CompletableFuture<Integer> exit = loop.launch(entry);

        Thread.currentThread().interrupt();
        assertTrue(runAndClearTheFlag());

        assertEquals(ListError.INTERRUPTED, (int) exit.getNow(-1));
        assertTrue(events.isEmpty(), events.toString());
    }

    @Test
    void anEntryStoppedBeforeTheInterruptionKeepsItsStatus() {
        FakeEntry stopped = new FakeEntry("stopped", 60, 60);
        stopped.stopAfterTicks = 1;
        stopped.exitStatus = 42;
        // Its first tick comes after the stop of the other one
        FakeEntry interrupting = new FakeEntry("interrupting", 5, 5);
        interrupting.onTick = () -> Thread.currentThread().interrupt();
        CompletableFuture<Integer> stoppedExit = loop.launch(stopped);
        CompletableFuture<Integer> interruptingExit = loop.launch(interrupting);

        assertTrue(runAndClearTheFlag());

        assertEquals(42, (int) stoppedExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) interruptingExit.getNow(-1));
        assertTrue(events.indexOf("stopped shutdown 42") < events.indexOf("interrupting tick"), events.toString());
    }

    @Test
    void anEntryThatAskedToStopInTheSameTurnKeepsItsStatus() {
        // Asks to stop at its first tick, shut down by the loop at its next step only
        FakeEntry stopping = new FakeEntry("stopping", 60, 60);
        stopping.stopAfterTicks = 1;
        stopping.exitStatus = 42;
        // Interrupts the thread in the same turn, before the next step of the other one
        FakeEntry interrupting = new FakeEntry("interrupting", 60, 60);
        interrupting.onTick = () -> Thread.currentThread().interrupt();
        CompletableFuture<Integer> stoppingExit = loop.launch(stopping);
        CompletableFuture<Integer> interruptingExit = loop.launch(interrupting);

        assertTrue(runAndClearTheFlag());

        assertEquals(List.of("stopping setup", "interrupting setup", "stopping tick", "interrupting tick",
                "stopping shutdown 42", "interrupting shutdown " + ListError.INTERRUPTED), events);
        assertEquals(42, (int) stoppingExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) interruptingExit.getNow(-1));
    }

    @Test
    void anInterruptionRaisedByASetupStopsTheNextSetups() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 60, 60);
        // As Resources.load does when the thread was interrupted during the load
        first.onSetup = () -> Thread.currentThread().interrupt();
        CompletableFuture<Integer> firstExit = loop.launch(first);
        CompletableFuture<Integer> secondExit = loop.launch(second);

        assertTrue(runAndClearTheFlag());

        assertEquals(List.of("first setup", "first shutdown " + ListError.INTERRUPTED), events);
        assertEquals(ListError.INTERRUPTED, (int) firstExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) secondExit.getNow(-1));
        assertFalse(second.shutDown);
        assertEquals(0, loop.engines());
    }

    // ---- Stop requested by another thread (JvmExitHook) ----

    @Test
    void aRequestedStopStopsEveryEntryWithoutRaisingTheFlag() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 60, 60);
        FakeEntry launchedByATick = new FakeEntry("tick", 60, 60);
        List<CompletableFuture<Integer>> launched = new ArrayList<>();
        first.onTick = () -> {
            launched.add(loop.launch(launchedByATick));
            loop.requestStop();
        };
        CompletableFuture<Integer> firstExit = loop.launch(first);
        CompletableFuture<Integer> secondExit = loop.launch(second);
        assertFalse(loop.isStopping());

        List<LogEntry> log = logOf(() -> assertFalse(runAndClearTheFlag()));

        assertEquals(List.of("first setup", "second setup", "first tick", "first shutdown " + ListError.INTERRUPTED,
                "second shutdown " + ListError.INTERRUPTED), events);
        assertEquals(ListError.INTERRUPTED, (int) firstExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) secondExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) launched.get(0).getNow(-1));
        assertTrue(loop.isStopping());
        assertTrue(log.stream().anyMatch(entry -> entry.level() == ELogLevel.INFO
                && entry.message().equals("The JVM exits: stopping its 3 engine(s)")), log.toString());
        assertTrue(log.stream().noneMatch(entry -> entry.level().compareTo(ELogLevel.WARNING) >= 0), log.toString());
    }

    @Test
    void aStopRequestedBeforeRunStopsEverythingBeforeAnySetup() {
        CompletableFuture<Integer> exit = loop.launch(new FakeEntry("entry", 60, 60));

        loop.requestStop();
        assertFalse(runAndClearTheFlag());

        assertEquals(ListError.INTERRUPTED, (int) exit.getNow(-1));
        assertTrue(events.isEmpty(), events.toString());
    }

    @Test
    void anInterruptionReceivedDuringARequestedStopIsGivenBack() {
        FakeEntry first = new FakeEntry("first", 60, 60);
        FakeEntry second = new FakeEntry("second", 60, 60);
        first.onTick = loop::requestStop;
        first.onShutdown = () -> Thread.currentThread().interrupt();
        loop.launch(first);
        loop.launch(second);

        assertTrue(runAndClearTheFlag());

        assertTrue(second.shutDown);
        assertFalse(second.interruptedInShutdown);
    }

    // The writes awaited by a shutdown already running are not cut, as an interruption would
    @Test
    void aStopRequestedDuringAShutdownLetsItEnd() {
        FakeEntry closed = new FakeEntry("closed", 60, 60);
        closed.stopAfterTicks = 1;
        FakeEntry other = new FakeEntry("other", 60, 60);
        List<Boolean> stopping = new ArrayList<>();
        closed.onShutdown = () -> {
            stopping.add(loop.isStopping());
            loop.requestStop();
            stopping.add(Thread.currentThread().isInterrupted());
        };
        CompletableFuture<Integer> closedExit = loop.launch(closed);
        CompletableFuture<Integer> otherExit = loop.launch(other);

        assertFalse(runAndClearTheFlag());

        assertEquals(List.of(true, false), stopping);
        assertEquals(ListError.NO_ERROR, (int) closedExit.getNow(-1));
        assertEquals(ListError.INTERRUPTED, (int) otherExit.getNow(-1));
    }

    @Test
    void aTurnWithoutEntryAddedAllocatesNothing() {
        Allocations.assertNoAllocationPerOperation(count -> {
            for (int i = 0; i < count; ++i)
                loop.turn();
        }, 5_000);
    }
}
