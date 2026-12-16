package io.github.mightycode.mightylibdemo.scenes.windows;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.Context;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import io.github.mightycode.mightylibdemo.scenes.Stress2D;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;

import static io.github.mightycode.mightylibdemo.scenes.windows.ZoneWindows.VIRTUAL_HEIGHT;
import static io.github.mightycode.mightylibdemo.scenes.windows.ZoneWindows.VIRTUAL_WIDTH;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_C;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_M;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * Several windows: a dialog that blocks the main window, a tool window that draws the same renderer as the main
 * window (the square), and a second context with its own scene. ESCAPE closes the window it is pressed in; the
 * windows and the contexts the zone opened close with the scene.
 */
public final class WindowsZone {
    /** The keys of the zone (GLFW_KEY_..., positions), for the help of the scene. */
    public static final int DIALOG = GLFW_KEY_M;
    public static final int TOOLS = GLFW_KEY_T;
    public static final int CONTEXT = GLFW_KEY_C;

    // The side of the square and its top in the zone, in units of the world
    private static final float SQUARE = 360f;
    private static final float SQUARE_TOP = 140f;

    private final Scene scene;
    // Scene.openWindow, which only the scene can call: the window closes with the scene
    private final BiFunction<WindowConfig, WindowView, WindowContext> openWindow;
    private final DemoZoneArea area;

    private Text status;
    private String shownStatus;
    // Created for the main window, drawn in the tool window as well: its vertex array is made for each window
    private RectangleRenderer square;

    private WindowContext dialog;
    private WindowContext tools;
    // The contexts the zone opened: they close with the scene, like its windows
    private final List<Context> contexts = new ArrayList<>();

    // rect = {left, top, width, height} in units of the world; openWindow = the openWindow of the scene
    public WindowsZone(Scene scene, BiFunction<WindowConfig, WindowView, WindowContext> openWindow, float[] rect) {
        this.scene = scene;
        this.openWindow = openWindow;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Windows and contexts");
        status = area.text(DemoZoneArea.MARGIN, 60, 22);

        square = new RectangleRenderer("texture2D");
        square.setMainTextureChannel("painting");
        square.setSizePix(SQUARE, SQUARE);
        square.setPosition(new Vector2f(area.centerX() - SQUARE / 2f, area.y() + SQUARE_TOP));
        showStatus();
    }

    public void update() {
        showStatus();

        KeyboardManager keyboard = scene.context().getKeyboardManager();
        if (keyboard.keyPressed(DIALOG) && !ZoneWindows.IsOpen(scene, dialog)) {
            dialog = openWindow.apply(new WindowConfig("Dialog").setSize(640, 360)
                    .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT).setModal(true), new MessageView("Modal dialog"));
            Logger.Info(DemoPlugin.CATEGORY, "Windows2D: dialog opened");
        }

        if (keyboard.keyPressed(TOOLS) && !ZoneWindows.IsOpen(scene, tools)) {
            tools = openWindow.apply(new WindowConfig("Tools").setSize(480, 270)
                    .setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT), new SharedSquareView(square, scene.camera2D(),
                    new Vector2f(area.centerX(), area.y() + SQUARE_TOP + SQUARE / 2f)));
            Logger.Info(DemoPlugin.CATEGORY, "Windows2D: tool window opened");
        }

        // Stress2D, a scene without zones: two scenes with zones in the contexts of one engine would both register the
        // command zone, which the registry of the engine refuses
        if (keyboard.keyPressed(CONTEXT)) {
            contexts.add(scene.engine().openContext(freeContextName(), new WindowConfig("Second context")
                    .setSize(640, 360).setVirtualSize(VIRTUAL_WIDTH, VIRTUAL_HEIGHT), Stress2D::new));
            Logger.Info(DemoPlugin.CATEGORY, "Windows2D: context opened");
        }
    }

    // Written again only when it changes
    private void showStatus() {
        String text = scene.context().getInputManager().isBlocked() ? "The main window waits for the dialog"
                : "The main window is free";
        if (!text.equals(shownStatus)) {
            shownStatus = text;
            status.setText(text);
        }
    }

    // The names of the contexts are unique in the engine: one still closing keeps its name
    private String freeContextName() {
        Set<String> used = new HashSet<>();
        for (Context context : scene.engine().contexts().getContexts())
            used.add(context.getName());
        int index = 1;
        while (used.contains("second-" + index))
            ++index;
        return "second-" + index;
    }

    public void display() {
        area.display();
        square.display();
    }

    // The contexts closed by the engine after this frame (their scene and windows are unloaded there)
    public void unload() {
        area.unload();
        if (square != null) {
            square.unload();
            square = null;
        }

        for (Context opened : contexts)
            opened.requestClose();
        contexts.clear();
    }

    // A message and a closing key
    private static final class MessageView extends WindowView {
        private final String message;
        private Text text;

        MessageView(String message) {
            this.message = message;
        }

        @Override
        protected void launch(String[] args) {
            setClearColor(0.35f, 0.12f, 0.3f);

            text = new Text();
            text.setFontSize(48)
                    .setReference(EDirection.None)
                    .setAlignment(ETextAlignment.Center)
                    .setPosition(new Vector2f(VIRTUAL_WIDTH / 2f, VIRTUAL_HEIGHT / 2f))
                    .setText(message + "\nESC closes");
        }

        @Override
        public void update() {
            super.update();

            if (window().getKeyboardManager().keyPressed(GLFW_KEY_ESCAPE)) {
                Logger.Info(DemoPlugin.CATEGORY, "Windows2D: " + message + " closed by its key");
                close();
            }
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            text.display();
            setAndDisplayRealScene();
        }

        @Override
        public void unload() {
            super.unload();
            text.unload();
        }
    }

    // The renderer of the main window, drawn here too with the camera of this window, centered on it
    private static final class SharedSquareView extends WindowView {
        private final RectangleRenderer shared;
        // The camera the renderer draws with in the main window, given back after each draw here
        private final Camera2D mainCamera;
        private final Vector2f center;

        SharedSquareView(RectangleRenderer shared, Camera2D mainCamera, Vector2f center) {
            this.shared = shared;
            this.mainCamera = mainCamera;
            this.center = center;
        }

        @Override
        protected void launch(String[] args) {
            setClearColor(0.2f, 0.3f, 0.15f);
            camera2D().setViewCenter(center.x, center.y);
        }

        @Override
        public void update() {
            super.update();

            if (window().getKeyboardManager().keyPressed(GLFW_KEY_ESCAPE))
                close();
        }

        @Override
        public void display() {
            setVirtualScene();
            clear();
            shared.setReferenceCamera(camera2D());
            shared.display();
            shared.setReferenceCamera(mainCamera);
            setAndDisplayRealScene();
        }
    }
}
