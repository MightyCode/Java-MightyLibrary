package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.main.monitors.VideoMode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

// The mode a screen comes back to after an exclusive fullscreen, without GLFW: only the screens held are asked
class DesktopModesTest {
    private static final long WINDOW = 1, OTHER = 2, SCREEN = 10, SIDE = 11;
    private static final VideoMode DESKTOP = new VideoMode(1920, 1080, 144), GAME = new VideoMode(1280, 720, 60);

    private final DesktopModes modes = new DesktopModes();

    @Test
    void theDesktopStaysKnownWhateverTheModesOfTheGame() {
        assertNull(modes.held(SCREEN));
        modes.enter(WINDOW, SCREEN, DESKTOP);
        assertEquals(DESKTOP, modes.of(SCREEN));
        // Another resolution: GLFW would now give the one of the game
        modes.enter(WINDOW, SCREEN, GAME);
        assertEquals(DESKTOP, modes.of(SCREEN));
        modes.leave(WINDOW);
        assertNull(modes.held(SCREEN), "read from GLFW again: the desktop may change");
    }

    @Test
    void aWindowHoldsOneScreen() {
        modes.enter(WINDOW, SCREEN, DESKTOP);
        modes.enter(WINDOW, SIDE, GAME);
        assertNull(modes.held(SCREEN));
        assertEquals(GAME, modes.held(SIDE));
        modes.leave(OTHER);
        assertEquals(GAME, modes.held(SIDE));
    }

    @Test
    void aScreenPassesFromAWindowToAnother() {
        modes.enter(WINDOW, SCREEN, DESKTOP);
        modes.enter(OTHER, SCREEN, GAME);
        modes.leave(WINDOW);
        assertEquals(DESKTOP, modes.held(SCREEN));
        modes.leave(OTHER);
        assertNull(modes.held(SCREEN));
    }

    @Test
    void anUnknownModeIsNotKept() {
        modes.enter(WINDOW, SCREEN, null);
        assertNull(modes.held(SCREEN));
        assertNull(modes.of(0), "no screen left");
    }
}
