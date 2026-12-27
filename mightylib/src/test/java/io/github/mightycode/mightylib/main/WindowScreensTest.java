package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.MonitorsTestAccess;
import org.junit.jupiter.api.Test;

import java.util.List;

import static io.github.mightycode.mightylib.main.EWindowMode.*;
import static org.junit.jupiter.api.Assertions.*;

// The windows of a screen unplugged, and the settings that still name it, without GLFW
class WindowScreensTest {
    private static final long NONE = 0, MAIN = 1, SIDE = 2, THIRD = 3;

    private static EWindowMode[] lose(long lost, long target, long[] screens, EWindowMode... modes) {
        return WindowScreens.ModesAfterLoss(screens, modes, lost, target);
    }

    @Test
    void onlyTheWindowsOfTheScreenMoveInTheirMode() {
        assertArrayEquals(new EWindowMode[]{null, BORDERLESS, WINDOWED},
                lose(SIDE, MAIN, new long[]{MAIN, SIDE, SIDE}, FULLSCREEN, BORDERLESS, WINDOWED));
        assertArrayEquals(new EWindowMode[]{null, FULLSCREEN},
                lose(SIDE, MAIN, new long[]{THIRD, SIDE}, FULLSCREEN, FULLSCREEN));
    }

    @Test
    void oneExclusiveFullscreenByScreen() {
        // The screen already shows one, wherever it is in the list
        assertArrayEquals(new EWindowMode[]{BORDERLESS, null},
                lose(SIDE, MAIN, new long[]{SIDE, MAIN}, FULLSCREEN, FULLSCREEN));
        // Two of them left without screen come to the same one
        assertArrayEquals(new EWindowMode[]{FULLSCREEN, BORDERLESS, WINDOWED},
                lose(NONE, MAIN, new long[]{NONE, NONE, NONE}, FULLSCREEN, FULLSCREEN, WINDOWED));
    }

    @Test
    void withoutAnyScreenLeftTheModesWait() {
        assertArrayEquals(new EWindowMode[]{FULLSCREEN, FULLSCREEN},
                lose(MAIN, NONE, new long[]{MAIN, MAIN}, FULLSCREEN, FULLSCREEN));
        // A screen plugged in while the others were there
        assertArrayEquals(new EWindowMode[]{null, null},
                lose(NONE, MAIN, new long[]{MAIN, SIDE}, FULLSCREEN, WINDOWED));
    }

    @Test
    void theSettingsOfAScreenUnpluggedTakeThePrimaryOne() {
        MonitorInfo main = MonitorsTestAccess.create(0, MAIN, "Main", true, 0, 0);
        MonitorInfo side = MonitorsTestAccess.create(1, SIDE, "Side", false, 1920, 0);
        WindowScreens screens = new WindowScreens(new ContextManager(new Engine(new EngineConfig())));
        screens.changed(SIDE, true, List.of(main, side));
        DisplaySettings onSide = new DisplaySettings(BORDERLESS).setMonitor(side);
        assertSame(onSide, screens.withoutUnplugged(onSide));

        screens.changed(SIDE, false, List.of(main));
        assertEquals(List.of(main), screens.connected());
        DisplaySettings without = screens.withoutUnplugged(onSide);
        assertNull(without.getMonitor());
        assertEquals(BORDERLESS, without.getMode());
        // The settings of the caller are not changed
        assertSame(side, onSide.getMonitor());
        assertSame(main, WindowScreens.Primary(screens.connected()));
        assertNull(WindowScreens.Primary(List.of()));
    }
}
