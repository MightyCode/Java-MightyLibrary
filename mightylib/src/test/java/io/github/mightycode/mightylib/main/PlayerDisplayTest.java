package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.MonitorSelectors;
import io.github.mightycode.mightylib.main.monitors.MonitorsTestAccess;
import io.github.mightycode.mightylib.main.monitors.VideoMode;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import org.joml.Vector2i;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static io.github.mightycode.mightylib.main.EWindowMode.*;
import static org.junit.jupiter.api.Assertions.*;

// The display composed from the options of the player, on screens that do not exist: neither GLFW nor window
class PlayerDisplayTest {
    private static final String SCREEN = EngineOptionKeys.SCREEN_VALUE, AUTO = EngineOptionKeys.AUTO_MONITOR;
    private static final MonitorInfo MAIN = MonitorsTestAccess.create(0, 1, "DELL", true, 0, 0,
            new VideoMode(1280, 720, 60), new VideoMode(1920, 1080, 60), new VideoMode(1920, 1080, 144));
    private static final MonitorInfo SIDE = MonitorsTestAccess.create(1, 2, "DELL", false, 1920, 0,
            new VideoMode(1024, 768, 75), new VideoMode(1280, 720, 60), new VideoMode(1280, 1024, 60));
    private static final MonitorInfo BARE = MonitorsTestAccess.create(2, 3, "TV", false, 3200, 0);

    @TempDir
    Path resources;
    @TempDir
    Path player;

    private Engine engine;
    private Runnable leave;

    @AfterEach
    void tearDown() {
        System.clearProperty(MonitorSelectors.PROPERTY);
        System.clearProperty(EngineConfig.PLAYER_DISPLAY_PROPERTY);
        if (engine != null)
            stop();
    }

    private static DisplaySettings compose(EWindowMode mode, String resolution, String rate, MonitorInfo screen) {
        DisplaySettings base = new DisplaySettings().setWindowedSize(640, 360).setResizable(true)
                .setResolution(800, 600).setRefreshRate(30);
        return PlayerDisplay.Compose(base, new PlayerDisplay.Values(mode, AUTO, resolution, rate, true), screen);
    }

    @Test
    void theValuesReplaceThoseOfTheBaseInEachMode() {
        for (EWindowMode mode : EWindowMode.values()) {
            DisplaySettings display = compose(mode, "1920x1080", "144", MAIN);
            assertEquals(mode, display.getMode());
            assertTrue(display.isVsync());
            assertSame(MAIN, display.getMonitor());
            // Kept in the modes where they do not count
            assertEquals(new Vector2i(1920, 1080), display.getResolution());
            assertEquals(144, display.getRefreshRate());
            // What no option says stays
            assertEquals(new Vector2i(640, 360), display.getWindowedSize());
            assertTrue(display.isResizable());
        }
    }

    @Test
    void whatTheScreenDoesNotHaveGivesItsOwn() {
        DisplaySettings screen = compose(FULLSCREEN, SCREEN, SCREEN, MAIN);
        assertNull(screen.getResolution());
        assertEquals(0, screen.getRefreshRate());

        // The rate is one of the current resolution of the screen, then
        DisplaySettings absent = compose(FULLSCREEN, "1024x768", "144", MAIN);
        assertNull(absent.getResolution());
        assertEquals(144, absent.getRefreshRate());
        assertEquals(0, compose(FULLSCREEN, "1280x720", "144", MAIN).getRefreshRate());
        assertNull(compose(FULLSCREEN, "large", "fast", MAIN).getResolution());

        // A screen that lists no mode, no screen at all
        assertNull(compose(FULLSCREEN, "1920x1080", "60", BARE).getResolution());
        assertNull(compose(FULLSCREEN, "1920x1080", "60", null).getMonitor());
    }

    @Test
    void theChoicesOfAScreen() {
        assertEquals(List.of(SCREEN, "1920x1080", "1280x720"), PlayerDisplay.Resolutions(MAIN));
        assertEquals(List.of(SCREEN, "1280x1024", "1280x720", "1024x768"), PlayerDisplay.Resolutions(SIDE));
        assertEquals(List.of(SCREEN), PlayerDisplay.Resolutions(null));
        assertEquals(List.of(SCREEN, "144", "60"), PlayerDisplay.RefreshRates(MAIN, SCREEN));
        assertEquals(List.of(SCREEN, "60"), PlayerDisplay.RefreshRates(MAIN, "1280x720"));
        assertEquals(List.of(SCREEN), PlayerDisplay.RefreshRates(null, "1280x720"));
    }

    @Test
    void theScreensOfTheSameNameAreNumbered() {
        List<MonitorInfo> monitors = List.of(MAIN, SIDE, BARE);
        assertEquals(List.of("DELL", "DELL (2)", "TV"), PlayerDisplay.Names(monitors));
        assertSame(MAIN, PlayerDisplay.Named("DELL", monitors));
        assertSame(SIDE, PlayerDisplay.Named("DELL (2)", monitors));
        assertNull(PlayerDisplay.Named("HP", monitors));
    }

    @Test
    void onlyWhatCountsInTheModeMovesTheWindow() {
        DisplaySettings windowed = compose(WINDOWED, SCREEN, SCREEN, MAIN);
        assertTrue(PlayerDisplay.IsSamePlace(windowed, windowed.copy().setResolution(1280, 720).setVsync(false)));
        assertFalse(PlayerDisplay.IsSamePlace(windowed, windowed.copy().setWindowedSize(800, 600)));
        assertFalse(PlayerDisplay.IsSamePlace(windowed, windowed.copy().setMode(BORDERLESS)));

        DisplaySettings borderless = windowed.copy().setMode(BORDERLESS);
        assertTrue(PlayerDisplay.IsSamePlace(borderless, borderless.copy().setWindowedSize(800, 600)
                .setRefreshRate(144)));

        DisplaySettings fullscreen = windowed.copy().setMode(FULLSCREEN);
        assertTrue(PlayerDisplay.IsSamePlace(fullscreen, fullscreen.copy().setWindowedSize(800, 600)));
        assertFalse(PlayerDisplay.IsSamePlace(fullscreen, fullscreen.copy().setResolution(1280, 720)));
        assertFalse(PlayerDisplay.IsSamePlace(fullscreen, fullscreen.copy().setRefreshRate(144)));
    }

    // ---- In an engine without window, its screens given by the test ----

    private EngineOptions start(EngineConfig config, MonitorInfo... connected) {
        engine = HeadlessEngineTestAccess.start(config.setPlayerDataFolder(player.toString()).setStrictResources(true),
                resources, false);
        leave = HeadlessEngineTestAccess.enter(engine);
        engine.contexts().screens().changed(1, true, List.of(connected));
        return engine.options();
    }

    private void stop() {
        leave.run();
        HeadlessEngineTestAccess.shutdown(engine);
        engine = null;
    }

    private MonitorInfo launchScreen() {
        return engine.playerDisplay().launch(engine.config().getDisplay()).getMonitor();
    }

    @SuppressWarnings("unchecked") // Every option of this test is a text
    private List<String> choices(Option<String> option) {
        return (List<String>) (List<?>) option.type().completions(engine.options());
    }

    @Test
    void theDefaultsAreTheDisplayOfTheProject() {
        EngineOptions options = start(new EngineConfig().setDisplay(new DisplaySettings(BORDERLESS)
                .setResolution(1280, 720).setRefreshRate(60).setVsync(true)), MAIN, SIDE);
        assertEquals(BORDERLESS, options.get(EngineOptionKeys.DISPLAY_MODE));
        assertEquals("1280x720", options.get(EngineOptionKeys.DISPLAY_RESOLUTION));
        assertEquals("60", options.get(EngineOptionKeys.DISPLAY_REFRESH_RATE));
        assertTrue(options.get(EngineOptionKeys.VSYNC));
        assertTrue(PlayerDisplay.OPTIONS.stream().allMatch(options::isDefault));
        assertSame(MAIN, launchScreen());

        // The project chooses the screen of auto
        stop();
        start(new EngineConfig().setMonitorSelector(MonitorSelectors.Secondary()), MAIN, SIDE);
        assertSame(SIDE, launchScreen());
    }

    @Test
    void theChoicesFollowTheScreenAndTheResolutionChosen() {
        EngineOptions options = start(new EngineConfig(), MAIN, SIDE);
        assertEquals(List.of(AUTO, "DELL", "DELL (2)"), choices(EngineOptionKeys.DISPLAY_MONITOR));
        assertTrue(choices(EngineOptionKeys.DISPLAY_RESOLUTION).contains("1920x1080"));

        options.set(EngineOptionKeys.DISPLAY_MONITOR, "DELL (2)");
        assertFalse(choices(EngineOptionKeys.DISPLAY_RESOLUTION).contains("1920x1080"));
        options.set(EngineOptionKeys.DISPLAY_RESOLUTION, "1024x768");
        assertEquals(List.of(SCREEN, "75"), choices(EngineOptionKeys.DISPLAY_REFRESH_RATE));
        assertThrows(IllegalArgumentException.class, () -> options.set(EngineOptionKeys.DISPLAY_MONITOR, "HP"));

        // For the values given, whatever the ones applied: a player who chooses another screen
        IOptionValues chosen = new IOptionValues() {
            @Override
            @SuppressWarnings("unchecked") // Both options are texts
            public <T> T get(Option<T> option) {
                if (option.equals(EngineOptionKeys.DISPLAY_MONITOR))
                    return (T) "DELL";
                return option.equals(EngineOptionKeys.DISPLAY_RESOLUTION) ? (T) "1920x1080" : options.get(option);
            }
        };
        assertTrue(EngineOptionKeys.DISPLAY_RESOLUTION.type().completions(chosen).contains("1920x1080"));
        assertEquals(PlayerDisplay.RefreshRates(MAIN, "1920x1080"),
                EngineOptionKeys.DISPLAY_REFRESH_RATE.type().completions(chosen));

        // Unplugged, then the lists of what is left
        engine.contexts().screens().changed(2, false, List.of(MAIN));
        assertEquals(List.of(AUTO, "DELL"), choices(EngineOptionKeys.DISPLAY_MONITOR));
        assertSame(MAIN, launchScreen());
    }

    @Test
    void theLaunchOptionWinsUntilThePlayerChoosesAScreen() throws IOException {
        Path file = playerFile("{\"display.vsync\": true}");
        System.setProperty(MonitorSelectors.PROPERTY, "TV");
        EngineConfig config = new EngineConfig().setMonitorSelector(MonitorSelectors.Secondary());
        EngineOptions options = start(config, MAIN, SIDE, BARE);
        assertSame(BARE, launchScreen(), "neither the screen of the project nor the primary one");
        assertEquals(AUTO, options.get(EngineOptionKeys.DISPLAY_MONITOR));

        options.set(EngineOptionKeys.DISPLAY_MONITOR, "DELL");
        assertSame(MAIN, launchScreen());
        options.revert();
        assertSame(BARE, launchScreen());
        stop();
        assertFalse(Files.readString(file).contains("monitor"));
    }

    private Path playerFile(String json) throws IOException {
        Files.createDirectories(player.resolve("options/machine"));
        return Files.writeString(player.resolve("options/machine/mightylib.json"), json);
    }

    // As the effects will read it: otherwise the screen would change twice at the start
    @Test
    void aResolutionTheScreenHasNoMoreOpensInTheOneOfTheProject() {
        EngineOptions options = start(new EngineConfig().setDisplay(new DisplaySettings(FULLSCREEN)
                .setResolution(1280, 720).setRefreshRate(60)), MAIN, SIDE);
        options.set(EngineOptionKeys.DISPLAY_RESOLUTION, "1920x1080");
        options.set(EngineOptionKeys.DISPLAY_REFRESH_RATE, "144");
        engine.contexts().screens().changed(1, false, List.of(SIDE));
        DisplaySettings display = engine.playerDisplay().launch(engine.config().getDisplay());
        assertEquals(new Vector2i(1280, 720), display.getResolution());
        assertEquals(60, display.getRefreshRate());
    }

    // Where Alt+Enter goes: a mode only tried may show nothing
    @Test
    void theLastFullscreenModeIsOneThatWasKept() {
        EngineOptions options = start(new EngineConfig(), MAIN);
        PlayerDisplay display = engine.playerDisplay();
        assertEquals(BORDERLESS, display.lastFullscreen());
        options.set(EngineOptionKeys.DISPLAY_MODE, FULLSCREEN);
        display.update();
        assertEquals(BORDERLESS, display.lastFullscreen());
        options.revert();
        display.update();
        assertEquals(BORDERLESS, display.lastFullscreen());

        options.set(EngineOptionKeys.DISPLAY_MODE, FULLSCREEN);
        options.confirm();
        display.update();
        options.set(EngineOptionKeys.DISPLAY_MODE, WINDOWED);
        options.confirm();
        display.update();
        assertEquals(FULLSCREEN, display.lastFullscreen());
    }

    @Test
    void aFixedDisplayHasNoOption() {
        EngineOptions options = start(new EngineConfig().setPlayerDisplay(false), MAIN);
        assertNull(engine.playerDisplay());
        assertFalse(options.pages().contains(EngineOptionKeys.DISPLAY_PAGE));
        assertThrows(IllegalArgumentException.class, () -> options.get(EngineOptionKeys.DISPLAY_MODE));
        assertEquals(List.of(AUTO), choices(EngineOptionKeys.DISPLAY_MONITOR));
    }

    // A reproducible run: neither the values of the player nor a change of this run
    @Test
    void theLaunchOptionOffForgetsWhatThePlayerChose() throws IOException {
        EngineOptions options = start(new EngineConfig(), MAIN);
        options.set(EngineOptionKeys.DISPLAY_MODE, FULLSCREEN);
        options.confirm();
        stop();
        Path file = player.resolve("options/machine/mightylib.json");
        String kept = Files.readString(file);
        assertTrue(kept.contains("fullscreen"));

        System.setProperty(EngineConfig.PLAYER_DISPLAY_PROPERTY, "off");
        options = start(new EngineConfig(), MAIN);
        assertEquals(WINDOWED, options.get(EngineOptionKeys.DISPLAY_MODE));
        options.set(EngineOptionKeys.DISPLAY_MODE, BORDERLESS);
        options.set(EngineOptionKeys.GAMMA, 1.5f);
        options.confirm();
        assertEquals(BORDERLESS, options.get(EngineOptionKeys.DISPLAY_MODE));
        stop();
        assertTrue(Files.readString(file).contains("fullscreen"));
        assertTrue(Files.readString(file).contains("gamma"));

        System.setProperty(EngineConfig.PLAYER_DISPLAY_PROPERTY, "no");
        assertEquals(FULLSCREEN, start(new EngineConfig(), MAIN).get(EngineOptionKeys.DISPLAY_MODE));
    }
}
