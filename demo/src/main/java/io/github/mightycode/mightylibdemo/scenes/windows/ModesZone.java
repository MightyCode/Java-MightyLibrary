package io.github.mightycode.mightylibdemo.scenes.windows;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EWindowMode;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.function.BiFunction;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_1;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_2;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_3;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_N;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_Z;

/**
 * The display modes, in the window that has the focus: windowed, exclusive fullscreen, borderless, the border and
 * the resizing (windowed), a fullscreen resolution of 1280 x 720 instead of the one of the screen. A second window
 * reads the same keys and acts on itself; a second exclusive fullscreen on a screen becomes borderless.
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

    // The virtual size of the windows the zone opens
    private static final int VIRTUAL_WIDTH = 1280;
    private static final int VIRTUAL_HEIGHT = 720;

    private final Scene scene;
    // Scene.openWindow, which only the scene can call: the window closes with the scene
    private final BiFunction<WindowConfig, WindowView, WindowContext> openWindow;
    private final DemoZoneArea area;

    private Text status;
    private WindowContext second;
    // The keys changed the display of the main window: the scene sets it back at its unload
    private boolean mainChanged;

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
    }

    /** true once the keys changed the display of the main window. */
    public boolean mainChanged() {
        return mainChanged;
    }

    public void update() {
        WindowContext main = scene.context();
        if (main.getKeyboardManager().keyPressed(SECOND_WINDOW) && !isOpen(second)) {
            second = openWindow.apply(new WindowConfig("Second window").setSize(640, 360)
                    .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT), new SecondView());
        }

        if (ChangeDisplay(main))
            mainChanged = true;
    }

    // A closed window is not in the list of the context anymore
    private boolean isOpen(WindowContext window) {
        return window != null && scene.context().getContext().getWindows().contains(window);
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
