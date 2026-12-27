package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.MonitorsTestAccess;
import io.github.mightycode.mightylib.main.monitors.VideoMode;
import org.joml.Vector2i;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

// The place of the window of the last run on the screens of this one, without GLFW; the work areas leave 40 pixels at
// the bottom of the screens
class WindowPlaceTest {
    private static final MonitorInfo MAIN = MonitorsTestAccess.create(0, 1, "Main", true, 0, 0);
    private static final MonitorInfo LEFT = MonitorsTestAccess.create(1, 2, "Left", false, -1280, -200,
            new VideoMode(1280, 1024, 60));
    private static final MonitorInfo SMALL = MonitorsTestAccess.create(0, 3, "Main", true, 0, 0,
            new VideoMode(1024, 768, 60));
    private static final DisplaySettings FIXED = new DisplaySettings().setWindowedSize(800, 450);
    private static final DisplaySettings RESIZABLE = FIXED.copy().setResizable(true);

    @TempDir
    Path folder;

    private static WindowPlace place(int x, int y, String monitor) {
        return new WindowPlace(new Vector2i(x, y), new Vector2i(1000, 600), monitor);
    }

    private static Vector2i position(WindowPlace place, MonitorInfo... connected) {
        return place.on(List.of(connected), FIXED, connected[0]).position;
    }

    @Test
    void aPlaceStillVisibleIsKept() {
        assertEquals(new Vector2i(300, 200), position(place(300, 200, "Main"), MAIN, LEFT));
        // At the left of the main screen: negative coordinates
        assertEquals(new Vector2i(-1000, -100), position(place(-1000, -100, "Left"), MAIN, LEFT));
        // Between two screens: no name, a part of the bar is enough
        assertEquals(new Vector2i(1850, 100), position(place(1850, 100, null), MAIN));
    }

    @Test
    void aWindowThatCouldNotBeGrabbedIsCentered() {
        // Its screen is gone, even if another one is there
        assertNull(position(place(-1000, -100, "Left"), MAIN));
        assertNull(position(place(300, 200, "Left"), MAIN));
        // Its screen is smaller now
        assertNull(position(place(1400, 300, "Main"), SMALL));
        assertNull(position(place(100, 900, "Main"), SMALL));
        // The title bar over the top, under the task bar, or a few pixels of it only
        assertNull(position(place(300, 10, "Main"), MAIN));
        assertNull(position(place(300, 1065, "Main"), MAIN));
        assertNull(position(place(1900, 300, "Main"), MAIN));
        assertNull(position(place(-790, 300, "Main"), MAIN));
        // Without border, the top of the content is what is seen
        assertEquals(new Vector2i(0, 0), place(0, 0, "Main").on(List.of(MAIN), FIXED.copy().setDecorated(false), MAIN)
                .position);
        assertNull(position(place(0, 0, "Main"), MAIN));
    }

    @Test
    void theSizeOfAWindowThePlayerResizesFitsItsScreen() {
        assertNull(place(300, 200, "Main").on(List.of(MAIN), FIXED, MAIN).size);
        assertEquals(new Vector2i(1000, 600), place(300, 200, "Main").on(List.of(MAIN), RESIZABLE, MAIN).size);
        WindowPlace large = new WindowPlace(new Vector2i(100, 100), new Vector2i(1900, 1000), "Main");
        assertEquals(new Vector2i(1024, 728), large.on(List.of(SMALL), RESIZABLE, SMALL).size);
        // Centered on another screen: the size stays, as on Wayland
        WindowPlace elsewhere = place(-1000, -100, "Left").on(List.of(MAIN), RESIZABLE, MAIN);
        assertNull(elsewhere.position);
        assertEquals(new Vector2i(1000, 600), elsewhere.size);
        assertEquals(new Vector2i(1000, 600), new WindowPlace(null, new Vector2i(1000, 600), null)
                .on(List.of(), RESIZABLE, null).size);
    }

    @Test
    void theFileOfThePlayer() throws IOException {
        PlayerData playerData = PlayerDataTestAccess.withExecutor(folder, Runnable::run);
        assertTrue(WindowPlace.Read(playerData).isEmpty());

        playerData.write(WindowPlace.PATH, place(-1000, -100, "Left").toJson());
        WindowPlace read = WindowPlace.Read(playerData);
        assertEquals(new Vector2i(-1000, -100), read.position);
        assertEquals(new Vector2i(1000, 600), read.size);
        assertEquals("Left", read.monitor);

        for (String invalid : List.of("not json", "{\"x\": 5}", "{\"x\": 5, \"y\": \"far\"}",
                "{\"width\": 0, \"height\": 5}", "[]")) {
            Files.writeString(folder.resolve(WindowPlace.PATH), invalid);
            assertTrue(WindowPlace.Read(playerData).isEmpty(), invalid);
        }
    }
}
