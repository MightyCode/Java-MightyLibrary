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

    // In INTEGER, a window as many times larger, its surface as fine as it
    public static WindowInfo createFine(int virtualWidth, int virtualHeight, int factor) {
        WindowInfo info = create(virtualWidth, virtualHeight);
        info.scaleMode = EScaleMode.INTEGER;
        info.surfaceResolution = ESurfaceResolution.WINDOW;
        setSize(info, virtualWidth * factor, virtualHeight * factor);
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
