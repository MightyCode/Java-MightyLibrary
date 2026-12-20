package io.github.mightycode.mightylib.graphics.renderer._2D.light.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the 2D lighting (AccessSlot). */
public final class LightAccess {
    private LightAccess() {}

    public interface ILightingAccess {
        // The lighting of a view drawn on this surface (its framebuffer), in this window (Scene.enableLighting2D)
        Lighting2D create(IView view, FrameBuffer surface);

        // How the draws of its view see it
        IViewLight viewLight(Lighting2D lighting);

        // The view starts drawing its surface (setVirtualScene): the light image drawn, once per frame
        void frameStarted(Lighting2D lighting);

        // The surface was just cleared to this color (Scene.clear): drawn again, lit, unless setClearLit(false)
        void cleared(Lighting2D lighting, float[] clearColor);

        // The view ends drawing its surface, still bound (before its final pass): the debug views drawn over it
        void surfaceEnding(Lighting2D lighting);

        // The view is left: its GL objects deleted
        void release(Lighting2D lighting);
    }

    private static final AccessSlot<ILightingAccess> LIGHTING = new AccessSlot<>(Lighting2D.class);

    public static ILightingAccess lighting() { return LIGHTING.get(); }

    public static void setLighting(ILightingAccess access) { LIGHTING.set(access); }
}
