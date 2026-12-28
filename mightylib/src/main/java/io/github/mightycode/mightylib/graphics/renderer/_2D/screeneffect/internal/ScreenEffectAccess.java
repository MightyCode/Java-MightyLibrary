package io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.screeneffect.ScreenEffects2D;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the full screen effects (AccessSlot). */
public final class ScreenEffectAccess {
    private ScreenEffectAccess() {}

    public interface IScreenEffectsAccess {
        // The chain of a view drawn on this surface (its framebuffer), in its window (Scene.enableScreenEffects2D)
        ScreenEffects2D create(IView view, FrameBuffer surface);

        // A tick of the view: the effects and the fade between two presets move by the delta of the clock
        void update(ScreenEffects2D effects);

        // The view starts drawing its surface (Scene.setVirtualScene): the chain can be applied to it
        void surfaceStarting(ScreenEffects2D effects);

        // The view ends drawing its surface, still bound (before its final pass): applied unless apply() was called
        void surfaceEnding(ScreenEffects2D effects);

        // The view is left: its GL objects deleted, its effects out of it
        void release(ScreenEffects2D effects);
    }

    private static final AccessSlot<IScreenEffectsAccess> EFFECTS = new AccessSlot<>(ScreenEffects2D.class);

    public static IScreenEffectsAccess effects() { return EFFECTS.get(); }

    public static void setEffects(IScreenEffectsAccess access) { EFFECTS.set(access); }
}
