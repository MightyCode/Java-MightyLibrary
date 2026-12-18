package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.scenes.camera.Camera2D;

/**
 * Draws the background or the icon of a GUI element in a rectangle, for one state (ColorDrawable, TextureDrawable,
 * SVGDrawable, or one of the game). Shared by all the elements of a style: an implementation keeps what it needs
 * per state, never per element. Main thread only.
 */
public interface IGUIDrawable {
    /**
     * Draws now in the rectangle (top left corner and size, in units of the camera: virtual pixels for the screen
     * camera of the view), as it looks in this state. Called by the elements in their display, any number of times a
     * frame, with other rectangles and states.
     */
    void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state);

    /** Releases what the drawing created (renderers, materials); called by the owner of the style, once. */
    void unload();
}
