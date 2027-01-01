package io.github.mightycode.mightylib.main;

/**
 * How fine the surface a window draws its virtual scene on is (WindowConfig.setSurfaceResolution,
 * WindowContext.setSurfaceResolution). The virtual pixel stays the unit of the sizes, the positions, the camera, the
 * mouse, the scissor and the strokes in EStrokeUnit.VIRTUAL_PIXELS, whose edges only get finer; the full screen
 * effects count in pixels of the surface. Only acts where the image is scaled by a whole factor (EScaleMode.INTEGER,
 * not its FIT fallback).
 */
public enum ESurfaceResolution {
    /** The virtual size: the view moves by whole virtual pixels, everything is drawn in the pixels of the game. */
    VIRTUAL,
    /**
     * The size of the image in the window: a pixel art texture keeps its big pixels, but the view, the parallax layers
     * and the sprites move by window pixels. What is rotated, smoothed or vector (shapes, SVG, texts) gets finer than
     * the pixels of the game.
     */
    WINDOW;

    // Case-insensitive, null if unknown
    public static ESurfaceResolution FromText(String text) {
        for (ESurfaceResolution resolution : values()) {
            if (resolution.name().equalsIgnoreCase(text))
                return resolution;
        }

        return null;
    }
}
