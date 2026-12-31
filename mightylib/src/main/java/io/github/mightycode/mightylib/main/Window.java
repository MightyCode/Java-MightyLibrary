package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.internal.ScreenshotRequests;
import io.github.mightycode.mightylib.main.internal.DesktopModes;
import io.github.mightycode.mightylib.main.internal.MainAccess;
import io.github.mightycode.mightylib.main.internal.WindowPlatform;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.main.monitors.Monitors;
import io.github.mightycode.mightylib.main.monitors.VideoMode;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.lwjgl.glfw.Callbacks;
import org.lwjgl.glfw.GLFWImage;
import org.lwjgl.system.MemoryStack;

import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.system.MemoryStack.stackPush;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * A GLFW window with its OpenGL context, shown as its DisplaySettings say (windowed, exclusive fullscreen or
 * borderless). Changing the display keeps the window, its context, its objects and its input callbacks.
 */
public final class Window {
    // The engine of the window: activated around its GLFW callbacks, whichever engine reads the events of the process.
    // Its windows are created and drawn, never shown, under the test kit (Engine.isHiddenWindows)
    private final Engine engine;

    private final WindowInfo info;

    private GLContext glContext;
    // The captures asked for this window (Screenshot), failed when it is destroyed
    private final ScreenshotRequests screenshots = new ScreenshotRequests();

    // Window this one belongs to, 0 for none
    private final long parentWindowId;
    // Display applied to the window (its own copy)
    private DisplaySettings display;
    // Handle of the screen it was last placed on (of its display, else the primary one then); NULL when none is left
    private long screen;
    // Last position in WINDOWED mode, to come back there from another mode; null: centered
    private Vector2i windowedPosition;
    // Maximized in WINDOWED mode: windowedPosition and the windowed size of the display are then those it goes back to
    private boolean windowedMaximized;
    // The place of the window is read at the next frame (onMoved)
    private boolean placeReadAsked;
    // Still where its former display or an unplugged screen left it, until place(): not where the player put it
    private boolean placeWaits;
    // One per size, empty for the icon of the system
    private Icon[] icons;
    // The display was changed while the window was minimized: placed when it is restored
    private boolean displayWaitsRestore;
    // Draws the window again from its refresh callback (Context.redrawWindow), null before it joins a context
    private Runnable redrawAction;

    public WindowInfo getInfo() { return info; }

    Window(WindowCreationInfo wci, Engine engine){
        this.engine = engine;
        info = new WindowInfo();
        info.windowId = 0;

        info.windowName = wci.WindowName;
        parentWindowId = wci.ParentWindowId;
        icons = wci.Icons;
        display = wci.Display.copy();
        windowedPosition = wci.Position == null ? null : new Vector2i(wci.Position);
        windowedMaximized = wci.Maximized;
        info.mode = display.getMode();
        info.monitor = display.getMonitor();

        screen = monitorHandle();
        setSizeInfo(display.sizeOn(ScreenSize(screen)));
        info.virtualSize = wci.VirtualSize != null ? new Vector2i(wci.VirtualSize) : new Vector2i(info.size);
        info.virtualRatio = (float) info.virtualSize.x / (float) info.virtualSize.y;
        if (wci.ScaleMode != null)
            info.scaleMode = wci.ScaleMode;
        if (wci.SurfaceResolution != null)
            info.surfaceResolution = wci.SurfaceResolution;
        if (wci.BorderColor != null)
            info.borderColor.set(wci.BorderColor);
        info.updateImage();
    }

    // ---- Screen ----

    // Screen of the given settings: the chosen one, else the primary one
    static long ScreenHandle(DisplaySettings display) {
        return display.getMonitor() != null ? display.getMonitor().getHandle() : glfwGetPrimaryMonitor();
    }

    private long monitorHandle() {
        return ScreenHandle(display);
    }

    long screen() { return screen; }

    /**
     * Its screen was unplugged: the primary one from now on, NULL when none is left (the window then waits for one).
     * Placed there out of the callback of GLFW, at the next frame; a window still visible on another screen stays.
     */
    void changeScreen(EWindowMode mode, long newScreen) {
        display.setMode(mode).setMonitor(null);
        info.mode = mode;
        info.monitor = null;
        screen = newScreen;
        windowedPosition = null;
        placeWaits = true;
        DesktopModes.PROCESS.leave(info.windowId);
        if (newScreen == NULL)
            return;

        MainThread.Execute(() -> {
            if (!info.isWindowCreated())
                return;
            if (display.getMode() == EWindowMode.WINDOWED
                    && Monitors.OfWindow(info.windowId, Monitors.List()) != null) {
                placeWaits = false;
                return;
            }
            if (isMinimized())
                displayWaitsRestore = true;
            else
                place();
        });
    }

    private boolean isMinimized() {
        return glfwGetWindowAttrib(info.windowId, GLFW_ICONIFIED) == GLFW_TRUE;
    }

    private boolean isMaximized() {
        return glfwGetWindowAttrib(info.windowId, GLFW_MAXIMIZED) == GLFW_TRUE;
    }

    // Resolution of the desktop on the screen, null if unknown
    private static Vector2i ScreenSize(long monitorHandle) {
        VideoMode mode = DesktopModes.PROCESS.of(monitorHandle);
        return mode == null ? null : new Vector2i(mode.getWidth(), mode.getHeight());
    }

    // Refresh rate asked in fullscreen: the given one, else the one of the desktop on the screen
    private int refreshRate(long monitorHandle) {
        if (display.getRefreshRate() > 0)
            return display.getRefreshRate();

        VideoMode mode = DesktopModes.PROCESS.of(monitorHandle);
        return mode == null ? GLFW_DONT_CARE : mode.getRefreshRate();
    }

    // ---- Creation ----

    /**
     * Create the window and its OpenGL context, shared with the given one (the engine's hidden root context)
     * so that textures, buffers and programs are usable here too. On failure the window stays not created.
     */
    void createNewWindow(GLContext shareWith){
        if (info.windowId != 0)
            destroyWindow();

        long monitorHandle = monitorHandle();
        boolean fullscreen = display.getMode() == EWindowMode.FULLSCREEN;

        // Configure GLFW for this window
        GLContext.applyWindowHints();
        applyModeHints(display);
        if (fullscreen)
            glfwWindowHint(GLFW_REFRESH_RATE, refreshRate(monitorHandle));

        // Placed by its creation: moved once maximized, it would no longer go back to its place
        boolean maximized = display.getMode() == EWindowMode.WINDOWED && windowedMaximized;
        if (maximized) {
            glfwWindowHint(GLFW_MAXIMIZED, GLFW_TRUE);
            if (WindowPlatform.CanPlaceWindows()) {
                Vector2i position = position(monitorHandle);
                glfwWindowHint(GLFW_POSITION_X, position.x);
                glfwWindowHint(GLFW_POSITION_Y, position.y);
                keepWindowedPosition(position);
            }
        }

        // Active AntiAliasing
        glfwWindowHint(GLFW_SAMPLES, 4);

        long share = shareWith != null ? shareWith.getWindowHandle() : NULL;
        VideoMode desktop = DesktopModes.PROCESS.of(monitorHandle);
        info.windowId = glfwCreateWindow(info.size.x, info.size.y, info.windowName, fullscreen ? monitorHandle : NULL, share);

        if (info.windowId == NULL) {
            Logger.Error(Logger.CATEGORY_ENGINE, "Window \"" + info.windowName + "\" can't be created (see the GLFW error above)");
            return;
        }

        if (fullscreen)
            DesktopModes.PROCESS.enter(info.windowId, monitorHandle, desktop);

        Logger.Info(Logger.CATEGORY_ENGINE, "Window with id : " + info.windowId + " created (" + display + ")");

        // Placed while still hidden (on Wayland the compositor places it)
        if (!fullscreen && !maximized && WindowPlatform.CanPlaceWindows()) {
            Vector2i position = position(monitorHandle);
            glfwSetWindowPos(info.windowId, position.x, position.y);
            keepWindowedPosition(position);
        }

        // Above its parent, not in the task bar
        if (parentWindowId != 0)
            NativeWindowOwner.set(info.windowId, parentWindowId);

        // Resized by the user (resizable window) or by the system: the viewport follows on the next frame. The size
        // is read again, the one given can be older than a change made meanwhile (nested resizing)
        // The callbacks are freed with the window (Callbacks.glfwFreeCallbacks), there is no previous one to free
        //noinspection resource
        glfwSetFramebufferSizeCallback(info.windowId, (window, width, height) ->
                Engine.RunActivated(engine, () -> {
                    readFramebufferSize();
                    onMoved();
                }));
        //noinspection resource
        glfwSetWindowPosCallback(info.windowId, (window, x, y) -> Engine.RunActivated(engine, this::onMoved));
        //noinspection resource
        glfwSetWindowMaximizeCallback(info.windowId, (window, maximizing) ->
                Engine.RunActivated(engine, this::onMoved));
        //noinspection resource
        glfwSetWindowIconifyCallback(info.windowId, (window, iconified) ->
                Engine.RunActivated(engine, () -> onIconified(iconified)));
        // The system asks for a new image (resizing, uncovering) while the loop may be waiting
        //noinspection resource
        glfwSetWindowRefreshCallback(info.windowId, window -> {
            if (redrawAction != null)
                Engine.RunActivated(engine, redrawAction);
        });

        // Make the OpenGL context current, with the default state of the engine's contexts
        glContext = GLContext.ofWindow(info.windowName, info.windowId, shareWith);
        glContext.setVsync(display.isVsync());

        // Before it is shown: never seen with the icon of the system
        if (icons.length > 0)
            applyIcons();

        // Make the window visible (never under the test kit)
        if (!engine.isHiddenWindows())
            glfwShowWindow(info.windowId);

        readFramebufferSize();
        setViewPort(info.size.x, info.size.y);
    }

    // Border, resizing and minimizing of a window about to be created
    private static void applyModeHints(DisplaySettings display) {
        boolean windowed = display.getMode() == EWindowMode.WINDOWED;
        glfwWindowHint(GLFW_DECORATED, windowed && display.isDecorated() ? GLFW_TRUE : GLFW_FALSE);
        glfwWindowHint(GLFW_RESIZABLE, windowed && display.isResizable() ? GLFW_TRUE : GLFW_FALSE);
        glfwWindowHint(GLFW_AUTO_ICONIFY, display.minimizesOnFocusLoss() ? GLFW_TRUE : GLFW_FALSE);
    }

    // The same on an existing window
    private void applyModeAttributes() {
        boolean windowed = display.getMode() == EWindowMode.WINDOWED;
        glfwSetWindowAttrib(info.windowId, GLFW_DECORATED, windowed && display.isDecorated() ? GLFW_TRUE : GLFW_FALSE);
        glfwSetWindowAttrib(info.windowId, GLFW_RESIZABLE, windowed && display.isResizable() ? GLFW_TRUE : GLFW_FALSE);
        glfwSetWindowAttrib(info.windowId, GLFW_AUTO_ICONIFY, display.minimizesOnFocusLoss() ? GLFW_TRUE : GLFW_FALSE);
    }

    /**
     * Position of the window out of exclusive fullscreen: the corner of its screen when borderless; in a window its
     * last windowed position, else centered on its parent, else centered in the work area (without the task bar).
     */
    private Vector2i position(long monitorHandle) {
        try (MemoryStack stack = stackPush()) {
            IntBuffer x = stack.mallocInt(1), y = stack.mallocInt(1);
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1);

            if (display.getMode() == EWindowMode.BORDERLESS) {
                glfwGetMonitorPos(monitorHandle, x, y);
                return new Vector2i(x.get(0), y.get(0));
            }

            if (windowedPosition != null)
                return new Vector2i(windowedPosition);

            if (parentWindowId != 0) {
                glfwGetWindowPos(parentWindowId, x, y);
                glfwGetWindowSize(parentWindowId, width, height);
                return new Vector2i(x.get(0) + (width.get(0) - info.size.x) / 2, y.get(0) + (height.get(0) - info.size.y) / 2);
            }

            glfwGetMonitorWorkarea(monitorHandle, x, y, width, height);
            return new Vector2i(x.get(0) + Math.max(0, (width.get(0) - info.size.x) / 2),
                    y.get(0) + Math.max(0, (height.get(0) - info.size.y) / 2));
        }
    }

    // ---- Display ----

    // A copy of the display applied to the window
    public DisplaySettings getDisplay() { return display.copy(); }

    /**
     * Show the window as the settings say, at once: its OpenGL context, its objects and its input callbacks stay
     * (recreating the window would lose them all). The virtual size doesn't change. Called by
     * WindowContext.setDisplay, which keeps a single exclusive fullscreen window per screen.
     */
    void applyDisplay(DisplaySettings wanted) {
        long previousScreen = screen;
        // Asked with another size or border, it is shown as asked; without resizing, it can't be maximized
        if (!wanted.isResizable() || (display.getMode() == EWindowMode.WINDOWED
                && wanted.getMode() == EWindowMode.WINDOWED && !PlayerDisplay.IsSamePlace(display, wanted)))
            windowedMaximized = false;
        display = wanted.copy();
        info.mode = display.getMode();
        info.monitor = display.getMonitor();

        long monitorHandle = monitorHandle();
        screen = monitorHandle;
        setSizeInfo(display.sizeOn(ScreenSize(monitorHandle)));

        if (!info.isWindowCreated())
            return;

        glContext.setVsync(display.isVsync());

        boolean minimized = isMinimized();

        // Where the window was (readPlace), to come back there; a new screen centers it
        if (previousScreen != monitorHandle)
            windowedPosition = null;

        if (minimized) {
            // The system gives a restored window its former placement back, after any change made now: the display
            // is placed once the window is restored (onIconified). An exclusive fullscreen window is minimized
            // as soon as it loses the focus, so this happens with several windows.
            displayWaitsRestore = true;
            placeWaits = true;
            glfwRestoreWindow(info.windowId);
            return;
        }

        place();
    }

    // Settings that change neither the screen nor the place of the window in its mode: kept for the other modes, and
    // the vsync at once. The size the user gave to the window stays
    void keepDisplay(DisplaySettings wanted) {
        if (wanted.isVsync() != display.isVsync() && info.isWindowCreated())
            glContext.setVsync(wanted.isVsync());
        display = wanted.copy();
        info.monitor = display.getMonitor();
    }

    // Border, screen, position and size of the window as its display says
    private void place() {
        long monitorHandle = monitorHandle();
        // No screen left: placed when one is plugged in (WindowScreens)
        if (monitorHandle == NULL)
            return;
        placeWaits = false;
        if (display.getMode() != EWindowMode.FULLSCREEN)
            leaveFullscreen();
        // Else the system would keep it maximized in every mode, whatever its size
        if (isMaximized())
            restoreMaximized();
        // Not info.size, which follows the real window: a restoring changed it, and the border changes it here (the
        // system bounds a window with a border to the screen)
        Vector2i size = display.sizeOn(ScreenSize(monitorHandle));
        applyModeAttributes();
        setSizeInfo(size);

        if (display.getMode() == EWindowMode.FULLSCREEN) {
            int refreshRate = refreshRate(monitorHandle);
            DesktopModes.PROCESS.enter(info.windowId, monitorHandle, DesktopModes.PROCESS.of(monitorHandle));
            glfwSetWindowMonitor(info.windowId, monitorHandle, 0, 0, size.x, size.y, refreshRate);
        } else {
            // Wayland ignores the position, the parent is not read there
            Vector2i position = WindowPlatform.CanPlaceWindows() ? position(monitorHandle) : new Vector2i();
            glfwSetWindowMonitor(info.windowId, NULL, position.x, position.y, size.x, size.y, GLFW_DONT_CARE);
            keepWindowedPosition(position);
            if (display.getMode() == EWindowMode.WINDOWED && windowedMaximized)
                glfwMaximizeWindow(info.windowId);
        }

        // The screen may give a close resolution only
        readFramebufferSize();
        Logger.Info(Logger.CATEGORY_ENGINE, "Window \"" + info.windowName + "\" : " + display + ", " + info.size.x + "x" + info.size.y);
    }

    // The screen takes the mode of the desktop back before anything is read: its size, and the place of every screen
    private void leaveFullscreen() {
        if (glfwGetWindowMonitor(info.windowId) != NULL) {
            Vector2i position = WindowPlatform.CanPlaceWindows() ? currentPosition() : new Vector2i();
            glfwSetWindowMonitor(info.windowId, NULL, position.x, position.y, info.size.x, info.size.y, GLFW_DONT_CARE);
        }
        DesktopModes.PROCESS.leave(info.windowId);
    }

    private void restoreMaximized() {
        glfwRestoreWindow(info.windowId);
        // Windows shows a window it restores
        if (engine.isHiddenWindows())
            glfwHideWindow(info.windowId);
    }

    private void keepWindowedPosition(Vector2i position) {
        if (display.getMode() == EWindowMode.WINDOWED && WindowPlatform.CanPlaceWindows())
            windowedPosition = position;
    }

    /**
     * Where the player put the window, its size if they can resize it, and whether they maximized it: those of its
     * WINDOWED mode from now on. Read when it moves, before the display changes and at the end; nothing in the other
     * modes nor while it is minimized. Maximized, it has a place of the system: the one it goes back to stays.
     */
    void readPlace() {
        if (isWindowed()) {
            windowedMaximized = isMaximized();
            if (windowedMaximized && windowedPosition != null)
                followMaximized();
        }
        if (hasPlaceOfPlayer() && WindowPlatform.CanPlaceWindows())
            windowedPosition = currentPosition();
        readSize();
    }

    // Maximized on another screen than the one of its place: it goes back to a place on this one
    private void followMaximized() {
        MonitorInfo shown = Monitors.OfWindow(info.windowId, Monitors.List());
        if (shown != null)
            windowedPosition = WindowPlace.OnScreen(windowedPosition,
                    display.copy().setMode(EWindowMode.WINDOWED).sizeOn(null), shown);
    }

    /*
     * The window is moved, resized, maximized or restored: read out of the callback, at the next frame, once the system
     * is done (it may give the place of a maximized window before its state, and says several things for one change).
     */
    private void onMoved() {
        if (placeReadAsked)
            return;

        placeReadAsked = true;
        MainThread.Execute(() -> {
            placeReadAsked = false;
            if (!placeWaits)
                readPlace();
        });
    }

    // The size alone
    void readSize() {
        if (!hasPlaceOfPlayer() || !display.isResizable())
            return;
        try (MemoryStack stack = stackPush()) {
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1);
            glfwGetWindowSize(info.windowId, width, height);
            display.setWindowedSize(width.get(0), height.get(0));
        }
    }

    private boolean isWindowed() {
        return info.isWindowCreated() && display.getMode() == EWindowMode.WINDOWED && !isMinimized();
    }

    private boolean hasPlaceOfPlayer() { return isWindowed() && !isMaximized(); }

    // Its place in WINDOWED mode, whatever its mode now; null: centered the next time
    Vector2i windowedPosition() { return windowedPosition == null ? null : new Vector2i(windowedPosition); }

    // Maximized in WINDOWED mode, whatever its mode now
    boolean isWindowedMaximized() { return windowedMaximized; }

    // Centered on its screen the next time it is placed in WINDOWED mode
    void forgetPosition() { windowedPosition = null; }

    // Called while the system restores the window: placed out of it, at the next frame
    private void onIconified(boolean iconified) {
        if (iconified || !displayWaitsRestore)
            return;

        displayWaitsRestore = false;
        MainThread.Execute(() -> {
            if (info.isWindowCreated())
                place();
        });
    }

    private Vector2i currentPosition() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer x = stack.mallocInt(1), y = stack.mallocInt(1);
            glfwGetWindowPos(info.windowId, x, y);
            return new Vector2i(x.get(0), y.get(0));
        }
    }

    private void readFramebufferSize() {
        try (MemoryStack stack = stackPush()) {
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1);
            glfwGetFramebufferSize(info.windowId, width, height);

            // A minimized window has an empty framebuffer: the last size stays
            if (width.get(0) > 0 && height.get(0) > 0)
                setSizeInfo(new Vector2i(width.get(0), height.get(0)));
        }
    }

    // In place: scenes and cameras keep the reference of getSizeRef
    private void setSizeInfo(Vector2i size) {
        info.size.set(size);
        info.ratio = (float) size.x / (float) size.y;
        // Not yet there while the constructor reads the size
        if (info.virtualSize != null)
            info.updateImage();
    }

    // ---- Frame ----

    void setRedrawAction(Runnable redrawAction) {
        this.redrawAction = redrawAction;
    }

    public boolean wantExit(){
        return glfwWindowShouldClose(info.windowId) && info.isWindowCreated();
    }


    // The OpenGL context of the window must be current; the events are polled once for all the windows (glfwPollEvents)
    public void swapBuffers(){
        glfwSwapBuffers(info.windowId);
    }

    public void swapBuffersAndPollEvents(){
        glfwSwapBuffers(info.windowId);
        glfwPollEvents();
    }


    public void setTitle(String title){
        if (info.isWindowCreated()){
            info.windowName = title;
            glfwSetWindowTitle(info.windowId, info.windowName);
        }
    }

    /**
     * The icon of the window, in one image or in several sizes (16, 32, 48 pixels...): the system takes the closest one
     * to the size it shows. None: the icon of the system. An icon not loaded is reported and left out. Does nothing on
     * Wayland, where the icon comes from the {@code .desktop} file of the application.
     */
    public void setIcon(Icon... icons){
        this.icons = icons.clone();
        if (info.isWindowCreated())
            applyIcons();
    }

    private void applyIcons() {
        if (!WindowPlatform.CanSetWindowIcon())
            return;

        List<Icon> loaded = new ArrayList<>();
        for (Icon icon : icons) {
            if (icon.getPixels() != null)
                loaded.add(icon);
            else
                Logger.Warn(Logger.CATEGORY_RESOURCES, "The icon " + icon.getDataName() + " is not loaded: not set");
        }
        if (loaded.isEmpty()) {
            // The icon already there stays when none of those given can be set
            if (icons.length == 0)
                glfwSetWindowIcon(info.windowId, null);
            return;
        }

        // GLFW copies the pixels during the call
        try (GLFWImage.Buffer images = GLFWImage.malloc(loaded.size())) {
            for (int i = 0; i < loaded.size(); ++i) {
                Icon icon = loaded.get(i);
                images.get(i).set(icon.getWidth(), icon.getHeight(), icon.getPixels());
            }
            glfwSetWindowIcon(info.windowId, images);
        }
    }

    // The OpenGL context of this window, where the objects that are not shared (vertex arrays, framebuffers) live
    GLContext getGLContext() { return glContext; }

    // The other packages of the engine reach it through MainAccess
    static {
        MainAccess.setWindow(new MainAccess.IWindowAccess() {
            @Override
            public GLContext glContext(Window window) { return window.getGLContext(); }

            @Override
            public ScreenshotRequests screenshots(Window window) { return window.screenshots; }
        });
    }

    // The captures asked for this window, read at the end of its display (Context.swapWindows)
    ScreenshotRequests screenshots() {
        return screenshots;
    }

    // Make the OpenGL context of this window the current one
    public void bindWindow() {
        glContext.makeCurrent();
    }


    /**
     * Destroy the current window and its OpenGL context.
     */
    public void destroyWindow(){
        screenshots.cancelAll();

        if (glContext != null) {
            glContext.destroy();
            glContext = null;
        }

        if (info.isWindowCreated()) {
            // Callbacks set on this window (inputs, framebuffer size): their native part is freed with it
            Callbacks.glfwFreeCallbacks(info.windowId);
            glfwDestroyWindow(info.windowId);
            DesktopModes.PROCESS.leave(info.windowId);
            Logger.Info(Logger.CATEGORY_ENGINE, "Window with id : " + info.windowId + " deleted");
            info.windowId = 0;
        }
    }


    public void setSize(Vector2f size){
        setSize(size.x, size.y);
    }
    public void setSize(float width, float height){
        setSize((int)width, (int)height);
    }
    public void setWidth(int width){
        setSize(width, info.size.y);
    }
    public void setHeight(int height){
        setSize(info.size.x, height);
    }


    /** The size in WINDOWED mode: applied now in a window, kept for later in the other modes. */
    public void setSize(int width, int height){
        display.setWindowedSize(width, height);
        if (display.getMode() != EWindowMode.WINDOWED)
            return;

        setSizeInfo(new Vector2i(width, height));
        if (info.isWindowCreated()) {
            glfwSetWindowSize(info.windowId, width, height);
            readFramebufferSize();
        }
    }


    public void setVirtualSize(int virtualWidth, int virtualHeight){
        info.virtualSize.x = virtualWidth;
        info.virtualSize.y = virtualHeight;
        info.virtualRatio = (float) info.virtualSize.x / (float) info.virtualSize.y;
        info.updateImage();
    }

    /** How the virtual scene is scaled to the window, from the next frame. */
    public void setScaleMode(EScaleMode mode){
        info.scaleMode = Objects.requireNonNull(mode, "scale mode");
        info.updateImage();
    }

    /** How fine the surface of the virtual scene is, from the next frame. */
    public void setSurfaceResolution(ESurfaceResolution resolution){
        info.surfaceResolution = Objects.requireNonNull(resolution, "surface resolution");
    }

    /** The color of the window around the image of the virtual scene (copied). */
    public void setBorderColor(Color4f color){
        info.borderColor.set(color);
    }

    /**
     * The viewport of a framebuffer of the virtual size made by the game. Not for the surface of a view, which may be
     * finer (ESurfaceResolution.WINDOW): setVirtualScene sets its own.
     */
    public void setVirtualViewport(){
        setViewPort(info.virtualSize.x, info.virtualSize.y);
    }


    // The image of the virtual scene in the window (WindowInfo.getImageRect)
    public void setRealViewport(){
        setViewPort(info.fit.x(), info.fit.glY(), info.fit.width(), info.fit.height());
    }

    /**
     * Start of the final pass, on the framebuffer of the window (scissor disabled): the whole window cleared with the
     * border color, then the viewport of the image. The clear color of the context stays the border color: each view
     * applies its own again before its display.
     */
    public void beginFinalPass(){
        GLContext.current().bindWindowFramebuffer();
        setViewPort(0, 0, info.size.x, info.size.y);
        glClearColor(info.borderColor.getR(), info.borderColor.getG(), info.borderColor.getB(), info.borderColor.getA());
        GLContext.ClearColorAndDepth();
        setRealViewport();
    }

    /**
     * Set the 2D view.
     */
    public static void glEnable2D() {
        int[] vPort = new int[4];

        glGetIntegerv(GL_VIEWPORT, vPort);

        glMatrixMode(GL_PROJECTION);
        glPushMatrix();
        glLoadIdentity();

        glOrtho(0, vPort[2], vPort[3], 0, -1, 1);
        glMatrixMode(GL_MODELVIEW);
        glPushMatrix();
        glLoadIdentity();
    }

    /**
     * Set the 3D view.
     */
    public static void glDisable2D() {
        glMatrixMode(GL_PROJECTION);
        glPopMatrix();
        glMatrixMode(GL_MODELVIEW);
        glPopMatrix();
    }

    private void setViewPort(int width, int height){
        setViewPort(0, 0, width, height);
    }

    private void setViewPort(int x, int y, int w, int h){
        GLContext.setViewport(x, y, w, h);
    }
}
