package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.main.internal.ViewportFit;
import io.github.mightycode.mightylib.main.monitors.MonitorInfo;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4i;

/**
 * What is known of a window: its GLFW handle, its size and its ratio, its virtual size and where the virtual scene is
 * drawn in it (scale mode, image rectangle, border color).
 */
public final class WindowInfo {
    public boolean isWindowCreated() { return windowId != 0; }

    long windowId;
    public long getWindowId() { return windowId; }

    Vector2i size;
    public Vector2i getSizeRef() { return size; }
    public Vector2i getSizeCopy() { return new Vector2i(size); }

    float ratio;
    public float getRatio() { return ratio; }

    Vector2i virtualSize;
    public Vector2i getVirtualSizeRef() { return virtualSize; }
    public Vector2i getVirtualSizeCopy() { return new Vector2i(virtualSize); }

    float virtualRatio;
    public float getVirtualRatio() { return virtualRatio; }

    String windowName;
    public String getWindowName() { return windowName; }

    EWindowMode mode;
    public EWindowMode getWindowMode() { return mode; }

    // Screen of the display settings, null for the primary one
    MonitorInfo monitor;
    public MonitorInfo getMonitor() { return monitor; }

    EScaleMode scaleMode = EScaleMode.FIT;
    /** How the virtual scene is scaled to the window. */
    public EScaleMode getScaleMode() { return scaleMode; }

    ESurfaceResolution surfaceResolution = ESurfaceResolution.VIRTUAL;
    /** How fine the surface of the virtual scene is asked to be ({@link #getSurfaceScale} says what is applied). */
    public ESurfaceResolution getSurfaceResolution() { return surfaceResolution; }

    // Changed in place: the window keeps its reference
    final Color4f borderColor = new Color4f(0, 0, 0, 1);
    /** The color of the window around the image (a copy). */
    public Color4f getBorderColor() { return borderColor.copy(); }

    // The image of the virtual scene in the window, computed again when the size, the virtual size or the mode change
    final ViewportFit fit = new ViewportFit();

    /** Window pixels per virtual pixel, whole when the INTEGER mode found a factor. */
    public float getScaleFactor() { return fit.scale(); }

    /** True when one virtual pixel is a square of whole window pixels (INTEGER mode, not its FIT fallback). */
    public boolean isIntegerScaled() { return fit.isInteger(); }

    /**
     * Pixels of the surface of the virtual scene per virtual pixel, on each axis: the scale factor with
     * {@link ESurfaceResolution#WINDOW} when it is whole ({@link #isIntegerScaled}), 1 otherwise.
     */
    public int getSurfaceScale() {
        return surfaceResolution == ESurfaceResolution.WINDOW && fit.isInteger() ? Math.round(fit.scale()) : 1;
    }

    /**
     * The image of the virtual scene in the window, in framebuffer pixels from the top left: x, y, width, height
     * written in dest, returned.
     */
    public Vector4i getImageRect(Vector4i dest) {
        return dest.set(fit.x(), fit.y(), fit.width(), fit.height());
    }

    // The same rectangle with its bottom from the bottom of the window, as glViewport wants it
    public int getImageGLY() { return fit.glY(); }

    /**
     * A position in window pixels (origin at the top left) to virtual coordinates, unbounded: negative or beyond the
     * virtual size on the borders. Written in dest, returned.
     */
    public Vector2f windowToVirtual(float windowX, float windowY, Vector2f dest) {
        return dest.set(fit.toVirtualX(windowX, virtualSize.x), fit.toVirtualY(windowY, virtualSize.y));
    }

    /** A position in window pixels (origin at the top left) is on the image of the virtual scene. */
    public boolean isOnImage(float windowX, float windowY) { return fit.contains(windowX, windowY); }

    void updateImage() {
        fit.compute(size.x, size.y, virtualSize.x, virtualSize.y, scaleMode);
    }

    WindowInfo(){
        windowId = 0;
        size = new Vector2i();
        ratio = 0;
        virtualSize = new Vector2i();
        virtualRatio = 0;
        windowName = "";
        mode = EWindowMode.WINDOWED;
    }
}
