package io.github.mightycode.mightylib.main.monitors;

import io.github.mightycode.mightylib.main.internal.DesktopModes;
import io.github.mightycode.mightylib.main.internal.WindowPlatform;
import org.lwjgl.PointerBuffer;
import org.lwjgl.glfw.GLFWVidMode;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * Connected screens, GLFW must be initialized. Call on the main thread.
 */
public final class Monitors {
    private Monitors() {}

    public static List<MonitorInfo> List() {
        PointerBuffer handles = glfwGetMonitors();
        if (handles == null)
            return new ArrayList<>();

        long primary = glfwGetPrimaryMonitor();
        List<MonitorInfo> monitors = new ArrayList<>();

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer x = stack.mallocInt(1), y = stack.mallocInt(1);
            IntBuffer workX = stack.mallocInt(1), workY = stack.mallocInt(1);
            IntBuffer workWidth = stack.mallocInt(1), workHeight = stack.mallocInt(1);

            for (int i = 0; i < handles.limit(); ++i) {
                long handle = handles.get(i);

                glfwGetMonitorPos(handle, x, y);
                glfwGetMonitorWorkarea(handle, workX, workY, workWidth, workHeight);

                VideoMode mode = DesktopModes.PROCESS.of(handle);
                int width = mode == null ? 0 : mode.getWidth();
                int height = mode == null ? 0 : mode.getHeight();
                int refreshRate = mode == null ? 0 : mode.getRefreshRate();

                String name = glfwGetMonitorName(handle);

                monitors.add(new MonitorInfo(i, handle, name == null ? "monitor" + i : name, handle == primary,
                        x.get(0), y.get(0), width, height, refreshRate,
                        workX.get(0), workY.get(0), workWidth.get(0), workHeight.get(0), VideoModes(handle)));
            }
        }

        return monitors;
    }

    // Supported modes of a screen, GLFW sorts them from the smallest to the largest
    private static List<VideoMode> VideoModes(long handle) {
        GLFWVidMode.Buffer modes = glfwGetVideoModes(handle);
        if (modes == null)
            return new ArrayList<>();

        List<VideoMode> list = new ArrayList<>(modes.limit());
        for (int i = 0; i < modes.limit(); ++i) {
            GLFWVidMode mode = modes.get(i);
            list.add(new VideoMode(mode.width(), mode.height(), mode.refreshRate()));
        }

        return list;
    }

    /**
     * Refresh rate in Hz of the screen that shows the window: its screen in fullscreen, otherwise the one whose area
     * contains its center (the primary screen where windows cannot be placed, Wayland); 0 when unknown (no window,
     * window between screens). Main thread; LWJGL allocates a little at each call: read it now and then, not per frame.
     */
    public static int RefreshRateOfWindow(long windowId) {
        if (windowId == NULL)
            return 0;

        long monitor = glfwGetWindowMonitor(windowId);
        if (monitor == NULL && !WindowPlatform.CanPlaceWindows())
            monitor = glfwGetPrimaryMonitor();
        if (monitor == NULL)
            monitor = MonitorOfCenter(windowId);

        GLFWVidMode mode = monitor == NULL ? null : glfwGetVideoMode(monitor);
        return mode == null ? 0 : mode.refreshRate();
    }

    // The screen whose current mode contains the center of the window, NULL if none
    private static long MonitorOfCenter(long windowId) {
        PointerBuffer handles = glfwGetMonitors();
        if (handles == null)
            return NULL;

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer x = stack.mallocInt(1), y = stack.mallocInt(1);
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1);
            glfwGetWindowPos(windowId, x, y);
            glfwGetWindowSize(windowId, width, height);
            int centerX = x.get(0) + width.get(0) / 2;
            int centerY = y.get(0) + height.get(0) / 2;

            for (int i = 0; i < handles.limit(); ++i) {
                long handle = handles.get(i);
                GLFWVidMode mode = glfwGetVideoMode(handle);
                if (mode == null)
                    continue;
                glfwGetMonitorPos(handle, x, y);
                if (centerX >= x.get(0) && centerX < x.get(0) + mode.width()
                        && centerY >= y.get(0) && centerY < y.get(0) + mode.height())
                    return handle;
            }
        }

        return NULL;
    }

    // Monitor whose area contains the center of the window, null if none (window between screens or not created)
    public static MonitorInfo OfWindow(long windowId, List<MonitorInfo> monitors) {
        if (windowId == NULL)
            return null;

        // Wayland gives no window position: only the screen of a fullscreen window is known
        if (!WindowPlatform.CanPlaceWindows()) {
            long monitor = glfwGetWindowMonitor(windowId);
            for (MonitorInfo info : monitors) {
                if (info.getHandle() == monitor)
                    return info;
            }
            return null;
        }

        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer x = stack.mallocInt(1), y = stack.mallocInt(1);
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1);
            glfwGetWindowPos(windowId, x, y);
            glfwGetWindowSize(windowId, width, height);

            int centerX = x.get(0) + width.get(0) / 2;
            int centerY = y.get(0) + height.get(0) / 2;

            for (MonitorInfo monitor : monitors) {
                if (centerX >= monitor.getX() && centerX < monitor.getX() + monitor.getWidth()
                        && centerY >= monitor.getY() && centerY < monitor.getY() + monitor.getHeight())
                    return monitor;
            }
        }

        return null;
    }
}
