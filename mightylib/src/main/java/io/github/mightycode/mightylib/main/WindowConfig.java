package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;

/**
 * How a window is created: the main window of a context (Engine.openContext) or a window opened by it
 * (Context.openWindow). Every setter returns the configuration.
 */
public final class WindowConfig {
    private String title = "";
    private DisplaySettings display = new DisplaySettings();
    // Null: the size of the window when it is created
    private Vector2i virtualSize;
    // Null: the default of the project (EngineConfig.setScaleMode)
    private EScaleMode scaleMode;
    // Null: the default of the project (EngineConfig.setSurfaceResolution)
    private ESurfaceResolution surfaceResolution;
    private Color4f borderColor = new Color4f(0, 0, 0, 1);

    // Empty: those of the project (EngineConfig.setIconName)
    private Icon[] icons = {};

    // In WINDOWED mode; null: centered (PlayerDisplay)
    private Vector2i position;
    private boolean maximized;

    // Null: the main window of the context
    private WindowContext parent;
    private boolean modal;
    private boolean persistent;
    // Null: only the main window of the main context stops the engine when closed
    private Boolean closesEngine;
    // The default bindings of the plugins (EngineRegistry.inputs) in this window; those of the engine always are
    private boolean projectInputs = true;

    public WindowConfig() {}

    public WindowConfig(String title) {
        this.title = title;
    }

    public WindowConfig setTitle(String title) {
        this.title = title;
        return this;
    }

    /**
     * Mode and fine settings of the display (a copy is kept): replaces all of them, also those given before by the
     * shortcuts (setSize, setWindowMode, setMonitor).
     */
    public WindowConfig setDisplay(DisplaySettings display) {
        this.display = display.copy();
        return this;
    }

    // Shortcut of DisplaySettings.setMode
    public WindowConfig setWindowMode(EWindowMode mode) {
        display.setMode(mode);
        return this;
    }

    // Shortcut of DisplaySettings.setWindowedSize: the size in WINDOWED mode
    public WindowConfig setSize(int width, int height) {
        display.setWindowedSize(width, height);
        return this;
    }

    // Shortcut of DisplaySettings.setMonitor, null for the primary screen
    public WindowConfig setMonitor(MonitorInfo monitor) {
        display.setMonitor(monitor);
        return this;
    }

    public WindowConfig setVirtualSize(int width, int height) {
        if (width <= 0 || height <= 0)
            throw new IllegalArgumentException("The virtual size of a window must be positive: " + width + "x" + height);

        this.virtualSize = new Vector2i(width, height);
        return this;
    }

    /**
     * How the virtual scene is scaled to the window; null (the default) for the default of the project
     * (EngineConfig.setScaleMode).
     */
    public WindowConfig setScaleMode(EScaleMode scaleMode) {
        this.scaleMode = scaleMode;
        return this;
    }

    /**
     * How fine the surface of the virtual scene is; null (the default) for the default of the project
     * (EngineConfig.setSurfaceResolution).
     */
    public WindowConfig setSurfaceResolution(ESurfaceResolution surfaceResolution) {
        this.surfaceResolution = surfaceResolution;
        return this;
    }

    /** The color of the window around the image of the virtual scene, black by default (a copy is kept). */
    public WindowConfig setBorderColor(Color4f borderColor) {
        this.borderColor = borderColor.copy();
        return this;
    }

    /**
     * The icon of the window, already loaded, in one image or in several sizes ({@link Window#setIcon}); none (by
     * default) for the icon of the project ({@link EngineConfig#setIconName}).
     */
    public WindowConfig setIcon(Icon... icons) {
        this.icons = icons.clone();
        return this;
    }

    /** The window this one belongs to: it stays above it, is centered on it and closes with it. */
    public WindowConfig setParent(WindowContext parent) {
        this.parent = parent;
        return this;
    }

    /** While open, the parent (and its own parents) receive no input. */
    public WindowConfig setModal(boolean modal) {
        this.modal = modal;
        return this;
    }

    /** By default, a window is closed when the scene that opened it is left; a persistent one stays until closed. */
    public WindowConfig setPersistent(boolean persistent) {
        this.persistent = persistent;
        return this;
    }

    /** Closing this window stops the engine (true by default for the main window of the main context only). */
    public WindowConfig setClosesEngine(boolean closesEngine) {
        this.closesEngine = closesEngine;
        return this;
    }

    /** False when the window has no action of the project: its inputs stay empty. */
    public WindowConfig setProjectInputs(boolean projectInputs) {
        this.projectInputs = projectInputs;
        return this;
    }

    public String getTitle() { return title; }

    // A copy
    public DisplaySettings getDisplay() { return display.copy(); }

    // Null when not given: the size of the window when it is created
    public Vector2i getVirtualSize() { return virtualSize != null ? new Vector2i(virtualSize) : null; }

    // Null when not given: the default of the project
    public EScaleMode getScaleMode() { return scaleMode; }

    // Null when not given: the default of the project
    public ESurfaceResolution getSurfaceResolution() { return surfaceResolution; }

    // A copy
    public Color4f getBorderColor() { return borderColor.copy(); }

    /** A copy of the icons given to {@link #setIcon}, empty for the icon of the project. */
    public Icon[] getIcon() { return icons.clone(); }

    public WindowContext getParent() { return parent; }

    public boolean isModal() { return modal; }

    public boolean isPersistent() { return persistent; }

    public Boolean getClosesEngine() { return closesEngine; }

    public boolean hasProjectInputs() { return projectInputs; }

    WindowConfig setPosition(Vector2i position) {
        this.position = position;
        return this;
    }

    WindowConfig setMaximized(boolean maximized) {
        this.maximized = maximized;
        return this;
    }

    // The display may differ from the asked one (ContextManager.allowedDisplay)
    WindowCreationInfo toCreationInfo(long parentWindowId, DisplaySettings display, EScaleMode defaultScaleMode,
                                      ESurfaceResolution defaultSurfaceResolution, Icon[] projectIcons) {
        WindowCreationInfo info = new WindowCreationInfo();
        info.Display = display.copy();
        info.Position = position;
        info.Maximized = maximized;
        info.VirtualSize = getVirtualSize();
        info.ScaleMode = scaleMode != null ? scaleMode : defaultScaleMode;
        info.SurfaceResolution = surfaceResolution != null ? surfaceResolution : defaultSurfaceResolution;
        info.BorderColor = getBorderColor();
        info.WindowName = title;
        info.Icons = icons.length > 0 ? icons.clone() : projectIcons;
        info.ParentWindowId = parentWindowId;
        return info;
    }
}
