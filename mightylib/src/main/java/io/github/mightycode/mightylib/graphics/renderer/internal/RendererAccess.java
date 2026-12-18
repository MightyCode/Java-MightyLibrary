package io.github.mightycode.mightylib.graphics.renderer.internal;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.internal.BatchStateTable;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the package renderer (AccessSlot). */
public final class RendererAccess {
    private RendererAccess() {}

    public interface IMaterialAccess {
        /*
         * The id of the part of the material in the 2D batches of the table (its batch program, textures, state and
         * values), -1 when its draws can't be batched now. Main thread.
         */
        int batchPart(Material material, BatchStateTable table);
    }

    public interface IRendererAccess {
        /*
         * Draws the renderer with this material instead of its own (retained, the previous one released), null for
         * its own again; material() and setMaterial stay its own. Main thread.
         */
        void setDrawMaterial(Renderer renderer, Material material);
    }

    private static final AccessSlot<IMaterialAccess> MATERIAL = new AccessSlot<>(Material.class);
    private static final AccessSlot<IRendererAccess> RENDERER = new AccessSlot<>(Renderer.class);

    public static IMaterialAccess material() { return MATERIAL.get(); }

    public static void setMaterial(IMaterialAccess access) { MATERIAL.set(access); }

    public static IRendererAccess renderer() { return RENDERER.get(); }

    public static void setRenderer(IRendererAccess access) { RENDERER.set(access); }
}
