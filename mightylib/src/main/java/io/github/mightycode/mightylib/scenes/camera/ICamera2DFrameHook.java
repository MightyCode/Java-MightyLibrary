package io.github.mightycode.mightylib.scenes.camera;

/**
 * Places a {@link Camera2D} at each frame drawn, before its view is read: the camera that follows draws its center
 * between two ticks there ({@link Camera2D#setDrawnViewCenter}). Called by every view that draws the camera, on the
 * main thread of its engine, through {@link Camera2D#prepareFrame()}.
 */
@FunctionalInterface
public interface ICamera2DFrameHook {
    /** The frame drawn now begins: place the camera for it. */
    void beforeFrame(Camera2D camera);
}
