package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.ESurfaceResolution;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.TemplateSceneLoading;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;

/**
 * What the window shows from a scene to the next one: the last image of the first, then the loading scene if the
 * loading lasts longer than its delay (0.25 s, at least 0.3 s once displayed), then the new scene. Each scene fills
 * its image with a color; what they load is held by a gate of the test. The kit checks that the surfaces kept are
 * given back.
 */
@MightySceneTest(config = SceneTransitionGLTest.Config.class, sources = "src/test/resources/late-loading")
class SceneTransitionGLTest {
    private static final int RED = 0xFF0000, GREEN = 0x00FF00, BLUE = 0x0000FF, YELLOW = 0xFFFF00, GRAY = 0x808080;
    private static final double DELAY = 0.25, MINIMUM = 0.3;
    // A tick of the engine, and the rounding of the times
    private static final double TICK = 1.0 / 60, MARGIN = TICK * 1.5;

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new SceneRunnerTest.Config().get()
                    .setResourcesLoadingMethod(new Resources.BatchResourcesMethod("latestart"))
                    .addPlugin(new Gates());
        }
    }

    static final class Gates implements IPlugin {
        @Override
        public String namespace() {
            return "kitgates";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().add(new GateLoader());
        }
    }

    // A resource that a worker loads as long as the test does not open it
    static final class Gate extends DataType {
        private final CountDownLatch opened = new CountDownLatch(1);

        Gate(String name) {
            super(TYPE_SET_UP.THREAD_CONTEXT, name);
            setPreloaded();
        }

        void open() {
            opened.countDown();
        }

        @Override
        public boolean hasSource() {
            return false;
        }

        @Override
        protected boolean internLoad() {
            try {
                return opened.await(20, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }

        @Override
        protected void internUnload() {}
    }

    // The gates are made by the code only
    static final class GateLoader extends ResourceLoader {
        @Override
        public Class<? extends DataType> getType() { return Gate.class; }

        @Override
        public String getResourceNameType() { return "Gate"; }

        @Override
        public void create(Map<String, DataType> data) {}

        @Override
        public void fileDetected(Map<String, DataType> data, String currentPath, String name) {}

        @Override
        public String filterFile(String path) { return null; }

        @Override
        protected void initWithFile(DataType dataType) {}
    }

    private static Color4f color(int rgb) {
        return new Color4f((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f, 1f);
    }

    static final class ColorLoading extends TemplateSceneLoading {
        private final int color;
        int updates;

        ColorLoading(int color) {
            this.color = color;
        }

        @Override
        public void update() {
            super.update();
            ++updates;
        }

        @Override
        public void display() {
            setVirtualScene();
            setClearColor(color(color));
            clear();
            setAndDisplayRealScene();
        }
    }

    // A color on its whole image; its loading waits for its gate, if it has one
    static class ColorScene extends Scene {
        private static int made;

        private final int color;
        private final Supplier<TemplateSceneLoading> loading;
        final Gate gate;
        // Leaves the window itself without surface
        boolean drawsInTheWindow;
        String batch;

        ColorScene(int color, boolean gated, Supplier<TemplateSceneLoading> loading) {
            this.color = color;
            this.loading = loading;
            gate = gated ? new Gate("gate" + ++made) : null;
        }

        @Override
        protected String[] getInvolvedBatch() {
            return batch == null ? new String[0] : new String[]{batch};
        }

        @Override
        protected TemplateSceneLoading createLoadingScene(String[] args) {
            return loading.get();
        }

        @Override
        public void init(String[] args) {
            if (gate != null)
                resources().addPreLoadedResource(gate);
        }

        @Override
        public void display() {
            if (!drawsInTheWindow)
                setVirtualScene();
            setClearColor(color(color));
            clear();
            if (!drawsInTheWindow)
                setAndDisplayRealScene();
        }

        // A menu over it, gray, whose only entry changes the scene
        void openMenu(Supplier<ColorScene> next) {
            screens().open(new MenuScreen().add("Go", () -> sceneManager().setNewScene(next.get(), new String[0])))
                    .setVeil(color(GRAY));
        }

        @Override
        public void release() {
            if (gate != null) {
                gate.open();
                resources().deleteResource(gate);
            }
        }
    }

    private static ColorScene scene(int color, boolean gated) {
        return new ColorScene(color, gated, () -> new ColorLoading(BLUE));
    }

    private static <T extends Scene> T make(SceneRunner runner, Supplier<T> scene) {
        runner.start(scene);
        runner.ticks(1);
        @SuppressWarnings("unchecked")
        T current = (T) runner.scene();
        return current;
    }

    // Loaded and displayed
    private static ColorScene displayed(SceneRunner runner, Supplier<ColorScene> scene) {
        ColorScene shown = make(runner, scene);
        runner.untilLoaded().frames(2);
        return shown;
    }

    // The color of the middle of the window now
    private static int shown(SceneRunner runner) {
        CapturedImage image = runner.capture();
        return image.rgb(image.width() / 2, image.height() / 2);
    }

    // Ticks and frames until the window shows another color than this one; the time that took
    private static double secondsShowing(SceneRunner runner, int color, int expectedNext) {
        double start = runner.engine().time();
        int now = shown(runner);
        while (now == color) {
            assertTrue(runner.engine().time() - start < 5, "still " + Integer.toHexString(color));
            runner.frames(1);
            now = shown(runner);
        }
        assertEquals(Integer.toHexString(expectedNext), Integer.toHexString(now));
        return runner.engine().time() - start;
    }

    // Nothing to wait for: from an image to the other, the loading scene never displayed
    @Test
    void aShortLoadingShowsNoLoadingScene(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        make(runner, () -> scene(GREEN, false));
        assertTrue(secondsShowing(runner, RED, GREEN) < DELAY);
    }

    @Test
    void aLongLoadingShowsItsLoadingSceneAfterTheDelay(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        ColorLoading loading = runner.engine().supply(() -> new ColorLoading(BLUE));
        ColorScene next = make(runner, () -> new ColorScene(GREEN, true, () -> loading));
        assertEquals(DELAY, secondsShowing(runner, RED, BLUE), MARGIN);
        assertTrue(loading.updates > 5, "updated before it is displayed");
        runner.frames(40);
        assertEquals(BLUE, shown(runner), "as long as the scene loads");

        next.gate.open();
        assertTrue(secondsShowing(runner, BLUE, GREEN) < MINIMUM, "displayed for longer than its minimum already");
    }

    // The scene is ready right after the loading scene is displayed: it stays its minimum time
    @Test
    void theLoadingSceneStaysItsMinimumTime(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        ColorScene next = make(runner, () -> scene(GREEN, true));
        secondsShowing(runner, RED, BLUE);
        next.gate.open();
        assertEquals(MINIMUM, secondsShowing(runner, BLUE, GREEN), MARGIN * 2);
    }

    // The times of the loading scene win over those of the configuration
    @Test
    void aLoadingSceneSetsItsOwnTimes(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        ColorScene next = make(runner, () -> new ColorScene(GREEN, true, () -> {
            ColorLoading loading = new ColorLoading(BLUE);
            loading.setLoadingScreenDelay(0f);
            loading.setLoadingScreenMinimumTime(0f);
            return loading;
        }));
        assertEquals(BLUE, shown(runner));
        next.gate.open();
        assertTrue(secondsShowing(runner, BLUE, GREEN) < MINIMUM);
    }

    @Test
    void withoutLoadingSceneTheLastImageStaysUntilTheSceneIsReady(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        ColorScene next = make(runner, () -> new ColorScene(GREEN, true, () -> null));
        runner.frames(60);
        assertEquals(RED, shown(runner));
        next.gate.open();
        secondsShowing(runner, RED, GREEN);
    }

    // The entry closes its menu: only once the scene is left, or the scene alone would be shown while the next one loads
    @Test
    void theMenuThatChangesTheSceneStaysInTheLastImage(SceneRunner runner) {
        ColorScene menu = displayed(runner, () -> scene(RED, false));
        runner.engine().run(() -> menu.openMenu(() -> new ColorScene(GREEN, true, () -> null)));
        runner.frames(2);
        assertEquals(GRAY, corner(runner));

        runner.key(GLFW_KEY_ENTER, 1);
        for (int i = 0; i < 30; ++i) {
            runner.frames(1);
            assertEquals(GRAY, corner(runner), "frame " + i);
        }
        ColorScene next = (ColorScene) runner.scene();
        assertNotSame(menu, next);
        assertTrue(menu.screens().isEmpty(), "closed with its scene");
        next.gate.open();
        runner.untilLoaded().frames(2);
        assertEquals(GREEN, corner(runner));
    }

    // Away from the texts of a menu
    private static int corner(SceneRunner runner) { return runner.capture().rgb(5, 5); }

    // Nothing kept (as at the start of the program): the window at the color of its borders
    @Test
    void aSceneDrawnInTheWindowLeavesTheColorOfTheBorders(SceneRunner runner) {
        assertTrue(runner.execute("window border #808080").isSuccess());
        try {
            displayed(runner, () -> {
                ColorScene inWindow = scene(RED, false);
                inWindow.drawsInTheWindow = true;
                return inWindow;
            });
            assertEquals(RED, shown(runner));
            make(runner, () -> scene(GREEN, true));
            assertEquals(DELAY, secondsShowing(runner, GRAY, BLUE), MARGIN);
        } finally {
            runner.execute("window border #000000");
        }
    }

    // Placed as the window is now: the borders of the new shape around the same image
    @Test
    void theLastImageFollowsTheSizeOfTheWindow(SceneRunner runner) {
        Window window = displayed(runner, () -> scene(RED, false)).context().getWindow();
        Vector2i size = window.getInfo().getSizeCopy();
        make(runner, () -> new ColorScene(GREEN, true, () -> null));
        assertEquals(RED, runner.capture().rgb(2, size.y / 2), "no border");
        try {
            runner.engine().run(() -> window.setSize(size.x, size.y / 2));
            runner.frames(2);
            CapturedImage image = runner.capture();
            assertEquals(size.y / 2, image.height());
            assertEquals(RED, image.rgb(image.width() / 2, image.height() / 2));
            assertEquals(0x000000, image.rgb(2, image.height() / 2), "a border on the side");
        } finally {
            runner.engine().run(() -> window.setSize(size.x, size.y));
            runner.frames(2);
        }
    }

    // Virtual pixels of their own color on red, each in its block of window pixels
    private static final class PixelsScene extends Scene {
        static final int WIDTH = 240, HEIGHT = 135;

        // From the top left: the corners, and every other pixel of a row
        static int rgbAt(int x, int y) {
            if (y == 0 && x == 0)
                return GREEN;
            if (y == 0 && x == WIDTH - 1)
                return BLUE;
            if (y == HEIGHT - 1 && (x == 0 || x == WIDTH - 1))
                return YELLOW;
            return y == 50 && x % 2 == 1 ? GREEN : RED;
        }

        @Override
        public void display() {
            setVirtualScene();
            setClearColor(color(RED));
            clear();
            for (int y = 0; y < HEIGHT; ++y) {
                // The rows that hold something else
                if (y != 0 && y != 50 && y != HEIGHT - 1)
                    continue;
                for (int x = 0; x < WIDTH; ++x) {
                    if (rgbAt(x, y) == RED)
                        continue;
                    setScissor(x, HEIGHT - 1 - y, 1, 1);
                    setClearColor(color(rgbAt(x, y)));
                    clear();
                }
            }
            clearScissor();
            setAndDisplayRealScene();
        }

        // The image in blocks of this side in the middle of the window, black around
        static void assertShown(CapturedImage image, int side, String when) {
            int left = (image.width() - WIDTH * side) / 2, top = (image.height() - HEIGHT * side) / 2;
            for (int y = 0; y < image.height(); ++y) {
                for (int x = 0; x < image.width(); ++x) {
                    boolean in = x >= left && x < left + WIDTH * side && y >= top && y < top + HEIGHT * side;
                    int expected = in ? rgbAt((x - left) / side, (y - top) / side) : 0;
                    if (image.rgb(x, y) != expected)
                        fail(when + ", at " + x + "," + y + ": " + Integer.toHexString(image.rgb(x, y)) + " instead of "
                                + Integer.toHexString(expected));
                }
            }
        }
    }

    // A surface as fine as the window it was drawn for, the window another one since: the same image, at the scale and
    // at the place of the window now
    @Test
    void theLastImageOfAFineSurfaceFollowsTheWindow(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        WindowContext window = runner.scene().context();
        Vector2i size = window.getWindow().getInfo().getSizeCopy();
        EScaleMode mode = window.getWindow().getInfo().getScaleMode();
        Vector2i virtual = new Vector2i(window.getWindow().getInfo().getVirtualSizeRef());
        runner.engine().run(() -> window.getWindow().setVirtualSize(PixelsScene.WIDTH, PixelsScene.HEIGHT));
        window.setScaleMode(EScaleMode.INTEGER);
        try {
            // The blocks when the scene is left, then while the next one loads
            int[][] sides = {{2, 3}, {3, 2}, {2, 2}};
            for (int[] side : sides) {
                for (ESurfaceResolution resolution : ESurfaceResolution.values()) {
                    window.setSurfaceResolution(resolution);
                    resize(runner, window, side[0]);
                    make(runner, PixelsScene::new);
                    runner.untilLoaded().frames(2);
                    String when = resolution + ", " + side[0] + " then " + side[1];
                    PixelsScene.assertShown(runner.capture(), side[0], when + ": the scene");

                    ColorScene next = make(runner, () -> new ColorScene(GREEN, true, () -> null));
                    window.setSurfaceResolution(resolution == ESurfaceResolution.WINDOW ? ESurfaceResolution.VIRTUAL
                            : ESurfaceResolution.WINDOW);
                    resize(runner, window, side[1]);
                    PixelsScene.assertShown(runner.capture(), side[1], when + ": its last image");
                    next.gate.open();
                    runner.untilLoaded().frames(2);
                    assertEquals(GREEN, shown(runner));
                }
            }
        } finally {
            window.setSurfaceResolution(ESurfaceResolution.VIRTUAL);
            window.setScaleMode(mode);
            runner.engine().run(() -> {
                window.getWindow().setVirtualSize(virtual.x, virtual.y);
                window.getWindow().setSize(size.x, size.y);
            });
            runner.frames(2);
        }
    }

    // Room for blocks of this side and a border on each side
    private static void resize(SceneRunner runner, WindowContext window, int side) {
        runner.engine().run(() -> window.getWindow().setSize(PixelsScene.WIDTH * side + 40,
                PixelsScene.HEIGHT * side + 30));
        runner.frames(2);
    }

    // A scene left while it loads was never displayed: the image before it stays, and the delay starts again
    @Test
    void aSceneLeftWhileItLoadsKeepsTheImageOfThePreviousOne(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        make(runner, () -> scene(GREEN, true));
        runner.frames(10);
        assertEquals(RED, shown(runner));
        make(runner, () -> new ColorScene(YELLOW, true, () -> new ColorLoading(GRAY)));
        assertEquals(DELAY, secondsShowing(runner, RED, GRAY), MARGIN);
    }

    // Left once its loading scene was displayed: this one is the last image
    @Test
    void aSceneLeftAfterItsLoadingSceneWasDisplayedKeepsItsImage(SceneRunner runner) {
        displayed(runner, () -> scene(RED, false));
        make(runner, () -> scene(GREEN, true));
        secondsShowing(runner, RED, BLUE);
        ColorScene last = make(runner, () -> new ColorScene(YELLOW, true, () -> null));
        runner.frames(30);
        assertEquals(BLUE, shown(runner));
        last.gate.open();
        secondsShowing(runner, BLUE, YELLOW);
    }

    // Its shader goes with the batch of the scene left, not with the image it draws
    @Test
    void theLastImageKeepsTheFinalPassOfItsScene(SceneRunner runner) {
        displayed(runner, () -> {
            ColorScene inverted = scene(RED, false);
            inverted.batch = "latefinalpass";
            inverted.setFinalPassShader("lateFinalPass");
            return inverted;
        });
        runner.engine().loadUntilDone();
        int inverse = 0xFFFFFF - RED;
        assertEquals(Integer.toHexString(inverse), Integer.toHexString(shown(runner)));

        ColorScene next = make(runner, () -> new ColorScene(GREEN, true, () -> null));
        runner.frames(30);
        assertEquals(Integer.toHexString(inverse), Integer.toHexString(shown(runner)));
        next.gate.open();
        secondsShowing(runner, inverse, GREEN);
    }

    // Its shader is in no batch: its program never comes. The window showed nothing of the scene, nothing is kept, and
    // the program does not hold back the next scene
    @Test
    void aFinalPassThatNeverCameDoesNotHoldTheNextScene(SceneRunner runner) {
        displayed(runner, () -> {
            ColorScene scene = scene(RED, false);
            scene.setFinalPassShader("lateFinalPass");
            return scene;
        });
        int borders = shown(runner);
        assertNotEquals(RED, borders);

        make(runner, () -> new ColorScene(GREEN, false, () -> null));
        assertTrue(secondsShowing(runner, borders, GREEN) < DELAY);
    }

    @Test
    void aNegativeTimeIsRefused(SceneRunner runner) {
        EngineConfig config = new EngineConfig();
        assertThrows(IllegalArgumentException.class, () -> config.setLoadingScreenDelay(-0.1f));
        assertThrows(IllegalArgumentException.class, () -> config.setLoadingScreenMinimumTime(Float.NaN));
        assertEquals(0.25f, config.getLoadingScreenDelay());
        assertEquals(0.3f, config.getLoadingScreenMinimumTime());
        ColorLoading loading = runner.engine().supply(() -> new ColorLoading(BLUE));
        assertThrows(IllegalArgumentException.class, () -> loading.setLoadingScreenDelay(-1f));
        assertThrows(IllegalArgumentException.class, () -> loading.setLoadingScreenMinimumTime(-1f));
    }
}
