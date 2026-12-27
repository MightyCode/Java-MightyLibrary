package io.github.mightycode.mightylibdemo.scenes.windows;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.options.ChoiceType;
import io.github.mightycode.mightylib.options.EngineOptionKeys;
import io.github.mightycode.mightylib.options.EngineOptions;
import io.github.mightycode.mightylib.options.Option;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ConfirmOptionsScreen;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.List;
import java.util.function.BiFunction;

import static io.github.mightycode.mightylibdemo.scenes.windows.ZoneWindows.VIRTUAL_HEIGHT;
import static io.github.mightycode.mightylibdemo.scenes.windows.ZoneWindows.VIRTUAL_WIDTH;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_4;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_5;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_6;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_7;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_8;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Z;

/**
 * The display modes, in the window that has the focus: windowed, exclusive fullscreen, borderless, the border and
 * the resizing (windowed), a fullscreen resolution of 1280 x 720 instead of the one of the screen. A second window
 * reads the same keys and acts on itself; a second exclusive fullscreen on a screen becomes borderless. Other keys go
 * through the display options of the player, for the main window: found again at the next run, undone unless confirmed.
 */
public final class ModesZone {
    /** The keys of the zone (GLFW_KEY_..., positions), for the help of the scene. */
    public static final int WINDOWED = GLFW_KEY_1;
    public static final int FULLSCREEN = GLFW_KEY_2;
    public static final int BORDERLESS = GLFW_KEY_3;
    public static final int BORDER = GLFW_KEY_B;
    public static final int RESIZABLE = GLFW_KEY_Z;
    public static final int RESOLUTION = GLFW_KEY_L;
    public static final int SECOND_WINDOW = GLFW_KEY_N;
    public static final int MODE_OPTION = GLFW_KEY_4;
    public static final int MONITOR_OPTION = GLFW_KEY_5;
    public static final int RESOLUTION_OPTION = GLFW_KEY_6;
    public static final int REFRESH_RATE_OPTION = GLFW_KEY_7;
    public static final int VSYNC_OPTION = GLFW_KEY_8;

    private static final List<Option<?>> OPTIONS = List.of(EngineOptionKeys.DISPLAY_MODE,
            EngineOptionKeys.DISPLAY_MONITOR, EngineOptionKeys.DISPLAY_RESOLUTION,
            EngineOptionKeys.DISPLAY_REFRESH_RATE, EngineOptionKeys.VSYNC);

    private final Scene scene;
    // Scene.openWindow, which only the scene can call: the window closes with the scene
    private final BiFunction<WindowConfig, WindowView, WindowContext> openWindow;
    private final DemoZoneArea area;

    private Text status, optionValues;
    private WindowContext second;
    // The keys changed the display of the main window: the scene gives it back the other one at its unload
    private boolean mainChanged;
    private DisplaySettings launchDisplay;
    // The options as the texts and the display to give back show them
    private int optionsVersion;

    // rect = {left, top, width, height} in units of the world; openWindow = the openWindow of the scene
    public ModesZone(Scene scene, BiFunction<WindowConfig, WindowView, WindowContext> openWindow, float[] rect) {
        this.scene = scene;
        this.openWindow = openWindow;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Display modes of the main window");
        status = area.text(DemoZoneArea.MARGIN, 70, 22);
        optionValues = area.text(DemoZoneArea.MARGIN, 250, 22);
        launchDisplay = scene.context().getDisplay();
        showOptions();
    }

    /** The display to give back to the main window when the scene ends, null if the keys of the zone left it. */
    public DisplaySettings displayToRestore() {
        return mainChanged ? launchDisplay : null;
    }

    public void update() {
        WindowContext main = scene.context();
        if (main.getKeyboardManager().keyPressed(SECOND_WINDOW) && !ZoneWindows.IsOpen(scene, second)) {
            second = openWindow.apply(new WindowConfig("Second window").setSize(640, 360)
                    .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT), new SecondView());
        }

        if (ChangeDisplay(main))
            mainChanged = true;

        EngineOptions options = scene.engine().options();
        ChangeOptions(options, main.getKeyboardManager());
        if (options.version() != optionsVersion) {
            // The player's choice stays after the scene: only the border and the resizing, no options, are given back
            launchDisplay = main.getDisplay().setDecorated(launchDisplay.isDecorated())
                    .setResizable(launchDisplay.isResizable());
            showOptions();
        }
        // The scene is still updated under its screens: the question is opened once
        if (scene.screens().isEmpty() && !options.unconfirmed().isEmpty())
            scene.screens().open(new ConfirmOptionsScreen().setQuestion("Keep this display?"));
    }

    private static void ChangeOptions(EngineOptions options, KeyboardManager keyboard) {
        if (keyboard.keyPressed(MODE_OPTION))
            Next(options, EngineOptionKeys.DISPLAY_MODE);
        if (keyboard.keyPressed(MONITOR_OPTION))
            Next(options, EngineOptionKeys.DISPLAY_MONITOR);
        if (keyboard.keyPressed(RESOLUTION_OPTION))
            Next(options, EngineOptionKeys.DISPLAY_RESOLUTION);
        if (keyboard.keyPressed(REFRESH_RATE_OPTION))
            Next(options, EngineOptionKeys.DISPLAY_REFRESH_RATE);
        if (keyboard.keyPressed(VSYNC_OPTION))
            options.set(EngineOptionKeys.VSYNC, !options.get(EngineOptionKeys.VSYNC));
    }

    // The value after the current one; the first one from a value that is no longer in the list
    private static <T> void Next(EngineOptions options, Option<T> option) {
        List<T> choices = ((ChoiceType<T>) options.registered(option).type()).choices(options);
        options.set(option, choices.get((choices.indexOf(options.get(option)) + 1) % choices.size()));
    }

    private void showOptions() {
        EngineOptions options = scene.engine().options();
        optionsVersion = options.version();
        StringBuilder text = new StringBuilder("Options of the player, kept for the next run:");
        for (Option<?> option : OPTIONS)
            text.append('\n').append(options.registered(option).label()).append(": ").append(options.get(option));
        optionValues.setText(text.toString());
    }

    // The keys of the zone, read in the given window; true when one of them changed its display
    static boolean ChangeDisplay(WindowContext window) {
        KeyboardManager keyboard = window.getKeyboardManager();
        boolean changed = false;

        // Not F2: it detaches the console
        EWindowMode mode = keyboard.keyPressed(WINDOWED) ? EWindowMode.WINDOWED
                : keyboard.keyPressed(FULLSCREEN) ? EWindowMode.FULLSCREEN
                : keyboard.keyPressed(BORDERLESS) ? EWindowMode.BORDERLESS : null;
        if (mode != null) {
            window.setWindowMode(mode);
            changed = true;
        }

        DisplaySettings display = window.getDisplay();
        if (keyboard.keyPressed(BORDER)) {
            window.setDisplay(display.setDecorated(!display.isDecorated()));
            changed = true;
        }
        if (keyboard.keyPressed(RESIZABLE)) {
            window.setDisplay(display.setResizable(!display.isResizable()));
            changed = true;
        }
        if (keyboard.keyPressed(RESOLUTION)) {
            window.setDisplay(display.getResolution() == null ? display.setResolution(1280, 720)
                    : display.clearResolution());
            changed = true;
        }
        return changed;
    }

    static String Describe(WindowContext window) {
        Vector2i size = window.getWindow().getInfo().getSizeRef();
        return window.getName() + "\n" + window.getDisplay() + "\n" + size.x + " x " + size.y;
    }

    public void display() {
        // Here and not in update: while a border is dragged only the image is drawn (Context.redrawWindow)
        status.setText(Describe(scene.context()));
        area.display();
    }

    // The second window is closed with the scene that opened it
    public void unload() {
        area.unload();
    }

    // The same keys, for this window; ESCAPE closes it
    private static final class SecondView extends WindowView {
        private Text status;

        @Override
        protected void launch(String[] args) {
            setClearColor(0.22f, 0.14f, 0.1f);
            status = new Text();
            status.setFontSize(48)
                    .setReference(EDirection.Up)
                    .setAlignment(ETextAlignment.Center)
                    .setPosition(new Vector2f(VIRTUAL_WIDTH / 2f, 200));
        }

        @Override
        public void update() {
            super.update();

            if (window().getKeyboardManager().keyPressed(GLFW_KEY_ESCAPE)) {
                close();
                return;
            }

            ChangeDisplay(window());
        }

        @Override
        public void display() {
            status.setText(Describe(window()));

            setVirtualScene();
            clear();
            status.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            status.unload();
        }
    }
}
