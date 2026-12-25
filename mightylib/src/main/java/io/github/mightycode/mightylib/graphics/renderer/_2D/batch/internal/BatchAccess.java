package io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedGeometry2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.SharedRange;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.ViewCullBounds;
import io.github.mightycode.mightylib.graphics.renderer._2D.cutout.internal.IViewCutout;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.internal.IViewLight;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;
import org.joml.Matrix4fc;
import org.joml.Vector4fc;
import org.json.JSONObject;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

/** The access of the engine to the package-private members of the 2D batch (AccessSlot). */
public final class BatchAccess {
    private BatchAccess() {}

    public interface IDrawBatchAccess {
        // A batch of a view (Scene, WindowView), with the mode and the targets of its engine
        DrawBatch2D create(IBatchBackend backend);

        // The table of the states, with the batch started (DrawBatch2D.stateTable)
        BatchStateTable stateTable(DrawBatch2D batch);

        // Triangles of one state at once, limited to a region of the texture (null: no limit), with a flash (0: none)
        // (DrawBatch2D.triangles)
        void triangles(DrawBatch2D batch, int state, int layer, float depth, Matrix4fc model, float[] positions,
                       float[] textures, float[] colors, int vertexCount, int color, int[] triangleIndices,
                       int indexCount, Vector4fc region, int flash);

        // The draws of this state take triangles and vertices of SPRITE (DrawBatch2D.takesTriangles)
        boolean takesTriangles(DrawBatch2D batch, int state);

        // The box reused by the draws of the batch, cleared for a draw of this state
        ViewCullBounds cullBounds(DrawBatch2D batch, int state, Matrix4fc model, Class<?> owner);

        // Sends the draws asked so far because of cause, counted as a barrier when draws were waiting
        void barrier(DrawBatch2D batch, Object cause);

        // The context of the waiting draws is destroyed: they are dropped
        void discard(DrawBatch2D batch);

        // End of the display of the view: the draws are sent, the counters of the frame kept as the last frame's
        void endView(DrawBatch2D batch);

        // The batch for the command batch
        JSONObject describe(DrawBatch2D batch);
        // The lighting of the view of the batch (null: none), after its waiting draws are sent
        void setLight(DrawBatch2D batch, IViewLight light);
        // The cutout image of the view of the batch (null: none), after its waiting draws are sent
        void setCutout(DrawBatch2D batch, IViewCutout cutout);
    }

    public interface IViewCullBoundsAccess {
        // Before the box of a draw is asked: no box, no margin, the model matrix (null: identity), the class drawing
        ViewCullBounds clear(ViewCullBounds bounds, Matrix4fc model, Class<?> owner);
    }

    public interface ISharedRangeAccess {
        // The range of its own given a new place holding these vertices and indices (the checks of
        // SharedGeometry2D.add), its old place given back as by release: rebuilt at each frame, it allocates nothing.
        // The draws of this frame asked before draw the new place too; its slices are cut again by recut
        void rewrite(SharedGeometry2D shared, SharedRange range, ByteBuffer vertices, IntBuffer indices);

        // The slice cut again from its range as it is now (the checks of SharedRange.slice)
        void recut(SharedRange slice, int firstIndex, int indexCount);
    }

    private static final AccessSlot<IDrawBatchAccess> DRAW_BATCH = new AccessSlot<>(DrawBatch2D.class);
    private static final AccessSlot<IViewCullBoundsAccess> VIEW_CULL_BOUNDS = new AccessSlot<>(ViewCullBounds.class);

    public static IDrawBatchAccess drawBatch() { return DRAW_BATCH.get(); }

    public static void setDrawBatch(IDrawBatchAccess access) { DRAW_BATCH.set(access); }

    private static final AccessSlot<ISharedRangeAccess> SHARED_RANGES = new AccessSlot<>(SharedGeometry2D.class);

    public static ISharedRangeAccess sharedRanges() { return SHARED_RANGES.get(); }

    public static void setSharedRanges(ISharedRangeAccess access) { SHARED_RANGES.set(access); }

    public static IViewCullBoundsAccess viewCullBounds() { return VIEW_CULL_BOUNDS.get(); }

    public static void setViewCullBounds(IViewCullBoundsAccess access) { VIEW_CULL_BOUNDS.set(access); }
}
