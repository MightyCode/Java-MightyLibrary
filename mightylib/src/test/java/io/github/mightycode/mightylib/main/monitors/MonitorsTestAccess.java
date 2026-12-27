package io.github.mightycode.mightylib.main.monitors;

import java.util.List;

// Screens that do not exist, for the tests without GLFW
public final class MonitorsTestAccess {
    private MonitorsTestAccess() {}

    // The work area leaves 40 pixels at the bottom; the current mode is the last one given, or 1920x1080@60
    public static MonitorInfo create(int index, long handle, String name, boolean primary, int x, int y,
                                     VideoMode... modes) {
        VideoMode current = modes.length == 0 ? new VideoMode(1920, 1080, 60) : modes[modes.length - 1];
        return new MonitorInfo(index, handle, name, primary, x, y, current.getWidth(), current.getHeight(),
                current.getRefreshRate(), x, y, current.getWidth(), current.getHeight() - 40, List.of(modes));
    }
}
