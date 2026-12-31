package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.console.internal.ConsoleAccess;
import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.GLShareGroup;
import io.github.mightycode.mightylib.inputs.Controls;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.IInputManagerFactory;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.InputManager;
import io.github.mightycode.mightylib.inputs.InputPlayers;
import io.github.mightycode.mightylib.inputs.InputRegistry;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.inputs.internal.InputsAccess;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.replay.internal.ReplaysAccess;
import io.github.mightycode.mightylib.resources.source.ResourceSources;

import io.github.mightycode.mightylib.utils.Logger;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.lwjgl.glfw.GLFW.GLFW_FOCUSED;
import static org.lwjgl.glfw.GLFW.GLFW_TRUE;
import static org.lwjgl.glfw.GLFW.glfwGetWindowAttrib;

/**
 * The contexts of the engine, the gamepads they share and the hidden OpenGL context that all their windows share
 * their objects with.
 */
public final class ContextManager {
    // Copy on write: a scene can open a context while the engine goes through them
    private final List<Context> contexts = new CopyOnWriteArrayList<>();
    private Context mainContext;
    private GamepadManager gamepadManager;
    // Who plays with what, created with the first inputs
    private InputPlayers inputPlayers;
    // Where the gamepad mappings are read (null in the tests without engine)
    private ResourceSources resourceSources;
    private int lastWindowId;
    // The actions and axes of the engine (set by the engine before its first context), bound in each window
    private InputRegistry inputRegistry = new InputRegistry().freeze();
    // The inputs the player chose, bound in each window (null in the tests without engine)
    private Controls controls;
    // Creates the input manager of each window (set by the engine from the registry)
    private IInputManagerFactory inputManagerFactory = InputManager::new;
    // Hidden context that every window shares its objects with, created with the first window
    private GLContext rootGLContext;
    // The inputs of an engine without window: no device, only the simulated actions and axes (null with windows)
    private IInputManager headlessInputs;
    // Test kit (simulateFocus)
    private WindowContext simulatedFocus;
    private boolean simulatedFocusLost;

    // The engine of these contexts: its gamepads are read as its configuration says, whatever engine the thread that
    // asks for them first rests on
    private final Engine engine;
    private final WindowScreens screens = new WindowScreens(this);

    ContextManager(Engine engine) {
        this.engine = engine;
    }

    // The screens connected, followed from the start of GLFW (Engine) to unload
    WindowScreens screens() { return screens; }

    // The options of the player keep the main window where it went (PlayerDisplay)
    void screenLost(Window window) {
        PlayerDisplay playerDisplay = engine.playerDisplay();
        WindowContext main = getMainWindow();
        if (playerDisplay != null && main != null && main.getWindow() == window)
            playerDisplay.screenLost();
    }

    void setInputRegistry(InputRegistry inputRegistry) {
        this.inputRegistry = inputRegistry;
    }

    // Before the first window
    void setControls(Controls controls) {
        this.controls = controls;
        InputsAccess.controls().setWindows(controls, this::rebind);
    }

    // The player changed the inputs of these actions
    private void rebind(Collection<InputAction> actions) {
        if (headlessInputs != null)
            headlessInputs.rebind(actions);
        for (Context context : contexts) {
            for (WindowContext window : context.getWindows())
                window.getInputManager().rebind(actions);
        }
    }

    void setInputManagerFactory(IInputManagerFactory inputManagerFactory) {
        this.inputManagerFactory = inputManagerFactory;
    }

    GLContext rootGLContext() {
        if (rootGLContext == null)
            rootGLContext = GLContext.createRoot();

        return rootGLContext;
    }

    // The share group of the windows, null while there is no root context (no window yet, or the last one destroyed)
    GLShareGroup shareGroupOrNull() {
        GLContext root = rootGLContext;
        return root == null ? null : root.group();
    }

    // ---- Creation ----

    /** The context of the engine configuration, with its main window. */
    Context createMainContext(Engine engine, WindowConfig windowConfig) {
        if (mainContext != null)
            throw new IllegalStateException("The main context already exists");

        mainContext = createContext(engine, "Main", true, windowConfig);
        return mainContext;
    }

    // Null when the main window can't be created
    Context createContext(Engine engine, String name, boolean main, WindowConfig windowConfig) {
        for (Context existing : contexts) {
            if (existing.getName().equals(name))
                throw new IllegalArgumentException("A context is already called " + name);
        }

        Context context = new Context(engine, name, main);

        boolean closesEngine = windowConfig.getClosesEngine() != null ? windowConfig.getClosesEngine() : main;
        WindowContext window = createWindowContext(context, windowConfig.getTitle(), closesEngine, null, windowConfig, 0);
        if (window == null)
            return null;

        context.setMainWindow(window);
        contexts.add(context);
        engine.lifecycle().windowOpened(window);
        return context;
    }

    // Null when the window can't be created. Its inputs are the default bindings of the registry (those of the game
    // when the window has the inputs of the game: WindowConfig.hasProjectInputs).
    WindowContext createWindowContext(Context owner, String name, boolean closesEngine, WindowView view,
                                      WindowConfig config, long parentWindowId) {
        DisplaySettings display = screens.withoutUnplugged(config.getDisplay());
        if (display.getMonitor() == null)
            display.setMonitor(defaultMonitor(parentWindowId));
        display = allowedDisplay(null, config.getTitle(), display);

        Window window = new Window(config.toCreationInfo(parentWindowId, display,
                owner.engine().config().getScaleMode(), owner.engine().config().getSurfaceResolution(),
                owner.engine().projectIcons()), owner.engine());
        window.createNewWindow(rootGLContext());
        if (!window.getInfo().isWindowCreated())
            return null;

        KeyboardManager keyboardManager = new KeyboardManager(window.getInfo());
        MouseManager mouseManager = new MouseManager(window.getInfo());
        if (inputPlayers == null)
            inputPlayers = new InputPlayers(inputRegistry, getGamepadManager());
        IInputManager inputManager = inputManagerFactory.create(keyboardManager, mouseManager, inputPlayers,
                inputRegistry, controls);
        inputManager.bindDefaults(config.hasProjectInputs());

        WindowContext windowContext = new WindowContext(++lastWindowId, owner, name, closesEngine, view, window,
                inputManager, keyboardManager, mouseManager);
        window.setRedrawAction(() -> owner.redrawWindow(windowContext));
        return windowContext;
    }

    // The engine without window: one input manager without device, the defaults of the game bound (its scripts and its
    // code read the actions of the game, the tests simulate them)
    void createHeadlessInputs() {
        if (headlessInputs != null)
            throw new IllegalStateException("The inputs without window already exist");

        inputPlayers = new InputPlayers(inputRegistry, null);
        headlessInputs = inputManagerFactory.create(null, null, inputPlayers, inputRegistry, controls);
        headlessInputs.bindDefaults(true);
    }

    // Null with windows
    IInputManager headlessInputs() { return headlessInputs; }

    // Screen of a window created without one: the one of its parent, else the one of the main window (null: primary)
    private MonitorInfo defaultMonitor(long parentWindowId) {
        for (Context context : contexts) {
            for (WindowContext window : context.getWindows()) {
                if (parentWindowId != 0 && window.getWindow().getInfo().getWindowId() == parentWindowId)
                    return screens.screenOf(window.getWindow());
            }
        }

        WindowContext main = getMainWindow();
        return main == null ? null : screens.screenOf(main.getWindow());
    }

    /**
     * A screen shows one exclusive fullscreen window at most: two would fight for its video mode. A window asking
     * for a screen already taken by another one becomes borderless instead.
     *
     * @param self the window being changed, null for a window being created
     */
    DisplaySettings allowedDisplay(Window self, String title, DisplaySettings wanted) {
        WindowContext other = windowOnSameScreen(self, wanted);
        if (other == null)
            return wanted;

        Logger.Warn(Logger.CATEGORY_CONFIG, "Window \"" + title + "\" : its screen already shows \"" + other.getName()
                + "\" in exclusive fullscreen, borderless instead");
        return wanted.copy().setMode(EWindowMode.BORDERLESS);
    }

    // The other window in exclusive fullscreen on the screen of this wanted exclusive fullscreen, null without any
    WindowContext windowOnSameScreen(Window self, DisplaySettings wanted) {
        if (wanted.getMode() != EWindowMode.FULLSCREEN)
            return null;

        long screen = Window.ScreenHandle(wanted);
        for (Context context : contexts) {
            for (WindowContext other : context.getWindows()) {
                Window window = other.getWindow();
                if (window == self || !window.getInfo().isWindowCreated()
                        || window.getInfo().getWindowMode() != EWindowMode.FULLSCREEN)
                    continue;

                if (window.screen() == screen)
                    return other;
            }
        }

        return null;
    }

    // ---- Access ----

    public Context getMainContext() { return mainContext; }

    // The main window of the main context, null before the engine opens it
    public WindowContext getMainWindow() {
        return mainContext == null ? null : mainContext.getMainWindow();
    }

    // The main window, for the code that runs once the engine is started (services, loop, scenes)
    public WindowContext requireMainWindow() {
        WindowContext main = getMainWindow();
        if (main == null)
            throw new IllegalStateException("No main window: the engine is not started");

        return main;
    }

    public Context getContext(String name) {
        for (Context context : contexts) {
            if (context.getName().equals(name))
                return context;
        }

        return null;
    }

    public List<Context> getContexts() { return new ArrayList<>(contexts); }

    // Gamepads don't belong to a window : one manager for all the contexts, created with the first one (GLFW initialized)
    public GamepadManager getGamepadManager(){
        if (gamepadManager == null) {
            gamepadManager = new GamepadManager(engine);
            gamepadManager.init();
            String mappings = ReadMappings(resourceSources);
            if (mappings != null && gamepadManager.addMappings(mappings))
                Logger.Info(Logger.CATEGORY_INPUT, "Gamepad mappings loaded from " + GamepadManager.MAPPINGS_FILE);
        }

        return gamepadManager;
    }

    /**
     * The mappings file of the sources (GamepadManager.MAPPINGS_FILE); null when it is absent (nothing to do, not an
     * error), unreadable (one line) or without sources (tests).
     */
    static String ReadMappings(ResourceSources sources) {
        if (sources == null || sources.size(GamepadManager.MAPPINGS_FILE) < 0)
            return null;

        try {
            return sources.readString(GamepadManager.MAPPINGS_FILE);
        } catch (IOException e) {
            Logger.Warn(Logger.CATEGORY_INPUT, "Gamepad mappings file " + GamepadManager.MAPPINGS_FILE + " can't be read : "
                    + e.getMessage());
            return null;
        }
    }

    // Set by the engine before the first context: the gamepad mappings are read there
    void setResourceSources(ResourceSources resourceSources) {
        this.resourceSources = resourceSources;
    }

    // ---- Run by the engine ----

    // A window of the engine has the focus of the system (the gamepads stop rumbling without it)
    boolean hasFocusedWindow() {
        // An engine of the test kit may have no window at all
        if (engine.isRealDevicesIgnored())
            return !simulatedFocusLost;

        for (Context context : contexts) {
            for (WindowContext window : context.getWindows()) {
                if (isFocused(window))
                    return true;
            }
        }
        return false;
    }

    // Test kit, its real devices ignored: the window that has the focus, null for none; the main one at the start and
    // once the given one is closed
    void simulateFocus(WindowContext window) {
        simulatedFocusLost = window == null;
        simulatedFocus = window;
    }

    /** The main window has the focus of the keyboard: that of the recording during a replay. */
    public boolean isFocusedMainWindow() {
        WindowContext main = getMainWindow();
        return main != null && isFocused(main);
    }

    boolean isFocused(WindowContext window) {
        if (engine.replays() != null && window == getMainWindow()
                && ReplaysAccess.replays().isReplaying(engine.replays()))
            return ReplaysAccess.replays().isReplayFocused(engine.replays());

        if (engine.isRealDevicesIgnored()) {
            boolean open = simulatedFocus != null && simulatedFocus.getContext().getWindows().contains(simulatedFocus);
            return !simulatedFocusLost && window == (open ? simulatedFocus : getMainWindow());
        }

        long id = window.getWindow().getInfo().getWindowId();
        return id != 0 && glfwGetWindowAttrib(id, GLFW_FOCUSED) == GLFW_TRUE;
    }

    // The console in its own window: it serves every context, whichever has it
    boolean isConsoleFocused() {
        for (Context context : contexts) {
            for (WindowContext window : context.getWindows()) {
                if (ConsoleAccess.console().isConsole(window.getView()) && isFocused(window))
                    return true;
            }
        }
        return false;
    }

    // At the start of a tick: gamepads, then the inputs of all the windows (or those without window), the "pressed"
    // states of the tick renewed
    void updateInputs() {
        if (gamepadManager != null)
            gamepadManager.updateInputs();
        if (headlessInputs != null)
            headlessInputs.updateInputs();

        for (Context context : contexts) {
            for (WindowContext window : context.getWindows())
                window.updateInputs();
        }
    }

    /**
     * Close what the users closed.
     *
     * @return true when a window that stops the engine was closed
     */
    boolean processClosures() {
        boolean stopEngine = false;
        for (Context context : contexts) {
            if (context.processClosedWindows())
                stopEngine = true;
        }

        for (Context context : contexts) {
            if (context.isCloseRequested() && context != mainContext)
                closeContext(context);
        }

        return stopEngine;
    }

    // The scene, the windows and the batches of the scene of a secondary context are freed, the others go on
    private void closeContext(Context context) {
        Logger.Info(Logger.CATEGORY_ENGINE, "Close context " + context.getName());
        contexts.remove(context);

        context.unloadViews();
        context.getSceneManager().releaseSceneResources();
        context.destroyMainWindow();

        // Back to the main window: the code that goes on expects an OpenGL context
        WindowContext main = getMainWindow();
        if (main != null && main.getWindow().getInfo().isWindowCreated())
            main.getWindow().bindWindow();
    }

    // What every context shows is unloaded, each with its window's OpenGL context current
    void unloadViews() {
        for (Context context : contexts)
            context.unloadViews();
    }

    // The windows and the shared OpenGL context are destroyed after everything they show
    void unload() {
        screens.stop();
        for (Context context : contexts)
            context.destroyMainWindow();

        // After the windows: the shared objects live as long as the root context
        if (rootGLContext != null) {
            rootGLContext.destroyRoot();
            rootGLContext = null;
        }

        inputPlayers = null;
        if (gamepadManager != null) {
            gamepadManager.unload();
            gamepadManager = null;
        }
    }
}
