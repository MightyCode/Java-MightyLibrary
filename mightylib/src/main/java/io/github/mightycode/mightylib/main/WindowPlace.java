package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/*
 * Where the player left the main window in WINDOWED mode: the corner of its content in the virtual desktop, its size,
 * the name of its screen and whether it was maximized (the others are then those it goes back to), kept from one run
 * to the next (PATH, of the machine). Immutable.
 */
final class WindowPlace {
    static final String PATH = "machine/window.json";
    static final WindowPlace NONE = new WindowPlace(null, null, null, false);

    private static final int INDENT = 4;
    // The title bar is above the content: the row of pixels that has to be seen, and how much of it, to grab it
    private static final int TITLE_MIDDLE = 15;
    private static final int GRABBED_WIDTH = 64;

    // Null: centered (unknown, or never given by the system: Wayland)
    final Vector2i position;
    // Null: the one of the project (a window the player can't resize)
    final Vector2i size;
    // Null: between two screens, or unknown
    final String monitor;
    final boolean maximized;

    WindowPlace(Vector2i position, Vector2i size, String monitor, boolean maximized) {
        this.position = position;
        this.size = size;
        this.monitor = monitor;
        this.maximized = maximized;
    }

    boolean isEmpty() { return position == null && size == null && !maximized; }

    String toJson() {
        JSONObject json = new JSONObject();
        if (position != null)
            json.put("x", position.x).put("y", position.y);
        if (size != null)
            json.put("width", size.x).put("height", size.y);
        if (monitor != null)
            json.put("monitor", monitor);
        if (maximized)
            json.put("maximized", true);
        return json.toString(INDENT);
    }

    // NONE without file; a file that says something else is a WARNING, written again at the end of the run
    static WindowPlace Read(PlayerData playerData) {
        try {
            Optional<String> content = playerData.readString(PATH);
            return content.isPresent() ? Of(new JSONObject(content.get())) : NONE;
        } catch (IOException | JSONException | IllegalArgumentException e) {
            Logger.Warn(Logger.CATEGORY_CONFIG, "The place of the window " + PATH + " can't be read (" + e.getMessage()
                    + "): centered");
            return NONE;
        }
    }

    private static WindowPlace Of(JSONObject json) {
        Vector2i position = json.has("x") || json.has("y") ? new Vector2i(json.getInt("x"), json.getInt("y")) : null;
        Vector2i size = json.has("width") || json.has("height")
                ? new Vector2i(json.getInt("width"), json.getInt("height")) : null;
        if (size != null && (size.x <= 0 || size.y <= 0))
            throw new IllegalArgumentException("size " + size.x + "x" + size.y);
        return new WindowPlace(position, size, json.has("monitor") ? json.getString("monitor") : null,
                json.has("maximized") && json.getBoolean("maximized"));
    }

    /**
     * This place on the screens of now: no position when its screen is gone or when the window could not be grabbed
     * there, neither size nor maximizing for a window the player can't resize, a size that fits the work area otherwise.
     *
     * @param project the display of the window, with its size when this place gives none
     * @param target  the screen of a window without position, null if unknown
     */
    WindowPlace on(List<MonitorInfo> connected, DisplaySettings project, MonitorInfo target) {
        Vector2i wantedSize = project.isResizable() ? size : null;
        int width = wantedSize != null ? wantedSize.x : project.copy().setMode(EWindowMode.WINDOWED).sizeOn(null).x;
        MonitorInfo holder = null;
        if (position != null && (monitor == null || PlayerDisplay.Named(monitor, connected) != null))
            holder = Grabbed(position, width, project.isDecorated(), connected);

        MonitorInfo screen = holder != null ? holder : target;
        if (wantedSize != null && screen != null && screen.getWorkWidth() > 0 && screen.getWorkHeight() > 0)
            wantedSize = new Vector2i(Math.min(wantedSize.x, screen.getWorkWidth()),
                    Math.min(wantedSize.y, screen.getWorkHeight()));
        return new WindowPlace(holder == null ? null : position, wantedSize, holder == null ? null : monitor,
                maximized && project.isResizable());
    }

    // The place a window maximized on this screen goes back to: its last one, centered in the work area of the screen
    // when it was on another (carried there and maximized at once, it had no other place on it)
    static Vector2i OnScreen(Vector2i position, Vector2i size, MonitorInfo shown) {
        if (PlayerDisplay.NameAt(position, size, List.of(shown)) != null)
            return position;
        return new Vector2i(shown.getWorkX() + Math.max(0, (shown.getWorkWidth() - size.x) / 2),
                shown.getWorkY() + Math.max(0, (shown.getWorkHeight() - size.y) / 2));
    }

    // The first screen whose work area shows enough of the title bar to grab the window (of the top of its content
    // without border); null if none
    static MonitorInfo Grabbed(Vector2i position, int width, boolean decorated, List<MonitorInfo> monitors) {
        int row = position.y + (decorated ? -TITLE_MIDDLE : TITLE_MIDDLE);
        for (MonitorInfo monitor : monitors) {
            int seen = Math.min(position.x + width, monitor.getWorkX() + monitor.getWorkWidth())
                    - Math.max(position.x, monitor.getWorkX());
            if (seen >= Math.min(GRABBED_WIDTH, width) && row >= monitor.getWorkY()
                    && row < monitor.getWorkY() + monitor.getWorkHeight())
                return monitor;
        }
        return null;
    }
}
