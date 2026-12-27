package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.test.MightySceneTest;
import io.github.mightycode.mightylib.test.SceneRunner;
import io.github.mightycode.mightylib.utils.ELogLevel;
import io.github.mightycode.mightylib.utils.ILogListener;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

// The display options on a hidden window: created as they say, changed once by a start, a reset or an undoing. Never in
// exclusive fullscreen, which would change the mode of the screen
@MightySceneTest(config = PlayerDisplayGLTest.Config.class)
class PlayerDisplayGLTest {
    // What was placed since the last clear, from the creation of the engine
    private static final List<String> PLACED = new ArrayList<>();
    private static final ILogListener PLACES = entry -> {
        if (entry.message().startsWith("Window \"display test") && entry.message().contains("\" : "))
            PLACED.add(entry.message());
    };

    static final class Config implements Supplier<EngineConfig> {
        @Override
        public EngineConfig get() {
            PLACED.clear();
            Logger.AddListener(PLACES);
            return new EngineConfig()
                    .setProjectName("display test")
                    .setResourcesFolder(Paths.get("target", "no-game-folder").toString())
                    .setWindowSize(320, 180)
                    // The kit shows the warnings only: the places are information
                    .setLogLevel(ELogLevel.INFO)
                    .addPlugin(new IPlugin() {
                        @Override
                        public String namespace() { return "display"; }

                        // As a player who chose it: the window of the project is windowed
                        @Override
                        public void register(EngineRegistry registry) {
                            registry.options().defaultValue(EngineOptionKeys.DISPLAY_MODE, EWindowMode.BORDERLESS);
                        }
                    });
        }
    }

    private static boolean startChecked;

    private WindowContext window;
    private EngineOptions options;

    @BeforeEach
    void setUp(SceneRunner runner) {
        window = runner.engine().engine().contexts().requireMainWindow();
        options = runner.engine().engine().options();
        // Once: the engine is the same for every test
        if (!startChecked) {
            startChecked = true;
            assertEquals(List.of(), PLACED, "the window was created as the options say, no effect changed it");
            assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        }
    }

    @AfterEach
    void tearDown(SceneRunner runner) {
        options.resetAll();
        options.confirm();
        runner.frames(1);
        PLACED.clear();
    }

    @Test
    void anOptionChangesTheWindowThenTheDelayUndoesIt(SceneRunner runner) {
        MonitorInfo screen = WindowScreens.Primary(Monitors.List());
        options.set(EngineOptionKeys.DISPLAY_MODE, EWindowMode.WINDOWED);
        assertEquals(EWindowMode.WINDOWED, window.getDisplay().getMode());
        assertEquals(320, window.getWindow().getInfo().getSizeCopy().x);
        assertEquals(1, PLACED.size());

        runner.frames(2);
        runner.engine().advance(EngineOptions.DEFAULT_CONFIRMATION_SECONDS + 1).step();
        assertEquals(EWindowMode.BORDERLESS, options.get(EngineOptionKeys.DISPLAY_MODE));
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        assertEquals(screen.getWidth(), window.getWindow().getInfo().getSizeCopy().x);
        assertEquals(2, PLACED.size());
    }

    // What does not count in the mode is kept for the others, without moving the window
    @Test
    void theVsyncAndTheResolutionDoNotMoveTheWindow() {
        List<String> resolutions = EngineOptionKeys.DISPLAY_RESOLUTION.type().completions(options);
        options.set(EngineOptionKeys.VSYNC, true);
        assertTrue(window.getDisplay().isVsync());
        assertEquals(List.of(), options.unconfirmed());
        options.set(EngineOptionKeys.DISPLAY_RESOLUTION, resolutions.get(resolutions.size() - 1));
        if (resolutions.size() > 1)
            assertNotNull(window.getDisplay().getResolution());
        options.resetPage(EngineOptionKeys.DISPLAY_PAGE);
        assertNull(window.getDisplay().getResolution());
        assertFalse(window.getDisplay().isVsync());
        assertEquals(List.of(), PLACED);
    }

    // The code of the game changes nothing of the options, and holds until one of them changes
    @Test
    void theDisplayOfTheGameHoldsUntilTheNextChange() {
        window.setDisplay(window.getDisplay().setMode(EWindowMode.WINDOWED));
        assertEquals(EWindowMode.BORDERLESS, options.get(EngineOptionKeys.DISPLAY_MODE));
        assertEquals(List.of(), options.unconfirmed());
        options.set(EngineOptionKeys.VSYNC, true);
        assertEquals(EWindowMode.BORDERLESS, window.getDisplay().getMode());
        assertEquals(2, PLACED.size());
    }

    private static final class Stage extends Scene {
        @Override
        public void display() {
            setVirtualScene();
            clear();
            setAndDisplayRealScene();
        }
    }

    // Both keys, down for two ticks then up
    private static void altEnter(SceneRunner runner, int alt) {
        runner.keyHold(alt).ticks(1);
        runner.keyHold(GLFW_KEY_ENTER).ticks(2);
        runner.keyRelease(GLFW_KEY_ENTER).keyRelease(alt).ticks(3);
    }

    private void assertMode(EWindowMode mode) {
        assertEquals(mode, options.get(EngineOptionKeys.DISPLAY_MODE));
        assertEquals(mode, window.getDisplay().getMode());
    }

    // The mode alone, kept at once; the menu open validates nothing
    @Test
    void altEnterChangesTheModeAndNothingElse(SceneRunner runner) {
        runner.start(Stage::new).untilLoaded();
        List<String> validated = new ArrayList<>();
        runner.scene().screens().open(new MenuScreen().add("Quit", () -> validated.add("quit")));
        runner.ticks(3);

        altEnter(runner, GLFW_KEY_LEFT_ALT);
        assertMode(EWindowMode.WINDOWED);
        assertEquals(List.of(), options.unconfirmed());
        altEnter(runner, GLFW_KEY_RIGHT_ALT);
        assertMode(EWindowMode.BORDERLESS);
        assertEquals(List.of(), options.unconfirmed());
        assertEquals(2, PLACED.size());
        assertEquals(List.of(), validated);

        runner.key(GLFW_KEY_ENTER, 1).ticks(3);
        assertEquals(List.of("quit"), validated, "Enter alone");
    }

    @Test
    void altEnterDoesNothingWhileAnOptionWaits(SceneRunner runner) {
        options.set(EngineOptionKeys.DISPLAY_MODE, EWindowMode.WINDOWED);
        altEnter(runner, GLFW_KEY_LEFT_ALT);
        assertMode(EWindowMode.WINDOWED);
        assertEquals(List.of(EngineOptionKeys.DISPLAY_MODE), options.unconfirmed());
        options.revert();
        assertMode(EWindowMode.BORDERLESS);
    }

    // Unplugged then plugged in again: another option does not send the window back there
    @Test
    void aScreenPluggedInAgainDoesNotTakeTheWindowBack(SceneRunner runner) {
        List<MonitorInfo> monitors = Monitors.List();
        List<String> names = EngineOptionKeys.DISPLAY_MONITOR.type().completions(options);
        options.set(EngineOptionKeys.DISPLAY_MONITOR, names.get(names.size() - 1));
        options.confirm();
        MonitorInfo chosen = window.getDisplay().getMonitor();
        MonitorInfo primary = WindowScreens.Primary(monitors);
        WindowScreens screens = runner.engine().engine().contexts().screens();
        screens.changed(chosen.getHandle(), false, List.of(primary));
        runner.frames(2);
        screens.changed(chosen.getHandle(), true, monitors);
        PLACED.clear();

        options.set(EngineOptionKeys.VSYNC, true);
        assertEquals(List.of(), PLACED);
        assertEquals(primary.getHandle(), window.getWindow().screen());
        assertEquals(names.get(names.size() - 1), options.get(EngineOptionKeys.DISPLAY_MONITOR));
        options.set(EngineOptionKeys.DISPLAY_MONITOR, EngineOptionKeys.AUTO_MONITOR);
        assertEquals(primary.getHandle(), window.getWindow().screen());
    }

    // The same when the name of the screen comes back by an undoing, while the screen is unplugged
    @Test
    void anUndoingDoesNotWaitForAScreenUnplugged(SceneRunner runner) {
        List<MonitorInfo> monitors = Monitors.List();
        MonitorInfo primary = WindowScreens.Primary(monitors);
        List<String> names = EngineOptionKeys.DISPLAY_MONITOR.type().completions(options);
        String last = names.get(names.size() - 1);
        options.set(EngineOptionKeys.DISPLAY_MONITOR, last);
        options.confirm();
        MonitorInfo chosen = window.getDisplay().getMonitor();
        WindowScreens screens = runner.engine().engine().contexts().screens();
        // Under one screen only, "unplugged" leaves none: the name is then absent all the same
        List<MonitorInfo> left = new ArrayList<>(monitors);
        left.remove(chosen);
        screens.changed(chosen.getHandle(), false, left);
        runner.frames(2);
        options.set(EngineOptionKeys.DISPLAY_MONITOR, EngineOptionKeys.AUTO_MONITOR);
        options.revert();
        assertEquals(last, options.get(EngineOptionKeys.DISPLAY_MONITOR));
        long screen = window.getWindow().screen();

        screens.changed(chosen.getHandle(), true, monitors);
        runner.frames(2);
        PLACED.clear();
        options.set(EngineOptionKeys.VSYNC, true);
        assertEquals(List.of(), PLACED);
        assertEquals(left.isEmpty() ? primary.getHandle() : screen, window.getWindow().screen());
    }

    // What the player did with the mouse is not undone by a change of the code that reads the display first
    @Test
    void theDisplayReadHasTheSizeGivenByThePlayer(SceneRunner runner) {
        window.setDisplay(window.getDisplay().setMode(EWindowMode.WINDOWED).setResizable(true));
        glfwSetWindowSize(window.getWindow().getInfo().getWindowId(), 400, 300);
        runner.frames(2);
        assertEquals(new Vector2i(400, 300), window.getDisplay().getWindowedSize());
        window.setDisplay(window.getDisplay().setMode(EWindowMode.BORDERLESS));
        window.setWindowMode(EWindowMode.WINDOWED);
        assertEquals(400, window.getWindow().getInfo().getSizeCopy().x);
        window.setDisplay(window.getDisplay().setMode(EWindowMode.BORDERLESS).setResizable(false)
                .setWindowedSize(320, 180));
    }
}
