package io.github.mightycode.mightylib.main;

/**
 * How the virtual scene of a window is scaled to the window (WindowConfig.setScaleMode,
 * WindowContext.setScaleMode). The image keeps its ratio and is centered; the rest of the window is filled with
 * the border color.
 */
public enum EScaleMode {
    /** As large as the window allows, by any factor: the virtual scene is filtered linearly. */
    FIT,
    /**
     * The largest whole factor (1, 2, 3...) that fits: one virtual pixel is a square of whole window pixels, filtered
     * to the nearest one, for pixel art. A window smaller than the virtual size falls back to FIT.
     */
    INTEGER;

    // Case-insensitive, null if unknown
    public static EScaleMode FromText(String text) {
        for (EScaleMode mode : values()) {
            if (mode.name().equalsIgnoreCase(text))
                return mode;
        }

        return null;
    }
}
