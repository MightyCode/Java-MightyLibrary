package io.github.mightycode.mightylib.main.internal;

import io.github.mightycode.mightylib.main.monitors.VideoMode;
import org.lwjgl.glfw.GLFWVidMode;

import java.util.HashMap;
import java.util.Map;

import static org.lwjgl.glfw.GLFW.glfwGetVideoMode;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * The mode of each screen without the game. While a window is in exclusive fullscreen, GLFW gives the mode this window
 * asked for: "the resolution of the screen" would be the one the player wants to leave. One for the process, as the
 * modes of the screens; on the thread of GLFW.
 */
public final class DesktopModes {
    public static final DesktopModes PROCESS = new DesktopModes();

    private static final class Held {
        final long window;
        final VideoMode desktop;

        Held(long window, VideoMode desktop) {
            this.window = window;
            this.desktop = desktop;
        }
    }

    // By screen, those shown by a window in exclusive fullscreen
    private final Map<Long, Held> held = new HashMap<>();

    DesktopModes() {}

    // Null if unknown
    public VideoMode of(long screen) {
        if (screen == NULL)
            return null;
        VideoMode desktop = held(screen);
        if (desktop != null)
            return desktop;
        GLFWVidMode mode = glfwGetVideoMode(screen);
        return mode == null ? null : new VideoMode(mode.width(), mode.height(), mode.refreshRate());
    }

    // Null while no window has the screen in exclusive fullscreen
    VideoMode held(long screen) {
        Held holder = held.get(screen);
        return holder == null ? null : holder.desktop;
    }

    // The window takes the screen, and leaves the one it had; the mode is the one of the screen before (of)
    public void enter(long window, long screen, VideoMode desktop) {
        VideoMode known = held(screen);
        leave(window);
        if (known != null || desktop != null)
            held.put(screen, new Held(window, known != null ? known : desktop));
    }

    // The window is no more in exclusive fullscreen, or its screen is unplugged; nothing if it was not
    public void leave(long window) {
        held.values().removeIf(holder -> holder.window == window);
    }
}
