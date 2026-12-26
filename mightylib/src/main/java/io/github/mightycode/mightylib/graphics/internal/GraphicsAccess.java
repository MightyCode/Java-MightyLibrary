package io.github.mightycode.mightylib.graphics.internal;

import io.github.mightycode.mightylib.graphics.GLResources;
import io.github.mightycode.mightylib.resources.internal.IGLElementSink;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/** The access of the engine to the package-private members of the package graphics (AccessSlot). */
public final class GraphicsAccess {
    private GraphicsAccess() {}

    public interface IGLResourcesAccess {
        // Strict resources (Resources.setStrict, set by the engine): a GL element that fails is reported as an error
        void setStrict(GLResources glResources, boolean strict);

        /*
         * The state shared by the elements of a type, created by the factory at the first call (main thread), one per
         * class, told when the loading is idle and deleted with GLResources.
         */
        <T extends IGLSharedState> T shared(GLResources glResources, Class<T> type, Supplier<T> factory);

        // Where the batches of the resources hold their GL elements (Resources, through ResourcesAccess)
        IGLElementSink elementSink(GLResources glResources);

        // The share group of the engine's windows, read at each call (null without window): set by the engine
        void setShareGroup(GLResources glResources, Supplier<GLShareGroup> shareGroup);

        // The share group of the engine's windows, null without window (commands gl and stats)
        GLShareGroup shareGroup(GLResources glResources);

        // Whether a scene is loading (or none is there yet): what is asked otherwise comes late, a line says it
        void setSceneLoading(GLResources glResources, BooleanSupplier sceneLoading);
    }

    private static final AccessSlot<IGLResourcesAccess> GL_RESOURCES = new AccessSlot<>(GLResources.class);

    public static IGLResourcesAccess glResources() { return GL_RESOURCES.get(); }

    public static void setGLResources(IGLResourcesAccess access) { GL_RESOURCES.set(access); }
}
