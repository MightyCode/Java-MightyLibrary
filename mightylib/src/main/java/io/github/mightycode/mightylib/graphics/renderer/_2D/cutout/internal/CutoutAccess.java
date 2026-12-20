package io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.Cutout2D;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the cutout image (AccessSlot). */
public final class CutoutAccess {
    private CutoutAccess() {}

    public interface ICutoutAccess {
        // The cutout image of a view drawn on this surface (Scene.enableCutout2D)
        Cutout2D create(IView view, FrameBuffer surface);

        // How the draws of its view see it
        IViewCutout viewCutout(Cutout2D cutout);

        // The view starts drawing its surface (setVirtualScene): the image drawn, once per frame
        void frameStarted(Cutout2D cutout);

        // The view ends drawing its surface, still bound: the debug view drawn over it
        void surfaceEnding(Cutout2D cutout);

        // The view is left: its GL objects deleted
        void release(Cutout2D cutout);
    }

    private static final AccessSlot<ICutoutAccess> CUTOUT = new AccessSlot<>(Cutout2D.class);

    public static ICutoutAccess cutout() { return CUTOUT.get(); }

    public static void setCutout(ICutoutAccess access) { CUTOUT.set(access); }
}
