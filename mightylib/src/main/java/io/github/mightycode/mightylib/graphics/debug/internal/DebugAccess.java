package io.github.mightycode.mightylib.graphics.debug.internal;

import io.github.mightycode.mightylib.graphics.debug.DebugDraw2D;
import io.github.mightycode.mightylib.graphics.debug.DebugDraws;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.main.IView;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the debug drawings (AccessSlot). */
public final class DebugAccess {
    private DebugAccess() {}

    public interface IDebugDraw2DAccess {
        // The drawings of a view, registered in the debug drawings of its engine (named for the command debugdraw)
        DebugDraw2D create(DebugDraws owner, IView view, String viewName);

        // A tick of update of the view starts: the drawings of one frame asked by the previous tick are dropped
        void updateStarted(DebugDraw2D drawings);

        // End of the display of the view, once per frame: the drawings alive drawn in the batch after a barrier
        void drawFrame(DebugDraw2D drawings, DrawBatch2D batch);

        // The view is left or its window closed: the drawings are dropped, the materials released
        void delete(DebugDraw2D drawings);
    }

    private static final AccessSlot<IDebugDraw2DAccess> DEBUG_DRAW_2D = new AccessSlot<>(DebugDraw2D.class);

    public static IDebugDraw2DAccess debugDraw2D() { return DEBUG_DRAW_2D.get(); }

    public static void setDebugDraw2D(IDebugDraw2DAccess access) { DEBUG_DRAW_2D.set(access); }
}
