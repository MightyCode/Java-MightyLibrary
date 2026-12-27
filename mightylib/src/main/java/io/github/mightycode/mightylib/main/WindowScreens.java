package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.utils.Logger;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.system.MemoryUtil.NULL;

/*
 * The screens connected, as one engine knows them, followed while its windows are open. A screen unplugged gives its
 * windows to the primary one, in their mode, and none of them keeps its handle, which GLFW freed. A screen plugged in
 * moves no window, unless no screen was left.
 */
final class WindowScreens {
    private final ContextManager contexts;
    // Replaced as a whole on the main thread, read from any thread
    private volatile List<MonitorInfo> connected = List.of();
    // Null while the screens are not followed
    private Runnable unsubscribe;

    WindowScreens(ContextManager contexts) {
        this.contexts = contexts;
    }

    // GLFW initialized, on its thread
    void start(Engine engine) {
        connected = List.copyOf(Monitors.List());
        unsubscribe = GlfwProcess.PROCESS.monitors().subscribe(engine,
                (monitor, plugged) -> changed(monitor, plugged, Monitors.List()));
    }

    void stop() {
        if (unsubscribe != null)
            unsubscribe.run();
        unsubscribe = null;
    }

    // Those of the last connection or disconnection; empty without window
    List<MonitorInfo> connected() { return connected; }

    // Null without any screen
    static MonitorInfo Primary(List<MonitorInfo> monitors) {
        for (MonitorInfo monitor : monitors) {
            if (monitor.isPrimary())
                return monitor;
        }
        return monitors.isEmpty() ? null : monitors.get(0);
    }

    static MonitorInfo Find(List<MonitorInfo> monitors, long handle) {
        for (MonitorInfo monitor : monitors) {
            if (monitor.getHandle() == handle)
                return monitor;
        }
        return null;
    }

    // Inside a callback of GLFW: the windows move at the next frame. The list is the one of GLFW now (tests: theirs)
    void changed(long monitor, boolean plugged, List<MonitorInfo> now) {
        MonitorInfo subject = Find(plugged ? now : connected, monitor);
        connected = List.copyOf(now);
        Logger.Info(Logger.CATEGORY_ENGINE, "Monitor " + (plugged ? "plugged in : " : "unplugged : ")
                + (subject == null ? "unknown" : subject.getName()) + ", " + now.size() + " connected");

        List<Window> windows = new ArrayList<>();
        for (Context context : contexts.getContexts()) {
            for (WindowContext window : context.getWindows()) {
                if (window.getWindow().getInfo().isWindowCreated())
                    windows.add(window.getWindow());
            }
        }
        long[] screens = new long[windows.size()];
        EWindowMode[] modes = new EWindowMode[windows.size()];
        for (int i = 0; i < screens.length; ++i) {
            screens[i] = windows.get(i).screen();
            modes[i] = windows.get(i).getInfo().getWindowMode();
        }

        MonitorInfo primary = Primary(now);
        long target = primary == null ? NULL : primary.getHandle();
        // Plugged in: only the windows left without any screen find one again
        EWindowMode[] moved = ModesAfterLoss(screens, modes, plugged ? NULL : monitor, target);
        for (int i = 0; i < moved.length; ++i) {
            if (moved[i] == null)
                continue;
            Logger.Info(Logger.CATEGORY_ENGINE, "Window \"" + windows.get(i).getInfo().getWindowName() + "\" : "
                    + (primary == null ? "no monitor left" : "on the primary monitor " + primary.getName()));
            windows.get(i).changeScreen(moved[i], target);
            contexts.screenLost(windows.get(i));
        }
    }

    /*
     * The mode of each window once the screen lost is replaced by the target, null for a window of another screen: its
     * own mode, borderless for an exclusive fullscreen on a screen that already shows one (allowedDisplay).
     */
    static EWindowMode[] ModesAfterLoss(long[] screens, EWindowMode[] modes, long lost, long target) {
        boolean taken = false;
        for (int i = 0; i < screens.length; ++i)
            taken |= screens[i] == target && screens[i] != lost && modes[i] == EWindowMode.FULLSCREEN;

        EWindowMode[] result = new EWindowMode[screens.length];
        for (int i = 0; i < screens.length; ++i) {
            if (screens[i] != lost)
                continue;
            boolean fullscreen = modes[i] == EWindowMode.FULLSCREEN && target != NULL;
            result[i] = fullscreen && taken ? EWindowMode.BORDERLESS : modes[i];
            taken |= fullscreen;
        }
        return result;
    }

    // A screen unplugged since the settings were made: the primary one, its handle never reaches GLFW
    DisplaySettings withoutUnplugged(DisplaySettings display) {
        MonitorInfo monitor = display.getMonitor();
        if (monitor == null || Find(connected, monitor.getHandle()) != null)
            return display;
        Logger.Info(Logger.CATEGORY_ENGINE, "The monitor " + monitor.getName() + " is no more connected: the primary "
                + "one instead");
        return display.copy().setMonitor(null);
    }

    // The screen of the window, for settings that name none; null: the primary one. Another primary screen may have been
    // plugged in since the window was placed on the former one
    MonitorInfo screenOf(Window window) {
        MonitorInfo monitor = window.getInfo().getMonitor();
        if (monitor != null)
            return monitor;
        MonitorInfo current = Find(connected, window.screen());
        return current == null || current.isPrimary() ? null : current;
    }
}
