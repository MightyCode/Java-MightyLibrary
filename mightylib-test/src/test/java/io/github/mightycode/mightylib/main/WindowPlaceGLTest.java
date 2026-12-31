package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.joml.Vector2i;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.lwjgl.glfw.GLFW.*;

// The place of a hidden window, moved and resized as a player does. The engine of the kit forgets it: the tests keep it
// with a display of the player of their own
@MightySceneTest(config = WindowPlaceGLTest.Config.class)
class WindowPlaceGLTest {
    private static final Vector2i SIZE = new Vector2i(400, 240);

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .setDisplay(new DisplaySettings().setWindowedSize(320, 180).setResizable(true));
        }
    }

    private SceneRunner runner;
    private Engine engine;
    private WindowContext window;
    private long id;
    private Vector2i moved;

    @BeforeEach
    void setUp(SceneRunner runner) {
        this.runner = runner;
        engine = runner.engine().engine();
        window = engine.contexts().requireMainWindow();
        window.setDisplay(engine.config().getDisplay());
        id = window.getWindow().getInfo().getWindowId();
        MonitorInfo primary = WindowScreens.Primary(Monitors.List());
        moved = new Vector2i(primary.getWorkX() + 60, primary.getWorkY() + 70);
        glfwSetWindowSize(id, SIZE.x, SIZE.y);
        glfwSetWindowPos(id, moved.x, moved.y);
        runner.frames(1);
    }

    private Vector2i position() {
        int[] x = new int[1], y = new int[1];
        glfwGetWindowPos(id, x, y);
        return new Vector2i(x[0], y[0]);
    }

    private Vector2i size() {
        int[] width = new int[1], height = new int[1];
        glfwGetWindowSize(id, width, height);
        return new Vector2i(width[0], height[0]);
    }

    @Test
    void theWindowComesBackWhereThePlayerPutIt() {
        window.setWindowMode(EWindowMode.BORDERLESS);
        assertNotEquals(SIZE, size());
        window.setWindowMode(EWindowMode.WINDOWED);
        assertEquals(moved, position());
        assertEquals(SIZE, size());

        // An option that does not move it neither gives it its first size back
        engine.options().set(EngineOptionKeys.VSYNC, true);
        assertEquals(SIZE, size());
        engine.options().reset(EngineOptionKeys.VSYNC);
        // The virtual size is the one of the project
        assertEquals(new Vector2i(320, 180), window.getWindow().getInfo().getVirtualSizeCopy());
    }

    @Test
    void thePlaceIsKeptForTheNextRun() {
        PlayerDisplay display = new PlayerDisplay(engine, false);
        display.savePlace(window);
        PlayerDisplay next = new PlayerDisplay(engine, false);
        DisplaySettings launched = next.launch(engine.config().getDisplay());
        assertEquals(moved, next.launchPosition());
        assertEquals(SIZE, launched.getWindowedSize());

        // The size and the place of the window stay those of its windowed mode in another one
        window.setWindowMode(EWindowMode.BORDERLESS);
        display.savePlace(window);
        next = new PlayerDisplay(engine, false);
        assertEquals(SIZE, next.launch(engine.config().getDisplay()).getWindowedSize());
        assertEquals(moved, next.launchPosition());

        PlayerDisplay forgotten = new PlayerDisplay(engine, true);
        assertEquals(new Vector2i(320, 180), forgotten.launch(engine.config().getDisplay()).getWindowedSize());
        assertNull(forgotten.launchPosition());
    }

    // As the player does; without window manager (the CI) nothing is maximized
    private void maximize() {
        glfwMaximizeWindow(id);
        runner.frames(2);
        assumeTrue(isMaximized(id), "no window can be maximized here");
        assertNotEquals(SIZE, size());
    }

    private static boolean isMaximized(long window) {
        return glfwGetWindowAttrib(window, GLFW_MAXIMIZED) == GLFW_TRUE;
    }

    @Test
    void aMaximizedWindowIsKeptForTheNextRunWithThePlaceItGoesBackTo() {
        maximize();
        PlayerDisplay display = new PlayerDisplay(engine, false);
        display.savePlace(window);
        PlayerDisplay next = new PlayerDisplay(engine, false);
        DisplaySettings launched = next.launch(engine.config().getDisplay());
        assertTrue(next.launchMaximized());
        assertEquals(moved, next.launchPosition());
        assertEquals(SIZE, launched.getWindowedSize());

        // The window of the next run
        WindowCreationInfo info = new WindowConfig("next").setPosition(next.launchPosition()).setMaximized(true)
                .toCreationInfo(0, launched, EScaleMode.FIT, ESurfaceResolution.VIRTUAL, new Icon[0]);
        Window created = new Window(info, engine);
        GLContext previous = GLContext.currentOrNull();
        created.createNewWindow(engine.contexts().rootGLContext());
        try {
            long createdId = created.getInfo().getWindowId();
            assertTrue(isMaximized(createdId));
            assertEquals(size(), created.getInfo().getSizeCopy());
            created.readPlace();
            assertTrue(created.isWindowedMaximized());
            assertEquals(moved, created.windowedPosition());
            assertEquals(SIZE, created.getDisplay().getWindowedSize());

            // Restored by the player
            glfwRestoreWindow(createdId);
            glfwHideWindow(createdId);
            created.readPlace();
            assertFalse(created.isWindowedMaximized());
            assertEquals(moved, created.windowedPosition());
            assertEquals(SIZE, created.getDisplay().getWindowedSize());
        } finally {
            created.destroyWindow();
            previous.makeCurrent();
        }
    }

    @Test
    void aMaximizedWindowComesBackMaximizedFromAnotherMode() {
        maximize();
        Vector2i maximized = size();
        window.setWindowMode(EWindowMode.BORDERLESS);
        assertFalse(isMaximized(id));
        window.setWindowMode(EWindowMode.WINDOWED);
        assertTrue(isMaximized(id));
        assertEquals(maximized, size());
        // Its own settings given back change nothing
        window.setDisplay(window.getDisplay());
        assertTrue(isMaximized(id));
        assertEquals(SIZE, window.getDisplay().getWindowedSize());

        // Another size: the window is shown with it
        window.setDisplay(window.getDisplay().setWindowedSize(500, 300));
        assertFalse(isMaximized(id));
        assertEquals(new Vector2i(500, 300), size());
        assertEquals(moved, position());
    }

    @Test
    void aScreenChosenCentersTheWindowOnIt() {
        // The first effect: what is chosen before the window is open moves nothing
        PlayerDisplay display = engine.playerDisplay();
        display.apply();
        assertEquals(moved, position());

        String chosen = PlayerDisplay.Names(Monitors.List()).get(0);
        engine.options().set(EngineOptionKeys.DISPLAY_MONITOR, chosen);
        assertNotEquals(moved, position());
        assertEquals(SIZE, size());
        engine.options().revert();
        assertEquals(EWindowMode.WINDOWED, window.getDisplay().getMode());
    }
}
