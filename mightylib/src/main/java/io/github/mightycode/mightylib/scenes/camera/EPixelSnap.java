package io.github.mightycode.mightylib.scenes.camera;

/**
 * Whether a 2D camera rounds its position to the pixel of the surface it is drawn on (the virtual pixel, or the window
 * pixel with ESurfaceResolution.WINDOW) when it writes its view (Camera2D.setPixelSnap): the position kept stays
 * precise, only the drawing is aligned, so pixel art does not shimmer when the camera moves.
 */
public enum EPixelSnap {
    /** Rounded when the window of the camera is in INTEGER scale mode (the default). */
    AUTO,
    /** Always rounded. */
    ON,
    /** Never rounded. */
    OFF
}
