package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.graphics.color.ERenderColorSpace;
import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;

import static org.lwjgl.glfw.GLFW.glfwFocusWindow;

// The debug window of the tweaks (command tweak window): one by engine, kept when the scene changes, its panel over
// the whole window, drawn in its real pixels and made again when its size changes; its state (node chosen, folds,
// search, separator) taken back from the player folder in debug mode
final class TweakWindowView extends WindowView {
    static final int WIDTH = 900;
    static final int HEIGHT = 680;
    // The panel keeps at least this size: a smaller window shows it reduced
    static final int MIN_WIDTH = 480;
    static final int MIN_HEIGHT = 300;
    static final String TITLE = "Tweaks";

    private final Engine engine;
    private final EngineTweaks state;
    private TweakInspectorModel model;
    private TweakWindowState store;
    private TweakPanel panel;

    private TweakWindowView(Engine engine, EngineTweaks state) {
        this.engine = engine;
        this.state = state;
    }

    // Opens the window of the engine, or brings it to the front when open (main thread of the engine, with a window)
    static String Open(Engine engine) {
        EngineTweaks state = EngineTweaks.of(engine);
        TweakWindowView open = state.window();
        if (open != null) {
            glfwFocusWindow(open.window().getWindow().getInfo().getWindowId());
            return "The window of the tweaks is already open";
        }

        TweakWindowView view = new TweakWindowView(engine, state);
        state.setWindow(view);
        WindowConfig config = new WindowConfig(TITLE)
                .setDisplay(new DisplaySettings().setWindowedSize(WIDTH, HEIGHT).setResizable(true))
                .setVirtualSize(WIDTH, HEIGHT).setScaleMode(EScaleMode.FIT)
                .setBorderColor(new Color4f(0.08f, 0.08f, 0.1f, 1f))
                .setPersistent(true).setProjectInputs(false);
        try {
            engine.contexts().requireMainWindow().getContext().openWindow(config, view);
        } catch (RuntimeException e) {
            state.setWindow(null);
            throw e;
        }
        return "Window of the tweaks opened";
    }

    @Override
    protected void launch(String[] args) {
        // Drawn straight on the window: its colors are written as they are
        setColorSpace(ERenderColorSpace.GAMMA);
        model = new TweakInspectorModel(engine);
        store = TweakWindowState.Of(engine.config().getMode(), engine.playerData());
        if (store != null)
            store.load(model);
        panel = new TweakPanel(window(), WIDTH, HEIGHT, model, store);
    }

    TweakPanel panel() {
        return panel;
    }

    // One pixel of the panel is one pixel of the window: a larger window shows more rows, without borders
    private void followWindowSize() {
        Window window = window().getWindow();
        Vector2i size = window.getInfo().getSizeRef();
        // Minimized
        if (size.x <= 0 || size.y <= 0)
            return;
        int width = Math.max(MIN_WIDTH, size.x);
        int height = Math.max(MIN_HEIGHT, size.y);
        Vector2i shown = window.getInfo().getVirtualSizeRef();
        if (shown.x == width && shown.y == height)
            return;

        window.setVirtualSize(width, height);
        screenCamera2D().updateProjection();
        camera2D().updateProjection();
        panel.unload();
        panel = new TweakPanel(window(), width, height, model, store);
    }

    @Override
    public void update() {
        followWindowSize();
        super.update();
        panel.update();
    }

    @Override
    public void display() {
        // The window cleared with its border color, that of the background
        window().getWindow().beginFinalPass();
        panel.display();
    }

    @Override
    public void unload() {
        if (panel != null) {
            panel.unload();
            panel = null;
        }
        super.unload();
        if (state.window() == this)
            state.setWindow(null);
    }
}
