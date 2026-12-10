package io.github.mightycode.mightylib.test;

import io.github.mightycode.mightylib.main.EScaleMode;
import io.github.mightycode.mightylib.main.KitWindowAccess;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;

/**
 * Cameras without window, to check a camera of a game (a {@code FollowCamera2DComponent}, its bounds, its rounding to
 * the pixel) in a test without GL nor engine. The camera is bound to a window that was never created: its virtual size
 * and its scale mode are the ones given, its image fills it at a factor 1. In {@link EScaleMode#INTEGER}, a camera in
 * {@code EPixelSnap.AUTO} rounds its view to the virtual pixel, as in a real window of that mode.
 * <p>
 * Its view is written by its setters, as in a game: give the time of each tick to the components that move it
 * ({@code FollowCamera2DComponent.follow(seconds)}) and read its matrices.
 */
public final class TestCameras {
    private TestCameras() {}

    /**
     * A 2D camera at the origin, 1 pixel per unit (set yours with {@code setPixelsPerUnit}), in a window that was never
     * created, of the virtual size and the scale mode given.
     *
     * @param virtualWidth  in virtual pixels, at least 1
     * @param virtualHeight in virtual pixels, at least 1
     */
    public static Camera2D camera2D(int virtualWidth, int virtualHeight, EScaleMode scaleMode) {
        return new Camera2D(KitWindowAccess.detached(virtualWidth, virtualHeight, scaleMode), new Vector2f());
    }
}
