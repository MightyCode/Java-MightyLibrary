package io.github.mightycode.mightylib.main;

import org.apiguardian.api.API;

import java.util.Objects;

import static org.apiguardian.api.API.Status.INTERNAL;

/** Bridge of the test kit to the package-private state of a window description. Not for the games. */
@API(status = INTERNAL)
public final class KitWindowAccess {
    private KitWindowAccess() {}

    // A window that was never created (no GLFW, no GL): its size is its virtual size, its image fills it at a factor 1
    public static WindowInfo detached(int virtualWidth, int virtualHeight, EScaleMode scaleMode) {
        if (virtualWidth <= 0 || virtualHeight <= 0)
            throw new IllegalArgumentException("virtual size " + virtualWidth + " x " + virtualHeight);

        WindowInfo info = new WindowInfo();
        info.windowName = "detached";
        info.size.set(virtualWidth, virtualHeight);
        info.ratio = (float) virtualWidth / (float) virtualHeight;
        info.virtualSize.set(virtualWidth, virtualHeight);
        info.virtualRatio = info.ratio;
        info.scaleMode = Objects.requireNonNull(scaleMode, "scale mode");
        info.updateImage();
        return info;
    }
}
