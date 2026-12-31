package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.inputs.EngineActions;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.monitors.IMonitorSelector;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.MonitorSelectors;
import io.github.mightycode.mightylib.main.monitors.VideoMode;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.IOptionValues;
import io.github.mightycode.mightylib.options.Option;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/*
 * The display options of the player (EngineOptionKeys, page Display) on the main window of the main context. The effect
 * of each of them composes the whole display, from the one of the window, and applies it only if it differs: a start, a
 * reset or an undoing changes the screen once.
 */
final class PlayerDisplay {
    static final List<Option<?>> OPTIONS = List.of(EngineOptionKeys.DISPLAY_MODE, EngineOptionKeys.DISPLAY_MONITOR,
            EngineOptionKeys.DISPLAY_RESOLUTION, EngineOptionKeys.DISPLAY_REFRESH_RATE, EngineOptionKeys.VSYNC);

    // The values of the options at one moment
    static final class Values {
        final EWindowMode mode;
        final String monitor;
        final String resolution;
        final String refreshRate;
        final boolean vsync;

        Values(EWindowMode mode, String monitor, String resolution, String refreshRate, boolean vsync) {
            this.mode = mode;
            this.monitor = monitor;
            this.resolution = resolution;
            this.refreshRate = refreshRate;
            this.vsync = vsync;
        }
    }

    private final Engine engine;
    // Its place is kept from one run to the next. Never with the screen of the launch option: that run is apart
    private final boolean placeKept;
    // The last one read or written, null before the first reading
    private String savedPlace;
    // Given to the window created, null: centered
    private Vector2i launchPosition;
    private boolean launchMaximized;
    // The value of the screen option at the last effect: another one centers the window on its screen
    private String appliedMonitor;
    // The screen of the launch option (MonitorSelectors.PROPERTY), null without it
    private final IMonitorSelector launchSelector;
    // The value of the screen option it replaces, null until the values are checked against the screens (first effects)
    private String replacedMonitor;
    // The value of the screen option when its screen was unplugged: the window stays where it went until another value,
    // even if the screen is plugged in again; null otherwise
    private String lostMonitor;
    // The last one kept, for EngineActions.TOGGLE_FULLSCREEN
    private EWindowMode lastFullscreen = EWindowMode.BORDERLESS;

    // Forgotten: neither the values of the options nor the place are those of the player (EngineOptions.create)
    PlayerDisplay(Engine engine, boolean forgotten) {
        this.engine = engine;
        String property = System.getProperty(MonitorSelectors.PROPERTY);
        launchSelector = property == null || property.trim().isEmpty() ? null : MonitorSelectors.FromText(property);
        placeKept = !forgotten && launchSelector == null;
    }

    // ---- Applied ----

    // The display of the window about to be created, from the one of the configuration. The screens are known
    DisplaySettings launch(DisplaySettings project) {
        MonitorInfo screen = screen(engine.options());
        Values player = values();
        // As the first call of the effects will read them: a value the screen has not gives the default of the option
        String resolution = allowed(EngineOptionKeys.DISPLAY_RESOLUTION, player.resolution, Resolutions(screen));
        String refreshRate = allowed(EngineOptionKeys.DISPLAY_REFRESH_RATE, player.refreshRate,
                RefreshRates(screen, resolution));
        DisplaySettings display = Compose(project,
                new Values(player.mode, player.monitor, resolution, refreshRate, player.vsync), screen);
        if (!placeKept)
            return display;

        WindowPlace read = WindowPlace.Read(engine.playerData());
        savedPlace = read.toJson();
        WindowPlace place = read.on(engine.contexts().screens().connected(), project, screen);
        launchPosition = place.position;
        launchMaximized = place.maximized;
        if (place.size != null)
            display.setWindowedSize(place.size.x, place.size.y);
        return display;
    }

    private String allowed(Option<String> option, String value, List<String> choices) {
        return choices.contains(value) ? value : engine.options().registered(option).defaultValue();
    }

    // Of the window created with launch, in WINDOWED mode or for its next one; null: centered
    Vector2i launchPosition() { return launchPosition; }

    // The same window, maximized from this place
    boolean launchMaximized() { return launchMaximized; }

    // The window leaves the WINDOWED mode, or the engine stops: only the main one is kept
    void savePlace(WindowContext window) {
        if (!placeKept || window == null || window != engine.contexts().getMainWindow()
                || !window.getWindow().getInfo().isWindowCreated())
            return;

        window.getWindow().readPlace();
        DisplaySettings display = window.getDisplay();
        Vector2i position = window.getWindow().windowedPosition();
        Vector2i size = display.isResizable() ? display.getWindowedSize() : null;
        String monitor = position == null ? null : NameAt(position,
                display.setMode(EWindowMode.WINDOWED).sizeOn(null), engine.contexts().screens().connected());
        WindowPlace place = new WindowPlace(position, size, monitor,
                display.isResizable() && window.getWindow().isWindowedMaximized());
        String json = place.toJson();
        if (json.equals(savedPlace))
            return;

        savedPlace = json;
        // A failure is reported by the data of the player
        CompletableFuture<Void> ignored = place.isEmpty() ? engine.playerData().delete(WindowPlace.PATH)
                : engine.playerData().write(WindowPlace.PATH, json);
    }

    // The effect of each display option: nothing without window
    void apply() {
        Values values = values();
        if (replacedMonitor == null)
            replacedMonitor = values.monitor;
        WindowContext main = engine.contexts().getMainWindow();
        if (main == null)
            return;

        if (lostMonitor != null && !lostMonitor.equals(values.monitor))
            lostMonitor = null;

        boolean screenChosen = appliedMonitor != null && !appliedMonitor.equals(values.monitor);
        appliedMonitor = values.monitor;

        Window window = main.getWindow();
        // The size the player gave to it is the one of its display
        window.readPlace();
        DisplaySettings current = window.getDisplay();
        DisplaySettings wanted = Compose(current, values, screen(engine.options()));
        // An undoing may give back the name of a screen unplugged since: lost as well
        if (!values.monitor.equals(EngineOptionKeys.AUTO_MONITOR)
                && Named(values.monitor, engine.contexts().screens().connected()) == null)
            lostMonitor = values.monitor;
        // As setDisplay will do: not asked again at each effect
        DisplaySettings allowed = engine.contexts().windowOnSameScreen(window, wanted) == null ? wanted
                : wanted.copy().setMode(EWindowMode.BORDERLESS);
        boolean sameScreen = wanted.getMonitor() == null || wanted.getMonitor().getHandle() == window.screen();
        // In a window dragged to another screen, the screen chosen may be the one it was placed on
        boolean brought = screenChosen && wanted.getMode() == EWindowMode.WINDOWED;
        if (sameScreen && !brought && IsSamePlace(current, allowed))
            window.keepDisplay(allowed);
        else
            main.setDisplay(wanted, screenChosen);
    }

    // Once a tick, before what reads the inputs: EngineActions.TOGGLE_FULLSCREEN
    void update() {
        EngineOptions options = engine.options();
        boolean waiting = options.confirmationTimeLeft() > 0;
        EWindowMode mode = options.get(EngineOptionKeys.DISPLAY_MODE);
        // A mode only tried may show nothing: it is not the one to come back to
        if (!waiting && mode != EWindowMode.WINDOWED)
            lastFullscreen = mode;

        WindowContext main = engine.contexts().getMainWindow();
        if (main == null || !main.getInputManager().inputPressed(EngineActions.TOGGLE_FULLSCREEN))
            return;

        InputsAccess.layers().hideHeld(main.getInputManager(), EngineActions.TOGGLE_FULLSCREEN);
        if (waiting)
            return;
        options.set(EngineOptionKeys.DISPLAY_MODE,
                mode == EWindowMode.WINDOWED ? lastFullscreen : EWindowMode.WINDOWED);
        // Nothing else waited: the mode alone is kept
        options.confirm();
    }

    // The mode TOGGLE_FULLSCREEN goes to from a window
    EWindowMode lastFullscreen() { return lastFullscreen; }

    // The screen of the main window was unplugged: it is on the primary one
    void screenLost() {
        lostMonitor = engine.options().get(EngineOptionKeys.DISPLAY_MONITOR);
    }

    private Values values() {
        EngineOptions options = engine.options();
        return new Values(options.get(EngineOptionKeys.DISPLAY_MODE), options.get(EngineOptionKeys.DISPLAY_MONITOR),
                options.get(EngineOptionKeys.DISPLAY_RESOLUTION), options.get(EngineOptionKeys.DISPLAY_REFRESH_RATE),
                options.get(EngineOptionKeys.VSYNC));
    }

    // The screen these values give to the window, null when none is known (engine without window)
    private MonitorInfo screen(IOptionValues values) {
        List<MonitorInfo> connected = engine.contexts().screens().connected();
        String value = values.get(EngineOptionKeys.DISPLAY_MONITOR);
        MonitorInfo chosen;
        if (value.equals(lostMonitor)) {
            WindowContext main = engine.contexts().getMainWindow();
            chosen = main == null ? null : WindowScreens.Find(connected, main.getWindow().screen());
        } else if (launchSelector != null && (replacedMonitor == null || replacedMonitor.equals(value))) {
            chosen = launchSelector.select(connected);
        } else {
            chosen = Named(value, connected);
            IMonitorSelector project = engine.config().getMonitorSelector();
            if (chosen == null && project != null)
                chosen = project.select(connected);
        }
        return chosen == null ? WindowScreens.Primary(connected) : chosen;
    }

    // ---- Choices of the options ----

    // For these values: the ones a player is choosing give the resolutions of the screen chosen, not of the one used
    List<String> choices(MainAccess.EDisplayChoices choices, IOptionValues values) {
        switch (choices) {
            case RESOLUTIONS:
                return Resolutions(screen(values));
            case REFRESH_RATES:
                return RefreshRates(screen(values), values.get(EngineOptionKeys.DISPLAY_RESOLUTION));
            default:
                List<String> monitors = new ArrayList<>(List.of(EngineOptionKeys.AUTO_MONITOR));
                monitors.addAll(Names(engine.contexts().screens().connected()));
                return monitors;
        }
    }

    // ---- Without GLFW ----

    // The names of the screens, numbered from the second one when several have the same
    static List<String> Names(List<MonitorInfo> monitors) {
        List<String> names = new ArrayList<>(monitors.size());
        for (MonitorInfo monitor : monitors) {
            String name = monitor.getName();
            for (int number = 2; names.contains(name); ++number)
                name = monitor.getName() + " (" + number + ")";
            names.add(name);
        }
        return names;
    }

    // The name of the screen that shows the middle of the window, null if none does
    static String NameAt(Vector2i position, Vector2i size, List<MonitorInfo> monitors) {
        int x = position.x + size.x / 2, y = position.y + size.y / 2;
        for (int i = 0; i < monitors.size(); ++i) {
            MonitorInfo monitor = monitors.get(i);
            if (x >= monitor.getX() && x < monitor.getX() + monitor.getWidth()
                    && y >= monitor.getY() && y < monitor.getY() + monitor.getHeight())
                return Names(monitors).get(i);
        }
        return null;
    }

    // Null when no screen has this name
    static MonitorInfo Named(String name, List<MonitorInfo> monitors) {
        int index = Names(monitors).indexOf(name);
        return index < 0 ? null : monitors.get(index);
    }

    // The one of the screen, then the others from the largest to the smallest, each once whatever its refresh rates
    static List<String> Resolutions(MonitorInfo screen) {
        Set<String> choices = new LinkedHashSet<>();
        choices.add(EngineOptionKeys.SCREEN_VALUE);
        if (screen != null) {
            List<VideoMode> modes = new ArrayList<>(screen.getVideoModes());
            modes.sort((first, second) -> {
                int byPixels = Long.compare((long) second.getWidth() * second.getHeight(),
                        (long) first.getWidth() * first.getHeight());
                return byPixels != 0 ? byPixels : Integer.compare(second.getWidth(), first.getWidth());
            });
            for (VideoMode mode : modes)
                choices.add(Text(mode));
        }
        return List.copyOf(choices);
    }

    // The one of the screen, then those it has in this resolution, from the highest to the lowest
    static List<String> RefreshRates(MonitorInfo screen, String resolution) {
        List<String> choices = new ArrayList<>(List.of(EngineOptionKeys.SCREEN_VALUE));
        if (screen != null) {
            for (int rate : Rates(screen, resolution).descendingSet())
                choices.add(Integer.toString(rate));
        }
        return choices;
    }

    // Those of the current resolution of the screen when it has not the one asked
    private static TreeSet<Integer> Rates(MonitorInfo screen, String resolution) {
        VideoMode asked = Mode(screen, resolution);
        int width = asked == null ? screen.getWidth() : asked.getWidth();
        int height = asked == null ? screen.getHeight() : asked.getHeight();
        TreeSet<Integer> rates = new TreeSet<>();
        for (VideoMode mode : screen.getVideoModes()) {
            if (mode.getWidth() == width && mode.getHeight() == height)
                rates.add(mode.getRefreshRate());
        }
        return rates;
    }

    // Null when the screen has not this resolution
    private static VideoMode Mode(MonitorInfo screen, String resolution) {
        for (VideoMode mode : screen.getVideoModes()) {
            if (Text(mode).equals(resolution))
                return mode;
        }
        return null;
    }

    private static String Text(VideoMode mode) { return Size(mode.getWidth(), mode.getHeight()); }

    // A resolution as the option writes it
    static String Size(int width, int height) { return width + "x" + height; }

    // The base with the values of the player; a resolution or a rate the screen has not gives the ones of the screen
    static DisplaySettings Compose(DisplaySettings base, Values values, MonitorInfo screen) {
        DisplaySettings display = base.copy().setMode(values.mode).setVsync(values.vsync).setMonitor(screen)
                .clearResolution().setRefreshRate(0);
        if (screen == null)
            return display;

        VideoMode mode = Mode(screen, values.resolution);
        if (mode != null)
            display.setResolution(mode.getWidth(), mode.getHeight());
        for (int rate : Rates(screen, values.resolution)) {
            if (Integer.toString(rate).equals(values.refreshRate))
                display.setRefreshRate(rate);
        }
        return display;
    }

    // On the same screen, nothing to place again: what counts in the mode is equal (the vsync moves no window)
    static boolean IsSamePlace(DisplaySettings first, DisplaySettings second) {
        if (first.getMode() != second.getMode())
            return false;

        switch (first.getMode()) {
            case WINDOWED:
                return Objects.equals(first.getWindowedSize(), second.getWindowedSize())
                        && first.isDecorated() == second.isDecorated() && first.isResizable() == second.isResizable();
            case FULLSCREEN:
                Vector2i resolution = first.getResolution();
                return Objects.equals(resolution, second.getResolution())
                        && first.getRefreshRate() == second.getRefreshRate()
                        && first.minimizesOnFocusLoss() == second.minimizesOnFocusLoss();
            default:
                return true;
        }
    }
}
