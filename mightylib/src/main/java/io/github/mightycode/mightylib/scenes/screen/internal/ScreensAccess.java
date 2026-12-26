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

        // The scene is left: every screen is closed at once, whatever its transition, nothing is opened any more
        void close(ScreenStack stack);

        // The same scene is set again after it was left
        void reopen(ScreenStack stack);
    }

    private static final AccessSlot<IStackOfScene> STACK = new AccessSlot<>(ScreenStack.class);

    public static IStackOfScene stack() { return STACK.get(); }

    public static void setStack(IStackOfScene access) { STACK.set(access); }
}
