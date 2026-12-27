package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The screen of a hidden window said unplugged, while it is still there: the window leaves it for the primary one, which
// may be the same. GLFW is told nothing: only what the engine does of its callback is checked
@MightySceneTest(config = UnpluggedMonitorGLTest.Config.class)
class UnpluggedMonitorGLTest {
    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            return new EngineConfig()
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .setWindowSize(320, 180);
        }
    }

    @AfterEach
    void tearDown(SceneRunner runner) {
        window(runner).setDisplay(new DisplaySettings().setWindowedSize(320, 180));
        runner.frames(2);
    }

    private static WindowContext window(SceneRunner runner) {
        return runner.engine().engine().contexts().requireMainWindow();
    }

    @Test
    void theWindowGoesToThePrimaryMonitorInItsMode(SceneRunner runner) {
        List<MonitorInfo> monitors = Monitors.List();
        MonitorInfo used = monitors.get(monitors.size() - 1);
        MonitorInfo primary = WindowScreens.Primary(monitors);
        WindowContext window = window(runner);
        window.setDisplay(window.getDisplay().setMode(EWindowMode.BORDERLESS).setMonitor(used));
        assertEquals(used.getHandle(), window.getWindow().screen());

        runner.engine().engine().contexts().screens().changed(used.getHandle(), false, List.of(primary));
        // Nothing keeps the screen, even before the next frame
        assertNull(window.getDisplay().getMonitor());
        assertNull(window.getWindow().getInfo().getMonitor());
        runner.frames(2);
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        assertEquals(primary.getHandle(), window.getWindow().screen());
        assertEquals(primary.getWidth(), window.getWindow().getInfo().getSizeCopy().x);
        assertEquals(primary.getHeight(), window.getWindow().getInfo().getSizeCopy().y);
        int[] x = new int[1], y = new int[1];
        glfwGetWindowPos(window.getWindow().getInfo().getWindowId(), x, y);
        assertEquals(primary.getX(), x[0]);
        assertEquals(primary.getY(), y[0]);
    }

    @Test
    void aWindowStillVisibleStaysWhereItIs(SceneRunner runner) {
        List<MonitorInfo> monitors = Monitors.List();
        WindowContext window = window(runner);
        long id = window.getWindow().getInfo().getWindowId();
        int[] before = new int[2], after = new int[2];
        MonitorInfo primary = WindowScreens.Primary(monitors);
        glfwSetWindowPos(id, primary.getWorkX() + 5, primary.getWorkY() + 50);
        glfwGetWindowPos(id, new int[1], before);

        runner.engine().engine().contexts().screens().changed(window.getWindow().screen(), false, List.of(primary));
        runner.frames(2);
        glfwGetWindowPos(id, new int[1], after);
        assertEquals(before[0], after[0]);
        assertEquals(EWindowMode.WINDOWED, window.getDisplay().getMode());
    }

    // The only screen turned off, then on: the window waits for it, a change of its display included
    @Test
    void theWindowWaitsForAScreenWhenNoneIsLeft(SceneRunner runner) {
        List<MonitorInfo> monitors = Monitors.List();
        MonitorInfo primary = WindowScreens.Primary(monitors);
        WindowContext window = window(runner);
        WindowScreens screens = runner.engine().engine().contexts().screens();
        window.setWindowMode(EWindowMode.BORDERLESS);
        screens.changed(window.getWindow().screen(), false, List.of());
        assertEquals(0, window.getWindow().screen());
        runner.frames(2);

        screens.changed(primary.getHandle(), true, List.of(primary));
        assertEquals(primary.getHandle(), window.getWindow().screen());
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        runner.frames(2);
        assertEquals(primary.getWidth(), window.getWindow().getInfo().getSizeCopy().x);
    }
}
