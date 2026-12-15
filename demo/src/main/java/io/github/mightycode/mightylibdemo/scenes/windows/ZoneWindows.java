package io.github.mightycode.mightylibdemo.scenes.windows;

import io.github.mightycode.mightylib.main.WindowContext;
import io.github.mightycode.mightylib.scenes.Scene;

// What the zones that open windows share
final class ZoneWindows {
    // The virtual size of the windows the zones open
    static final int VIRTUAL_WIDTH = 1280;
    static final int VIRTUAL_HEIGHT = 720;

    private ZoneWindows() {}

    // A window of the context of the scene still open: a closed one is not in the list of the context anymore
    static boolean IsOpen(Scene scene, WindowContext window) {
        return window != null && scene.context().getContext().getWindows().contains(window);
    }
}
