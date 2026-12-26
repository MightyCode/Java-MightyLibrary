package io.github.mightycode.mightylib.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.VirtualSceneRenderer;
import io.github.mightycode.mightylib.main.Window;

/**
 * What a window shows while its next scene loads: the last image of the scene left, taken with its surface, or nothing
 * (the start of the program, a scene that draws in the window itself). One by scene manager. Main thread, the window
 * being the current one.
 */
final class LastImage {
    private VirtualSceneRenderer surface;

    // This surface is now released by the next one kept, or by release
    void keep(VirtualSceneRenderer surface) {
        release();
        this.surface = surface;
    }

    // The scissor is disabled. Placed as the window is now: it may have been resized since; without image, the
    // window at the color of its borders
    void display(Window window) {
        if (surface != null)
            surface.unbindFrameBuff();
        window.beginFinalPass();
        if (surface != null)
            surface.displayAgain();
    }

    void release() {
        if (surface != null)
            surface.unload();
        surface = null;
    }
}
