package io.github.mightycode.mightylib.utils.internal;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.EngineProcessTestAccess;
import io.github.mightycode.mightylib.main.Workers;
import io.github.mightycode.mightylib.main.WorkersTestAccess;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// The uncaught exceptions of the threads of the engine are errors of the Logger channel
class EngineThreadsTest {
    private final BlockingQueue<LogEntry> received = new LinkedBlockingQueue<>();
    private final ILogListener listener = entry -> {
        if (entry.message().startsWith("Uncaught exception in the thread EngineThreadsTest"))
            received.add(entry);
    };
    private Thread.UncaughtExceptionHandler previousDefault;

    @BeforeEach
    void listen() {
        previousDefault = Thread.getDefaultUncaughtExceptionHandler();
        Logger.AddListener(listener);
    }

    @AfterEach
    void stopListening() {
        Logger.RemoveListener(listener);
        EngineThreads.uninstallDefaultHandler();
        Thread.setDefaultUncaughtExceptionHandler(previousDefault);
    }

    private LogEntry next() throws InterruptedException {
        LogEntry entry = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(entry, "no error received");
        return entry;
    }

    @Test
    void aDaemonThreadSendsItsUncaughtExceptionAsAnError() throws InterruptedException {
        IllegalStateException thrown = new IllegalStateException("boom");
        Thread thread = EngineThreads.daemon(() -> { throw thrown; }, "EngineThreadsTest-daemon");
        assertTrue(thread.isDaemon());
        thread.start();
        thread.join(5000);

        LogEntry entry = next();
        assertEquals(ELogLevel.ERROR, entry.level());
        assertEquals(Logger.CATEGORY_ENGINE, entry.category());
        assertSame(thrown, entry.error());
    }

    @Test
    void aTaskOfTheWorkersThatThrowsIsAnError() throws InterruptedException {
        boolean poolExisted = Workers.ThreadCount() > 0;
        try {
            Workers.Execute(() -> {
                Thread.currentThread().setName("EngineThreadsTest-worker");
                throw new IllegalStateException("worker");
            });

            assertEquals("worker", next().error().getMessage());
        } finally {
            // Created by this test: stopped, a later engine starts the pool with its own size
            if (!poolExisted)
                WorkersTestAccess.stop();
        }
    }

    @Test
    void theDefaultHandlerIsSetOnlyWithoutOneOfTheGame() throws InterruptedException {
        Thread.setDefaultUncaughtExceptionHandler(null);
        EngineThreads.installDefaultHandler();
        assertSame(EngineThreads.TO_LOGGER, Thread.getDefaultUncaughtExceptionHandler());

        // A thread of the game, created without handler
        Thread game = new Thread(() -> { throw new IllegalStateException("game"); }, "EngineThreadsTest-game");
        game.start();
        game.join(5000);
        assertEquals("game", next().error().getMessage());

        EngineThreads.uninstallDefaultHandler();
        assertNull(Thread.getDefaultUncaughtExceptionHandler());

        Thread.UncaughtExceptionHandler ofTheGame = (thread, error) -> { };
        Thread.setDefaultUncaughtExceptionHandler(ofTheGame);
        EngineThreads.installDefaultHandler();
        EngineThreads.uninstallDefaultHandler();
        assertSame(ofTheGame, Thread.getDefaultUncaughtExceptionHandler());
    }

    @Test
    void theDefaultHandlerReplacedByTheGameIsKept() {
        Thread.setDefaultUncaughtExceptionHandler(null);
        EngineThreads.installDefaultHandler();
        Thread.UncaughtExceptionHandler ofTheGame = (thread, error) -> { };
        Thread.setDefaultUncaughtExceptionHandler(ofTheGame);

        EngineThreads.uninstallDefaultHandler();
        assertSame(ofTheGame, Thread.getDefaultUncaughtExceptionHandler());
    }

    // ---- Dedicated threads ----

    private static Engine engineOfADedicatedThread() throws Exception {
        CompletableFuture<Engine> seen = new CompletableFuture<>();
        Thread thread = EngineThreads.daemon(() -> seen.complete(Engine.currentOrNull()), "EngineThreadsTest-bound");
        thread.start();
        return seen.get(5, TimeUnit.SECONDS);
    }

    @Test
    @ExtendWith(BareEngineExtension.class)
    void aDedicatedThreadIsBoundToTheEngineOfItsCreator() throws Exception {
        Engine creator = Engine.current();
        assertSame(creator, engineOfADedicatedThread());
    }

    @Test
    void aDedicatedThreadMadeWithoutEngineHasNone() throws Exception {
        assertNull(Engine.currentOrNull());
        assertNull(engineOfADedicatedThread());
    }

    // ---- Default handler set by the engines of the process ----

    @Test
    void theDefaultHandlerIsKeptWhileAnEngineRunsAndRemovedByTheLast() {
        assertEquals(0, EngineProcessTestAccess.runningEngines());
        Thread.setDefaultUncaughtExceptionHandler(null);

        EngineProcessTestAccess.engineStarted();
        assertSame(EngineThreads.TO_LOGGER, Thread.getDefaultUncaughtExceptionHandler());
        EngineProcessTestAccess.engineStarted();
        EngineProcessTestAccess.engineStopped();
        // The second engine stopped, the first one still runs
        assertSame(EngineThreads.TO_LOGGER, Thread.getDefaultUncaughtExceptionHandler());

        EngineProcessTestAccess.engineStopped();
        assertNull(Thread.getDefaultUncaughtExceptionHandler());
    }

    @Test
    void theHandlerOfTheGameIsNeverTouchedByTheEngines() {
        Thread.UncaughtExceptionHandler ofTheGame = (thread, error) -> { };
        Thread.setDefaultUncaughtExceptionHandler(ofTheGame);

        EngineProcessTestAccess.engineStarted();
        assertSame(ofTheGame, Thread.getDefaultUncaughtExceptionHandler());
        EngineProcessTestAccess.engineStopped();
        assertSame(ofTheGame, Thread.getDefaultUncaughtExceptionHandler());
    }
}
