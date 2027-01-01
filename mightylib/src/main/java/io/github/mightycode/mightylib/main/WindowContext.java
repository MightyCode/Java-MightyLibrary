package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.internal.GpuFrameTimer;
import io.github.mightycode.mightylib.inputs.IInputManager;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.inputs.MouseManager;
import io.github.mightycode.mightylib.scenes.camera.Camera3D;
import io.github.mightycode.mightylib.scenes.camera.Camera3DCreationInfo;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

/**
 * One window of a context with what belongs to it: its OpenGL context, its inputs and its clipboard.
 * The main window of a context is drawn by the scene of the context, the others by a WindowView.
 */
public final class WindowContext {
    private final int id;
    private final Context owner;
    private final String name;
    private final Window window;
    private final IInputManager inputManager;
    private final KeyboardManager keyboardManager;
    private final MouseManager mouseManager;

    private final SystemInfo systemInfo;

    private final boolean closesEngine;
    // What draws in the window, null for the main one (drawn by the scene)
    private final WindowView view;
    // Place in the tree of the windows of the context, set when it joins it
    private WindowTree.Node<WindowContext> node;

    private boolean closeRequested;
    // The GPU time of its frames, in its OpenGL context
    private final GpuFrameTimer gpuTimer = new GpuFrameTimer();

    WindowContext(int id,
                  Context owner,
                  String name,
                  boolean closesEngine,
                  WindowView view,
                  Window window,
                  IInputManager inputManager,
                  KeyboardManager keyboardManager,
                  MouseManager mouseManager){

        this.id = id;
        this.owner = owner;
        this.name = name;
        this.closesEngine = closesEngine;
        this.view = view;
        this.window = window;
        this.inputManager = inputManager;
        this.keyboardManager = keyboardManager;
        this.mouseManager = mouseManager;

        // No window in the tests
        this.systemInfo = new SystemInfo(this.window == null ? null : this.window.getInfo());
    }

    // The context (scene and windows) this window belongs to
    public Context getContext() { return owner; }

    // Number of the window in the engine, never reused: what the commands call it
    public int getId() { return id; }

    public String getName() { return name; }

    public Window getWindow() { return window; }

    /** A copy of the display of the window, with the size the player gave to it in WINDOWED mode. Main thread. */
    public DisplaySettings getDisplay() {
        window.readSize();
        return window.getDisplay();
    }

    /**
     * Show the window as the settings say, at once (its OpenGL context, objects and inputs stay). Without a screen,
     * the window stays on its own; a screen unplugged since is replaced by the primary one. A second exclusive fullscreen window on a screen becomes borderless.
     */
    public void setDisplay(DisplaySettings display) {
        setDisplay(display, false);
    }

    // Centered: not where the player left it
    void setDisplay(DisplaySettings display, boolean centered) {
        boolean leavesWindowed = window.getInfo().getWindowMode() == EWindowMode.WINDOWED
                && display.getMode() != EWindowMode.WINDOWED;
        window.readPlace();
        if (centered)
            window.forgetPosition();
        ContextManager contexts = owner.engine().contexts();
        DisplaySettings wanted = contexts.screens().withoutUnplugged(display).copy();
        if (display.getMonitor() == null)
            wanted.setMonitor(contexts.screens().screenOf(window));

        window.applyDisplay(contexts.allowedDisplay(window, name, wanted));
        PlayerDisplay playerDisplay = owner.engine().playerDisplay();
        if (leavesWindowed && playerDisplay != null)
            playerDisplay.savePlace(this);
    }

    // Only the mode changes, the other settings of the window stay
    public void setWindowMode(EWindowMode mode) {
        setDisplay(getDisplay().setMode(mode));
    }

    /** How the virtual scene is scaled to the window, from the next frame. */
    public void setScaleMode(EScaleMode mode) {
        window.setScaleMode(mode);
    }

    /** How fine the surface of the virtual scene is, from the next frame; only acts in INTEGER. */
    public void setSurfaceResolution(ESurfaceResolution resolution) {
        window.setSurfaceResolution(resolution);
    }

    /** The color of the window around the image of the virtual scene (copied), from the next frame. */
    public void setBorderColor(Color4f color) {
        window.setBorderColor(color);
    }

    public IInputManager getInputManager() { return inputManager; }
    public KeyboardManager getKeyboardManager() { return keyboardManager; }
    public MouseManager getMouseManager() { return mouseManager; }

    public SystemInfo getSystemInfo() { return systemInfo; }

    // True for the window drawn by the scene of the context
    public boolean isMain() { return view == null; }

    // The view drawing in this window, null for the main window
    public WindowView getView() { return view; }

    // The window this one belongs to, null for the main window of a context
    public WindowContext getParent() {
        return node == null || node.parent == null ? null : node.parent.value;
    }

    public boolean isModal() { return node != null && node.modal; }

    // A modal window is open below this one: it receives no input
    public boolean isBlocked() { return inputManager.isBlocked(); }

    /**
     * Whether the window has the focus of the system: the keyboard goes to it. Main thread. See Context.isFocused for
     * a game with several windows.
     */
    public boolean isFocused() { return owner.engine().contexts().isFocused(this); }

    public boolean closesEngine() { return closesEngine; }

    GpuFrameTimer gpuTimer() { return gpuTimer; }

    void setNode(WindowTree.Node<WindowContext> node) { this.node = node; }

    /** Ask to close the window: done by the engine at the end of the current frame, with the windows below it. */
    public void requestClose() { closeRequested = true; }

    // The user closed the window, or the code asked for it
    boolean shouldClose() {
        return closeRequested || window.wantExit();
    }

    public Camera3D createCamera(Camera3DCreationInfo info){
        return new Camera3D(window.getInfo(), info.fovDegrees, info.initialPosition);
    }


    // The inputs of the tick that starts (ContextManager.updateInputs)
    public void updateInputs(){
        inputManager.updateInputs();
    }


    public void unload(){
        gpuTimer.release();
        window.destroyWindow();
    }
}
