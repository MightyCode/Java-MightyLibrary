package io.github.mightycode.mightylib.main;

// Windows that were never created, for the tests of other packages: a virtual size, a size and a scale mode, no GL
public final class WindowInfoTestAccess {
    private WindowInfoTestAccess() {}

    public static WindowInfo create(int virtualWidth, int virtualHeight) {
        WindowInfo info = new WindowInfo();
        info.size.set(virtualWidth, virtualHeight);
        info.virtualSize.set(virtualWidth, virtualHeight);
        info.updateImage();
        return info;
    }

    public static void setSize(WindowInfo info, int width, int height) {
        info.size.set(width, height);
        info.updateImage();
    }

    public static void setSurfaceResolution(WindowInfo info, ESurfaceResolution resolution) {
        info.surfaceResolution = resolution;
    }

    public static void setScaleMode(WindowInfo info, EScaleMode mode) {
        info.scaleMode = mode;
        info.updateImage();
    }
}
