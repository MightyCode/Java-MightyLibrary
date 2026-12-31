package io.github.mightycode.mightylib.main;

import io.github.mightycode.mightylib.resources.texture.Icon;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2i;

final class WindowCreationInfo {
    public DisplaySettings Display;
    // In WINDOWED mode, the corner of the content in the virtual desktop. Null: centered
    public Vector2i Position;
    // In WINDOWED mode: over the work area of its screen, the position and the size are those it goes back to
    public boolean Maximized;
    // Null: the size of the window when it is created
    public Vector2i VirtualSize;
    // Null: FIT
    public EScaleMode ScaleMode;
    // Null: VIRTUAL
    public ESurfaceResolution SurfaceResolution;
    // Null: black
    public Color4f BorderColor;
    public String WindowName;
    // One per size, empty for the icon of the system
    public Icon[] Icons = {};
    // Window this one belongs to (owner, centered on it), 0 for none
    public long ParentWindowId;
}
