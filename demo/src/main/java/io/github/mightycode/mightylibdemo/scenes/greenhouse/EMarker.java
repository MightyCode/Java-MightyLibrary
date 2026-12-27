package io.github.mightycode.mightylibdemo.scenes.greenhouse;

import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.ArrayList;
import java.util.List;

/** The colors of the frame around the selected bed. */
public enum EMarker {
    WHITE(1f, 1f, 1f),
    YELLOW(1f, 0.9f, 0.2f),
    CYAN(0.3f, 0.95f, 1f),
    PINK(1f, 0.5f, 0.85f),
    ORANGE(1f, 0.6f, 0.15f),
    BLUE(0.35f, 0.55f, 1f);

    private final Color4f color;

    EMarker(float red, float green, float blue) { color = new Color4f(red, green, blue, 1f); }

    /** A copy. */
    public Color4f color() { return color.copy(); }

    static List<Color4f> Colors() {
        List<Color4f> colors = new ArrayList<>();
        for (EMarker marker : values())
            colors.add(marker.color());
        return colors;
    }
}
