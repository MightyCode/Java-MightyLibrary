package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.inputs.KeyEvent;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.test.KeptEngineClosed;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.LogEntry;
import io.github.mightycode.mightylib.utils.Logger;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.api.parallel.Isolated;
import org.lwjgl.glfw.GLFWKeyCallback;
import org.lwjgl.glfw.GLFWWindowRefreshCallback;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// Two engines with windows on one thread, out of the TestEngine (MainLoop.run): the scene of A launches B, each runs
// at its rate, a key of the window of B reaches B only, the window of B is drawn again from its refresh callback while
// A reads the events, B stops and A goes on, GLFW is terminated with the last one
@Tag("gl")
@ExtendWith(KeptEngineClosed.class)
// Isolated: it checks the end of GLFW with the last engine with windows. SAME_THREAD: its windows on the root thread of
// JUnit (the thread of GLFW, where the engine kept by the scene classes rests)
@Isolated
@Execution(ExecutionMode.SAME_THREAD)
class TwoEnginesWindowedGLTest {
    private static final int FRAMES = 20;
    private static final int B_EXIT = 42;
    // A test that hangs fails instead: ticks of A at 60 TPS
    private static final int MAX_TICKS = 60 * 30;

    // What a scene saw, read once the loop ended
    private static final class Probe {
        int ticks;
        int frames;
        final List<Integer> keys = new ArrayList<>();
        Engine engineOfUpdate;
        Engine engineOfDisplay;
    }

    // Counts its ticks and frames, keeps the keys of its window, runs the script of the test at each tick
    private static final class ScriptedScene extends Scene {
        private final Probe probe;
        private final Consumer<ScriptedScene> script;

        ScriptedScene(Probe probe, Consumer<ScriptedScene> script) {
            this.probe = probe;
            this.script = script;
        }

        @Override
        public void update() {
            super.update();
            ++probe.ticks;
            probe.engineOfUpdate = Engine.current();
            for (KeyEvent event : context().getInputManager().getKeyboardManager().getRawKeyEvents())
                probe.keys.add(event.key());
            script.accept(this);
        }

        @Override
        public void display() {
            super.display();
            ++probe.frames;
            probe.engineOfDisplay = Engine.current();
        }

        void exit(int status) {
            sceneManager().exit(status);
        }
    }

    private static Engine engine(String project, Path player, Probe probe, Consumer<ScriptedScene> script,
                                 boolean realDevicesIgnored) {
        EngineConfig config = new EngineConfig()
                .setProjectName(project)
                .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                .setPlayerDataFolder(player.toString())
                .setLogFile(false)
                .setDisplay(new DisplaySettings(EWindowMode.WINDOWED).setVsync(false))
                .setStartScene(() -> new ScriptedScene(probe, script));
        Engine engine = new Engine(config);
        // Silent sound, neither standard input nor debug server
        engine.setUnderTest(false);
        engine.setHiddenWindows(true);
        engine.setRealDevicesIgnored(realDevicesIgnored);
        return engine;
    }

    // The key callback of the window of the engine, called as GLFW does it, from the current step (of the other engine)
    private static void pressKeyInWindowOf(Engine engine, int key) {
        long window = engine.contexts().requireMainWindow().getWindow().getInfo().getWindowId();
        GLFWKeyCallback callback = glfwSetKeyCallback(window, null);
        //noinspection resource
        glfwSetKeyCallback(window, callback);
        assertNotNull(callback);
        callback.invoke(window, key, 0, GLFW_PRESS, 0);
    }

    // The refresh callback of the window of the engine, called as GLFW does it while another engine reads the events
    private static void refreshWindowOf(Engine engine) {
        long window = engine.contexts().requireMainWindow().getWindow().getInfo().getWindowId();
        GLFWWindowRefreshCallback callback = glfwSetWindowRefreshCallback(window, null);
        //noinspection resource
        glfwSetWindowRefreshCallback(window, callback);
        assertNotNull(callback);
        GlfwProcess.PROCESS.readEvents(() -> callback.invoke(window));
    }

    @Test
    void twoEnginesWithWindowsShareTheGLFWThread(@TempDir Path playerA, @TempDir Path playerB) {
        // The engine kept by the @MightySceneTest classes of the run is closed (KeptEngineClosed): no engine holds GLFW
        assertEquals(0, GlfwProcess.PROCESS.engines());
        assertNull(Engine.currentOrNull());

        Probe a = new Probe();
        Probe b = new Probe();
        List<String> failures = new ArrayList<>();
        // B: its real devices count (A ignores them): a key that reached B under the binding of A would be dropped
        Engine[] engines = new Engine[2];
        engines[1] = engine("second", playerB, b, scene -> {
            if (b.keys.contains(GLFW_KEY_K))
                scene.exit(B_EXIT);
        }, false);

        List<CompletableFuture<Integer>> bExit = new ArrayList<>();
        boolean[] pressed = new boolean[1];
        // Frames of B drawn by its refresh callback, its engine then
        int[] redrawsOfB = { -1 };
        Engine[] engineOfRedraw = new Engine[1];
        int[] glfwEnginesAfterB = { -1 };
        int[] framesOfAAtTheEndOfB = { -1 };
        engines[0] = engine("first", playerA, a, scene -> {
            if (bExit.isEmpty()) {
                bExit.add(MainLoop.launch(engines[1]));
                return;
            }
            if (!pressed[0] && a.frames >= FRAMES && b.frames >= FRAMES) {
                long windowOfA = engines[0].contexts().requireMainWindow().getWindow().getInfo().getWindowId();
                int framesOfB = b.frames;
                b.engineOfDisplay = null;
                refreshWindowOf(engines[1]);
                redrawsOfB[0] = b.frames - framesOfB;
                engineOfRedraw[0] = b.engineOfDisplay;
                if (glfwGetCurrentContext() != windowOfA)
                    failures.add("the context of A is not current again after the redraw of B");

                pressKeyInWindowOf(engines[1], GLFW_KEY_K);
                pressed[0] = true;
            }
            if (bExit.get(0).isDone() && framesOfAAtTheEndOfB[0] < 0) {
                framesOfAAtTheEndOfB[0] = a.frames;
                glfwEnginesAfterB[0] = GlfwProcess.PROCESS.engines();
                if (!engines[0].contexts().requireMainWindow().getWindow().getInfo().isWindowCreated())
                    failures.add("the window of A is gone with B");
            }
            if (framesOfAAtTheEndOfB[0] >= 0 && a.frames >= framesOfAAtTheEndOfB[0] + FRAMES)
                scene.exit(ListError.NO_ERROR);
            if (a.ticks > MAX_TICKS)
                scene.exit(-1);
        }, true);

        List<LogEntry> problems = new CopyOnWriteArrayList<>();
        ILogListener listener = entry -> {
            if (entry.level().compareTo(ELogLevel.WARNING) >= 0)
                problems.add(entry);
        };
        Logger.AddListener(listener);
        int status;
        try {
            status = MainLoop.run(engines[0]);
        } finally {
            Logger.RemoveListener(listener);
        }

        assertEquals(List.of(), failures);
        assertEquals(ListError.NO_ERROR, status, "A stops by itself, not by the guard of " + MAX_TICKS + " ticks");
        assertEquals(1, bExit.size());
        assertEquals(B_EXIT, (int) bExit.get(0).getNow(-1));
        assertTrue(b.frames >= FRAMES, "frames of B: " + b.frames);
        // Each scene runs with its engine; the key reached B only
        assertSame(engines[0], a.engineOfUpdate);
        assertSame(engines[1], b.engineOfUpdate);
        assertEquals(List.of(GLFW_KEY_K), b.keys);
        assertEquals(List.of(), a.keys);
        // The window of B was drawn again by its callback under A's reading of the events, with B as its engine
        assertEquals(1, redrawsOfB[0]);
        assertSame(engines[1], engineOfRedraw[0]);
        // A went on alone, GLFW kept for it, then terminated with it
        assertEquals(1, glfwEnginesAfterB[0]);
        assertEquals(0, GlfwProcess.PROCESS.engines());
        assertNull(GlfwProcess.PROCESS.thread());
        assertNull(EngineLoop.currentOrNull());
        assertNull(Engine.currentOrNull());
        // The exit status of B is reported by B (an error status); nothing else: neither an error nor a GL object left
        // in the share group of either engine
        List<String> messages = new ArrayList<>();
        for (LogEntry entry : problems)
            messages.add(entry.level() + " " + entry.message());
        assertEquals(List.of(ELogLevel.ERROR + " Exit with error " + B_EXIT), messages);
    }

    // The end of a scenario (tools/scenario.py): exit --all run by A stops B too, so the loop of the process ends
    @Test
    void exitAllStopsEveryEngineOfTheProcess(@TempDir Path playerA, @TempDir Path playerB) {
        assertEquals(0, GlfwProcess.PROCESS.engines());
        Probe a = new Probe();
        Probe b = new Probe();
        Engine[] engines = new Engine[2];
        engines[1] = engine("second", playerB, b, scene -> {
            if (b.ticks > MAX_TICKS)
                scene.exit(-1);
        }, true);

        List<CompletableFuture<Integer>> bExit = new ArrayList<>();
        List<String> answers = new ArrayList<>();
        engines[0] = engine("first", playerA, a, scene -> {
            if (bExit.isEmpty()) {
                bExit.add(MainLoop.launch(engines[1]));
                return;
            }
            if (answers.isEmpty() && a.frames >= FRAMES && b.frames >= FRAMES)
                answers.add(engines[0].commands().execute("exit --all").getMessage());
            if (a.ticks > MAX_TICKS)
                scene.exit(-1);
        }, true);

        int status = MainLoop.run(engines[0]);

        assertEquals(List.of("Exiting the 2 engine(s) with windows of the process"), answers);
        assertEquals(ListError.NO_ERROR, status, "A stops by exit --all, not by the guard of " + MAX_TICKS + " ticks");
        assertEquals(ListError.NO_ERROR, (int) bExit.get(0).getNow(-1));
        assertEquals(0, GlfwProcess.PROCESS.engines());
        assertNull(Engine.currentOrNull());
    }
}
