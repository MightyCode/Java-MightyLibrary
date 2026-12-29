package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.algorithms.OutputCapture;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

// The end of the JVM under a loop: the hook on fake engines, then a real JVM that exits with a write of the player waiting
@Timeout(60)
class JvmExitHookTest {
    private static final String SAVE = "saves/slot1.json";
    private static final String CONTENT = "{\"count\": 1}";
    // The slot of the save played, never written by the game itself
    private static final String PLAYED = "played";
    private static final int EXIT_CODE = 3;

    // ---- The hook, in this JVM ----

    // An engine that runs until the loop stops it
    private static class FakeEntry implements EngineLoop.ILoopEntry {
        final CountDownLatch ticked = new CountDownLatch(1);
        volatile Integer shutdownStatus;

        @Override
        public int setup() { return ListError.NO_ERROR; }

        @Override
        public double tickTime() { return 1_000_000; }

        @Override
        public double frameTime() { return 1_000_000; }

        @Override
        public boolean isStopped() { return false; }

        @Override
        public int exitStatus() { return ListError.NO_ERROR; }

        @Override
        public long tick() {
            ticked.countDown();
            return 0;
        }

        @Override
        public long frame(long deadline) { return 0; }

        @Override
        public void secondEnded(int frames, int ticks, long frameNanos, long tickNanos) {}

        @Override
        public int shutdown(int status) {
            shutdownStatus = status;
            return status;
        }

        @Override
        public String name() { return "fake"; }
    }

    private static void await(CountDownLatch latch) {
        try {
            assertTrue(latch.await(20, TimeUnit.SECONDS));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError(e);
        }
    }

    // The hook of a loop that runs the entry on its own thread, called once the entry ticked; the errors it logged.
    // The end of the hook lets the entry go on (hookEnded)
    private static List<LogEntry> stopLoopOf(FakeEntry entry, long answer, long stop, CountDownLatch hookEnded)
            throws Exception {
        CompletableFuture<Integer> exit = new CompletableFuture<>();
        CompletableFuture<JvmExitHook> made = new CompletableFuture<>();
        Thread thread = new Thread(() -> {
            EngineLoop loop = new EngineLoop(System::nanoTime, Thread::sleep);
            CompletableFuture<Integer> status = loop.launch(entry);
            try (JvmExitHook hook = new JvmExitHook(loop, answer, stop)) {
                made.complete(hook);
                loop.run();
            }
            exit.complete(status.getNow(-1));
        });
        thread.start();
        await(entry.ticked);

        List<LogEntry> log = new CopyOnWriteArrayList<>();
        ILogListener listener = log::add;
        Logger.AddListener(listener);
        try {
            JvmExitHook hook = made.get(20, TimeUnit.SECONDS);
            OutputCapture.errorsOf(hook::stopLoop);
        } finally {
            Logger.RemoveListener(listener);
            hookEnded.countDown();
        }

        assertEquals(ListError.INTERRUPTED, exit.get(20, TimeUnit.SECONDS));
        assertEquals(ListError.INTERRUPTED, entry.shutdownStatus);
        log.removeIf(line -> line.level().compareTo(ELogLevel.WARNING) < 0);
        return log;
    }

    @Test
    void theHookStopsTheLoopAndWaitsForItsEnd() throws Exception {
        assertEquals(List.of(), stopLoopOf(new FakeEntry(), 20_000, 20_000, new CountDownLatch(1)));
    }

    @Test
    void aLoopThatAnsweredHasTheTimeOfItsStop() throws Exception {
        FakeEntry slow = new FakeEntry() {
            @Override
            public int shutdown(int status) {
                try {
                    Thread.sleep(400);
                } catch (InterruptedException e) {
                    throw new AssertionError(e);
                }
                return super.shutdown(status);
            }
        };

        assertEquals(List.of(), stopLoopOf(slow, 200, 20_000, new CountDownLatch(1)));
    }

    @Test
    void aBlockedLoopDoesNotHoldTheEndOfTheJvm() throws Exception {
        CountDownLatch hookEnded = new CountDownLatch(1);
        FakeEntry blocked = new FakeEntry() {
            @Override
            public long tick() {
                super.tick();
                await(hookEnded);
                return 0;
            }
        };

        List<LogEntry> problems = stopLoopOf(blocked, 50, 20_000, hookEnded);

        assertEquals(1, problems.size(), problems.toString());
        assertEquals(ELogLevel.ERROR, problems.get(0).level());
        assertTrue(problems.get(0).message().contains("still busy"), problems.toString());
    }

    // ---- A JVM that exits ----

    /**
     * A game without window whose only worker is busy when it asks a save, then whose JVM exits: by "other-thread",
     * by "loop-thread" (System.exit), or by the test ("signal", once the file ready exists). Its save played is
     * written on exit.
     */
    static final class Game {
        public static void main(String[] args) {
            String mode = args[0];
            Path folder = Path.of(args[1]);
            System.setProperty(EngineConfig.SOUND_PROPERTY, "silent");
            Engine engine = new Engine(new EngineConfig().setResourcesFolder(folder.resolve("resources").toString())
                    .setPlayerDataFolder(folder.toString()).setLogFile(false).setMaxThreads(1));

            FakeEntry entry = new FakeEntry() {
                @Override
                public int setup() { return engine.setupHeadless(new HeadlessEngineTest.RecordingSink()); }

                @Override
                public long tick() {
                    long work = MainLoop.tick(engine);
                    if (ticked.getCount() > 0) {
                        super.tick();
                        saveThenExit(engine, mode, folder);
                    }
                    return work;
                }

                @Override
                public int shutdown(int status) {
                    int exit = engine.shutdown(status);
                    write(folder.resolve("stopped"), String.valueOf(exit));
                    return exit;
                }
            };
            System.exit(MainLoop.run(entry));
        }

        private static void saveThenExit(Engine engine, String mode, Path folder) {
            engine.workers().execute(() -> {
                try {
                    Thread.sleep(700);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            });
            engine.playerData().write(SAVE, CONTENT);
            engine.saves().setWriteOnExit(true).create(PLAYED).section("game").values().setInt("coins", 7);

            if ("loop-thread".equals(mode))
                System.exit(EXIT_CODE);
            else if ("other-thread".equals(mode))
                new Thread(() -> System.exit(EXIT_CODE)).start();
            else
                write(folder.resolve("ready"), "");
        }

        private static void write(Path file, String content) {
            try {
                Files.writeString(file, content);
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        }
    }

    // The classes of the tests, then those of this JVM: on its class path, or on its module path (Surefire)
    private static String classPath() throws URISyntaxException {
        String name = JvmExitHookTest.class.getName().replace('.', '/') + ".class";
        Path file = Path.of(Objects.requireNonNull(JvmExitHookTest.class.getResource("/" + name)).toURI());
        Path root = file;
        for (int i = Path.of(name).getNameCount(); i > 0; --i)
            root = root.getParent();
        return String.join(File.pathSeparator, root.toString(), System.getProperty("java.class.path", ""),
                System.getProperty("jdk.module.path", ""));
    }

    private static Process start(String mode, Path folder) throws Exception {
        Files.createDirectories(folder.resolve("resources"));
        ProcessBuilder builder = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(), Game.class.getName(), mode,
                folder.toString());
        // Not an argument: longer than a command line of Windows
        builder.environment().put("CLASSPATH", classPath());
        return builder.redirectErrorStream(true).redirectOutput(folder.resolve("output.txt").toFile()).start();
    }

    private static int exitCodeOf(Process process) throws InterruptedException {
        try {
            assertTrue(process.waitFor(40, TimeUnit.SECONDS), "The JVM does not end");
            return process.exitValue();
        } finally {
            process.destroyForcibly();
        }
    }

    private static void assertSaved(Path folder) throws IOException {
        assertTrue(Files.exists(folder.resolve(SAVE)), Files.readString(folder.resolve("output.txt")));
        assertEquals(CONTENT, Files.readString(folder.resolve(SAVE)));
    }

    // By the stop of the engine alone
    private static void assertPlayedSaved(Path folder) throws IOException {
        JSONObject json = new JSONObject(Files.readString(folder.resolve("saves/" + PLAYED + ".json")));
        assertEquals(7, GameSave.FromJson(json).section("game").values().getInt("coins", 0));
    }

    @Test
    void anExitOfAnotherThreadStopsTheEngineAndKeepsTheSave(@TempDir Path folder) throws Exception {
        assertEquals(EXIT_CODE, exitCodeOf(start("other-thread", folder)));

        assertSaved(folder);
        assertPlayedSaved(folder);
        assertEquals(String.valueOf(ListError.INTERRUPTED), Files.readString(folder.resolve("stopped")));
    }

    @Test
    void anExitOfTheThreadOfTheLoopKeepsTheSaveAndSaysWhatToCall(@TempDir Path folder) throws Exception {
        assertEquals(EXIT_CODE, exitCodeOf(start("loop-thread", folder)));

        assertSaved(folder);
        // Its thread never leaves System.exit: no engine to stop
        assertFalse(Files.exists(folder.resolve("stopped")));
        assertFalse(Files.exists(folder.resolve("saves/" + PLAYED + ".json")));
        String output = Files.readString(folder.resolve("output.txt"));
        assertTrue(output.contains("a game exits by its scene manager"), output);
    }

    // Process.destroy kills on Windows, without any hook: SIGTERM elsewhere
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aTerminationSignalStopsTheEngineAndKeepsTheSave(@TempDir Path folder) throws Exception {
        Process process = start("signal", folder);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (!Files.exists(folder.resolve("ready")) && process.isAlive() && System.nanoTime() < deadline) {
            // Nothing announces the file of another process
            //noinspection BusyWait
            Thread.sleep(20);
        }
        process.destroy();

        assertEquals(128 + 15, exitCodeOf(process));
        assertSaved(folder);
        assertPlayedSaved(folder);
        assertEquals(String.valueOf(ListError.INTERRUPTED), Files.readString(folder.resolve("stopped")));
    }
}
