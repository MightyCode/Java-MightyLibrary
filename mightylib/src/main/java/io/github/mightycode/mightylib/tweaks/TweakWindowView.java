package io.github.mightycode.mightylib.tweaks;

import io.github.mightycode.mightylib.main.DisplaySettings;
import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.main.WindowConfig;
import io.github.mightycode.mightylib.main.WindowView;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import static org.lwjgl.glfw.GLFW.glfwFocusWindow;

// The debug window of the tweaks (command tweak window): one by engine, kept when the scene changes, its panel over
// the whole window; its state (node chosen, folds, search, separator) taken back from the player folder in debug mode
final class TweakWindowView extends WindowView {
    static final int WIDTH = 900;
    static final int HEIGHT = 680;
    static final String TITLE = "Tweaks";

    private final Engine engine;
    private final EngineTweaks state;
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
        // Resizable: the panel keeps its virtual size and the image follows the window
        WindowConfig config = new WindowConfig(TITLE).setSize(WIDTH, HEIGHT).setVirtualSize(WIDTH, HEIGHT)
                .setDisplay(new DisplaySettings().setResizable(true)).setScaleMode(EScaleMode.FIT)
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
        setClearColor(0.08f, 0.08f, 0.1f);
        TweakInspectorModel model = new TweakInspectorModel(engine);
        TweakWindowState store = TweakWindowState.Of(engine.config().getMode(), engine.playerData());
        if (store != null)
            store.load(model);
        panel = new TweakPanel(window(), WIDTH, HEIGHT, model, store);
    }

    @Override
    public void update() {
        super.update();
        panel.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        panel.display();
        setAndDisplayRealScene();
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
