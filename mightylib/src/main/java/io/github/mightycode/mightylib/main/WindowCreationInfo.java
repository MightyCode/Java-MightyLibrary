package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;

final class WindowCreationInfo {
    public DisplaySettings Display;
    // Null: the size of the window when it is created
    public Vector2i VirtualSize;
    // Null: FIT
    public EScaleMode ScaleMode;
    // Null: black
    public Color4f BorderColor;
    public String WindowName;
    // Window this one belongs to (owner, centered on it), 0 for none
    public long ParentWindowId;
}
