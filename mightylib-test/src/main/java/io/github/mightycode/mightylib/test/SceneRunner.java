package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.achievements.IAchievementNotices;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchAccess;
import io.github.mightycode.mightylib.graphics.utils.KitGraphicsAccess;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.Simulation;
import io.github.mightycode.mightylib.main.KitEngineAccess;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.utils.KitStatsAccess;
import io.github.mightycode.mightylib.replay.Replay;
import io.github.mightycode.mightylib.replay.ReplayReport;
import io.github.mightycode.mightylib.scenes.ISceneManager;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneRegistry;
import io.github.mightycode.mightylib.services.EngineServices;
import io.github.mightycode.mightylib.utils.enginecommand.CommandResult;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Drives the scenes and the inputs of an engine with a window (TestEngine.scenes()). The inputs go through the same
 * calls as the input command: they are read by the next tick, so run frames after them.
 * Leaks: leakSnapshot before, assertNoLeak after, both on the empty scene (toEmptyScene).
 */
public final class SceneRunner {
    private final TestEngine engine;
    // The longest fade of a music waited for by toEmptyScene, in seconds of the engine
    private static final double MUSIC_FADE_WAIT = 10;

    // A replay without a new tick for this time is stuck: however slow the machine is, it goes on
    private static final Duration REPLAY_STUCK = Duration.ofSeconds(30);
    // A frame (loading, tasks of the main thread) after this number of ticks of a replay
    private static final int REPLAY_TICKS_PER_FRAME = 10;

    // The driver reads the image of a hidden window back (checked at the first capture)
    private boolean readBackChecked;

    SceneRunner(TestEngine engine) {
        this.engine = engine;
    }

    public TestEngine engine() {
        return engine;
    }

    private ISceneManager manager() {
        engine.requireStarted();
        return engine.engine().sceneManager();
    }

    // ---- Scenes ----

    /** Asks for the scene; it is created and loaded by the next frames (untilLoaded). */
    public SceneRunner start(Supplier<? extends Scene> scene, String... args) {
        engine.enter();
        try {
            manager().requestSceneChange(scene.get(), args);
            return this;
        } finally {
            engine.exit();
        }
    }

    /**
     * A scene registered by the plugins, by its identifier or its unique name (as the scene command).
     * @throws IllegalArgumentException if no scene or several have this name
     */
    public SceneRunner start(String name, String... args) {
        engine.enter();
        try {
            List<SceneRegistry.Entry> matches = engine.engine().scenes().match(name);
            if (matches.size() != 1)
                throw new IllegalArgumentException((matches.isEmpty() ? "No scene " : "Ambiguous scene ") + name
                        + (matches.isEmpty() ? "" : ": " + matches));

            manager().requestSceneChange(matches.get(0).create(), args);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Steps until the scene asked is loaded, its resources and urgent GL elements too. */
    public SceneRunner untilLoaded() {
        return untilLoaded(Duration.ofSeconds(30));
    }

    public SceneRunner untilLoaded(Duration timeout) {
        engine.enter();
        try {
            long end = System.nanoTime() + timeout.toNanos();
            do {
                if (System.nanoTime() > end)
                    throw engine.loadingTimeout("Scene " + describeScene() + " not loaded after "
                            + timeout.toMillis() + " ms (change pending: " + manager().isSceneChangePending()
                            + ", scene loading: " + manager().isCurrentSceneLoading() + ")");
                engine.step();
            } while (manager().isSceneChangePending() || manager().isCurrentSceneLoading());

            engine.loadUntilDone(Duration.ofNanos(Math.max(1, end - System.nanoTime())));
            return this;
        } finally {
            engine.exit();
        }
    }

    /**
     * Back to the empty scene, loaded: what the previous scene held is released, the GPU objects whose deletion waits
     * for frames the GPU may still draw (places of SVG images) deleted too, the musics that stop in a fade ended (10
     * seconds of the engine at most), the notices of the achievements dropped. A music the scene did not stop goes on,
     * its resources still referenced ({@link #resetMusic}).
     */
    public SceneRunner toEmptyScene() {
        start(EmptyTestScene::new).untilLoaded();
        engine.stepUntilReleased();
        engine.enter();
        try {
            double end = engine.time() + MUSIC_FADE_WAIT;
            while (isMusicLeaving() && engine.time() < end)
                engine.step();
            dropNotices();
        } finally {
            engine.exit();
        }
        return this;
    }

    // That of an achievement the scene unlocked lasts longer than it: it is no leak
    private void dropNotices() {
        if (!engine.engine().hasService(EngineServices.ACHIEVEMENT_NOTICES))
            return;
        IAchievementNotices notices = engine.engine().service(EngineServices.ACHIEVEMENT_NOTICES);
        if (notices.isShown()) {
            notices.setShown(false);
            notices.setShown(true);
        }
    }

    private boolean isMusicLeaving() {
        JSONArray musics = data("music").optJSONArray("musics");
        for (int i = 0; musics != null && i < musics.length(); ++i) {
            if (musics.getJSONObject(i).getBoolean("leaving"))
                return true;
        }
        return false;
    }

    public Scene scene() {
        engine.enter();
        try {
            return manager().getCurrentScene();
        } finally {
            engine.exit();
        }
    }

    // ---- Replays ----

    /**
     * Records the next scenes ({@code Engine.replays()}), as a game in debug mode does. To call before {@link #start}.
     */
    public SceneRunner record() {
        engine.supply(() -> {
            engine.engine().replays().setRecording(true);
            return null;
        });
        return this;
    }

    /**
     * Plays this run again in a new scene, to its end, as fast as the machine can (its ticks, a frame from time to
     * time), and says whether it was identical. The scene played stays there, played for real.
     */
    public ReplayReport replay(Replay replay) {
        engine.run(() -> engine.engine().replays().play(replay));
        return played(replay);
    }

    /** The same, for a scene the engine can't make alone: neither registered nor the start scene. */
    public ReplayReport replay(Replay replay, Supplier<? extends Scene> scene) {
        engine.run(() -> engine.engine().replays().play(replay, Math.max(1, replay.ticks()), scene));
        return played(replay);
    }

    private boolean isReplaying() { return engine.supply(() -> engine.engine().replays().isPlaying()); }

    // 0 until its scene is there: the report is still the one of the replay before
    private int playedTicks(Replay replay) {
        ReplayReport report = engine.supply(() -> engine.engine().replays().report());
        return report == null || report.replay() != replay ? 0 : report.ticks();
    }

    private ReplayReport played(Replay replay) {
        int played = 0;
        long lastTick = System.nanoTime();
        while (isReplaying()) {
            // Each tick that waits for the scene has its frame, which loads it
            int ticks = playedTicks(replay);
            if (ticks != played)
                lastTick = System.nanoTime();
            else if (System.nanoTime() - lastTick > REPLAY_STUCK.toNanos())
                throw engine.loadingTimeout("Replay stuck: " + engine.supply(() -> engine.engine().replays().report()));
            // One by one: after the last one, the scene is played for real
            for (int i = 1; ticks != played && i < REPLAY_TICKS_PER_FRAME && isReplaying(); ++i)
                engine.ticks(1);
            played = ticks;
            if (isReplaying())
                engine.step();
        }
        return engine.supply(() -> engine.engine().replays().report());
    }

    /**
     * Fails unless the scene in progress, recorded ({@link #record}), does the same thing when its run is played again:
     * the test of a scene that must stay replayable, after any actions. Tells the first tick that differs, and what.
     * @param scene makes the same scene again, for one that is neither registered nor the start scene; else null
     */
    public ReplayReport assertReplayable(Supplier<? extends Scene> scene) {
        Replay replay = engine.supply(() -> engine.engine().replays().take());
        if (replay == null)
            throw new AssertionError("The scene " + describeScene() + " is not recorded: call record() before start()");
        ReplayReport report = scene == null ? replay(replay) : replay(replay, scene);
        if (!report.isIdentical() || !report.isComplete())
            throw new AssertionError("Not the same run: " + report);
        return report;
    }

    private String describeScene() {
        Scene scene = manager().getCurrentScene();
        return scene == null ? "(none)" : scene.getClass().getSimpleName();
    }

    /** Ticks then frames (TestEngine.step): the inputs simulated before are read by the first tick. */
    public SceneRunner frames(int count) {
        engine.step(count);
        return this;
    }

    /**
     * Ticks without drawing ({@link TestEngine#ticks}): the long waits of a test that checks rules, much faster than
     * {@link #frames} on a machine without graphics card. What is drawn is that of the next frame.
     */
    public SceneRunner ticks(int count) {
        engine.ticks(count);
        return this;
    }

    public CommandResult execute(String line) {
        return engine.execute(line);
    }

    // ---- Images ----

    /**
     * Displays one frame (the time does not move) and gives the final image of the main window of the scene: what
     * the window shows, read before its buffers are swapped.
     * @throws AssertionError if the driver does not read the image of a hidden window back, if the window was not
     * displayed or is minimized, or if its image has not the size of the window (scale of the screen)
     */
    public CapturedImage capture() {
        Scene scene = scene();
        if (scene == null)
            throw new IllegalStateException("No scene to capture: start one first");
        return capture(scene.context().getWindow());
    }

    /** The final image of this window (a secondary window of a context), after one frame. */
    public CapturedImage capture(Window window) {
        engine.enter();
        try {
            if (!window.getInfo().isWindowCreated())
                throw new IllegalStateException("The window " + window.getInfo().getWindowName() + " is not created");

            if (!readBackChecked) {
                if (!KitGraphicsAccess.readsBackBuffer(window))
                    throw new AssertionError("This driver does not read the image of a hidden window back (pixel"
                            + " ownership): the images of the tests can't be captured here");
                readBackChecked = true;
            }

            CompletableFuture<KitGraphicsAccess.WindowImage> request = KitGraphicsAccess.requestImage(window);
            boolean displayed = false;
            try {
                engine.frames(1);
                displayed = request.isDone();
            } finally {
                // Not displayed (or the frame failed): the request is not left for a later display
                if (!request.isDone())
                    KitGraphicsAccess.cancelImageRequests(window);
            }
            if (!displayed)
                throw new AssertionError("The window " + window.getInfo().getWindowName()
                        + " was not displayed by the frame");

            KitGraphicsAccess.WindowImage image;
            try {
                image = request.join();
            } catch (CompletionException e) {
                throw new AssertionError("No image of the window " + window.getInfo().getWindowName() + ": "
                        + e.getCause().getMessage(), e.getCause());
            }

            Vector2i size = window.getInfo().getSizeCopy();
            if (image.width() != size.x || image.height() != size.y)
                throw new AssertionError("The image of the window is " + image.width() + "x" + image.height()
                        + " for a window of " + size.x + "x" + size.y
                        + " (scale of the screen?): compare at a scale of 1");

            return CapturedImage.of(image);
        } finally {
            engine.exit();
        }
    }

    /**
     * The drawing done offscreen, on {@link CapturedDrawing#DEFAULT_BACKGROUND}: see
     * {@link #captureDrawing(int, Runnable)}.
     */
    public CapturedDrawing captureDrawing(Runnable drawing) {
        return captureDrawing(CapturedDrawing.DEFAULT_BACKGROUND, drawing);
    }

    /**
     * Runs the drawing (renderers' display, draws of the 2D batch) in the view of the scene, in a framebuffer of the
     * virtual size of its window cleared to the opaque background (0xRRGGBB), then ends the view of its 2D batch (its
     * draws sent, counted as its last frame: DrawBatch2D.lastFrameDraws) and reads the drawing back. No frame is
     * displayed and the time does not move; the bound framebuffer, the viewport and the clear color are given back.
     * Unlike capture, the result does not depend on the window: same size whatever the scale of the screen, alpha
     * defined. On the thread of the engine (the test's).
     */
    public CapturedDrawing captureDrawing(int background, Runnable drawing) {
        engine.enter();
        try {
            Scene scene = scene();
            if (scene == null)
                throw new IllegalStateException("No scene to draw in: start one first");

            Vector2i size = scene.context().getWindow().getInfo().getVirtualSizeCopy();
            try (Views.Scope ignored = Views.enter(scene)) {
                ByteBuffer pixels = KitGraphicsAccess.drawOffscreen(size.x, size.y, ((background >> 16) & 0xFF) / 255f,
                        ((background >> 8) & 0xFF) / 255f, (background & 0xFF) / 255f, () -> {
                            // Even if the drawing throws: its draws go to the offscreen framebuffer, not to the next
                            // target
                            try {
                                drawing.run();
                            } finally {
                                BatchAccess.drawBatch().endView(scene.batch2D());
                            }
                        });
                return CapturedDrawing.ofGLPixels(size.x, size.y, pixels, background);
            }
        } finally {
            engine.exit();
        }
    }

    /**
     * The rendering counters of the engine while the action runs, as one frame alone: the data of the command stats,
     * whose per frame values (drawCallsPerFrame, batchedDrawsPerFrame, tilesDrawnPerFrame...) and
     * bufferUploadBytesPerSecond are those of the action. What was counted before is dropped; the values of the last
     * second (fps, tps, frameMs) are replaced until the next second. On the thread of the engine (the test's).
     */
    public JSONObject countersOf(Runnable action) {
        engine.enter();
        try {
            return KitStatsAccess.countersOf(engine.engine().stats(), action);
        } finally {
            engine.exit();
        }
    }

    // ---- Inputs of the main window ----

    public IInputManager inputs() {
        engine.requireStarted();
        return engine.engine().contexts().requireMainWindow().getInputManager();
    }

    /** The simulated inputs of one player, numbered from 0: TestEngine.player. */
    public TestPlayer player(int player) {
        return engine.player(player);
    }

    /** Presses the action during ticks (from the next tick): TestEngine.press. */
    public SceneRunner press(InputAction action, int ticks) {
        engine.press(action, ticks);
        return this;
    }

    /** By its identifier or unique name, as the input command. */
    public SceneRunner press(String action, int ticks) {
        engine.press(action, ticks);
        return this;
    }

    public SceneRunner hold(InputAction action) {
        engine.hold(action);
        return this;
    }

    public SceneRunner hold(String action) {
        engine.hold(action);
        return this;
    }

    public SceneRunner release(InputAction action) {
        engine.release(action);
        return this;
    }

    public SceneRunner release(String action) {
        engine.release(action);
        return this;
    }

    /** A key (GLFW code) during ticks. */
    public SceneRunner key(int key, int ticks) {
        engine.enter();
        try {
            inputs().getKeyboardManager().simulateKey(key, ticks);
            return this;
        } finally {
            engine.exit();
        }
    }

    public SceneRunner keyHold(int key) {
        return key(key, Simulation.UNTIL_RELEASE);
    }

    public SceneRunner keyRelease(int key) {
        engine.enter();
        try {
            inputs().getKeyboardManager().simulateKeyRelease(key);
            return this;
        } finally {
            engine.exit();
        }
    }

    /**
     * Gives back the time of the game as at the start (resumed, unfrozen, scale 1) from the next tick: a pause or a
     * freeze a test left never delays the next one. Called by the scene extension before each test.
     */
    public SceneRunner resetGameTime() {
        engine.resetGameTime();
        return this;
    }

    /**
     * Puts every random stream back at the start of its draws ({@link TestEngine#resetRandom}): what a test drew never
     * changes the next one. Called by the scene extension before each test.
     */
    public SceneRunner resetRandom() {
        engine.resetRandom();
        return this;
    }

    /**
     * Stops the music at once, its resources released: the one a scene leaves to the next is not a leak of this scene
     * and never plays in the next test. Called by the scene extension before and after each test, on the empty scene.
     */
    public SceneRunner resetMusic() {
        engine.enter();
        try {
            engine.engine().music().stop(0);
            engine.step();
            return this;
        } finally {
            engine.exit();
        }
    }

    /**
     * Releases every simulated input of every window from the next tick (IInputManager.simulateReleaseAll): what a
     * test held (keyHold, mouseHold, hold) never reaches the next one. Called by the scene extension before each test.
     */
    public SceneRunner releaseInputs() {
        engine.releaseInputs();
        return this;
    }

    /**
     * Gives every scheme back to the player it was declared with: sides a test swapped never reach the next one. Called
     * by the scene extension before each test.
     */
    public SceneRunner resetPlayers() {
        engine.resetPlayers();
        return this;
    }

    /**
     * Gives the focus of the system to this window from now on (WindowContext.isFocused), as a click on it. The main
     * window has it at the start, and again once the window is closed; the real focus never counts.
     */
    public SceneRunner focus(WindowContext window) {
        engine.enter();
        try {
            KitEngineAccess.simulateFocus(engine.engine(), Objects.requireNonNull(window, "window"));
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Gives the focus back to the main window. Called by the scene extension before each test. */
    public SceneRunner focusMainWindow() {
        engine.requireStarted();
        return focus(engine.engine().contexts().requireMainWindow());
    }

    /** Takes the focus from every window of the engine, as Alt+Tab to another program does. */
    public SceneRunner loseFocus() {
        engine.enter();
        try {
            KitEngineAccess.simulateFocus(engine.engine(), null);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Typed text, read by KeyboardManager.getTypedText at the next tick. */
    public SceneRunner text(String text) {
        engine.enter();
        try {
            inputs().getKeyboardManager().simulateText(text);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Moves the cursor (window coordinates), kept until the real cursor moves. */
    public SceneRunner mouse(float x, float y) {
        engine.enter();
        try {
            inputs().getMouseManager().simulateMove(x, y);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Clicks the button (GLFW code) during one tick at this place. */
    public SceneRunner click(int button, float x, float y) {
        engine.enter();
        try {
            mouse(x, y);
            inputs().getMouseManager().simulateButton(button, 1);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Holds the button (GLFW code) from the next tick until mouseRelease, wherever the cursor goes (drag). */
    public SceneRunner mouseHold(int button) {
        engine.enter();
        try {
            inputs().getMouseManager().simulateButton(button, Simulation.UNTIL_RELEASE);
            return this;
        } finally {
            engine.exit();
        }
    }

    public SceneRunner mouseRelease(int button) {
        engine.enter();
        try {
            inputs().getMouseManager().simulateButtonRelease(button);
            return this;
        } finally {
            engine.exit();
        }
    }

    /** Positive y is up. */
    public SceneRunner scroll(float x, float y) {
        engine.enter();
        try {
            inputs().getMouseManager().simulateScroll(x, y);
            return this;
        } finally {
            engine.exit();
        }
    }

    // ---- Leaks ----

    /**
     * The OpenGL objects alive and the references of the shared GL elements (names without their #id), the referenced
     * resources by type, the sounds that go on across the scenes, and the contexts and windows open (windows command). Measured once the
     * urgent GL elements are loaded and the scene displayed.
     */
    public Map<String, Integer> leakSnapshot() {
        engine.enter();
        try {
            engine.loadUntilDone();
            // The last image of the previous scene is given back when this one is displayed
            engine.frames(1);
            Map<String, Integer> counters = new TreeMap<>();

            JSONObject gl = data("gl");
            JSONObject objects = gl.optJSONObject("glObjects");
            if (objects != null) {
                for (String name : objects.keySet())
                    counters.put("gl." + name, objects.getInt(name));
            }
            JSONObject retained = gl.optJSONObject("retainedObjects");
            if (retained != null) {
                for (String name : retained.keySet())
                    counters.put("retained." + name, retained.getInt(name));
            }
            JSONObject shared = gl.optJSONObject("sharedElements");
            if (shared != null) {
                for (String kind : shared.keySet()) {
                    JSONObject elements = shared.optJSONObject(kind);
                    if (elements == null)
                        continue;
                    for (String name : elements.keySet()) {
                        Object references = elements.get(name);
                        if (references instanceof Number)
                            counters.merge(kind + "." + name.replaceAll("#[0-9]+$", ""),
                                    ((Number) references).intValue(), Integer::sum);
                    }
                }
            }

            JSONObject types = engine.resources().describe().optJSONObject("types");
            if (types != null) {
                for (String type : types.keySet())
                    counters.put("resources." + type + ".referenced", types.getJSONObject(type).optInt("referenced"));
            }

            counters.put("sound.acrossScenes", data("sounds").optInt("acrossScenes"));

            // The windows and contexts a scene opened and did not close (names of the contexts as the windows command)
            JSONArray contexts = data("windows").optJSONArray("contexts");
            if (contexts != null) {
                counters.put("windows.contexts", contexts.length());
                for (int i = 0; i < contexts.length(); ++i) {
                    JSONObject context = contexts.getJSONObject(i);
                    JSONArray windows = context.optJSONArray("windows");
                    counters.merge("windows." + context.optString("name") + ".windows",
                            windows == null ? 0 : windows.length(), Integer::sum);
                }
            }
            return counters;
        } finally {
            engine.exit();
        }
    }

    private JSONObject data(String command) {
        CommandResult result = engine.execute(command);
        if (!result.isSuccess())
            throw new IllegalStateException("The command " + command + " failed: " + result.getMessage());
        JSONObject data = result.getData();
        return data == null ? new JSONObject() : data;
    }

    /** @throws AssertionError naming every counter that changed since the snapshot */
    public void assertNoLeak(Map<String, Integer> before) {
        Map<String, Integer> after = leakSnapshot();
        TreeSet<String> keys = new TreeSet<>(before.keySet());
        keys.addAll(after.keySet());
        List<String> changes = keys.stream()
                .filter(key -> !before.getOrDefault(key, 0).equals(after.getOrDefault(key, 0)))
                .map(key -> key + " " + before.getOrDefault(key, 0) + "->" + after.getOrDefault(key, 0))
                .collect(Collectors.toList());
        if (!changes.isEmpty()) {
            // The wait of toEmptyScene ended before the places given back were free: said, not taken for a leak alone
            int pending = engine.pendingSVGReleases();
            String waiting = pending == 0 ? ""
                    : " (" + pending + " places of SVG images given back still not free after the wait of toEmptyScene)";
            throw new AssertionError("Leak: " + String.join(", ", changes) + waiting);
        }
    }
}
