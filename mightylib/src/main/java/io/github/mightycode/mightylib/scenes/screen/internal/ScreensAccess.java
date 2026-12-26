package io.github.mightycode.mightylib.scenes.screen.internal;

import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.ScreenStack;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the screens (AccessSlot). */
public final class ScreensAccess {
    private ScreensAccess() {}

    /** What a scene does with its stack. */
    public interface IStackOfScene {
        ScreenStack create(Scene scene);

        // Once a tick, after the update of the scene: the screen on top, then the changes asked
        void update(ScreenStack stack);

        // Whether a screen is to be drawn at this frame
        boolean isDrawn(ScreenStack stack);

        // The screens, from the bottom to the top, on the target and the viewport bound (the surface of the scene)
        void display(ScreenStack stack);

        // Once a frame, on the window: their debug drawings, then the end of their views
        void endFrame(ScreenStack stack);

        // The scene is left: every screen is closed at once, whatever its transition, nothing is opened any more
        void close(ScreenStack stack);

        // After close, once what comes next is loaded: the batches the screens held are given back
        void unloadBatches(ScreenStack stack);

        // The same scene is set again after it was left
        void reopen(ScreenStack stack);
    }

    private static final AccessSlot<IStackOfScene> STACK = new AccessSlot<>(ScreenStack.class);

    public static IStackOfScene stack() { return STACK.get(); }

    public static void setStack(IStackOfScene access) { STACK.set(access); }
}
