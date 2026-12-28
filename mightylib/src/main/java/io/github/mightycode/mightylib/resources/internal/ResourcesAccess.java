package io.github.mightycode.mightylib.resources.internal;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the engine to the package-private members of the package resources (AccessSlot). */
public final class ResourcesAccess {
    private ResourcesAccess() {}

    public interface IResourcesAccess {
        // The loaders, in their order (those of the plugins, the engine first); unmodifiable
        List<ResourceLoader> loaders(Resources resources);

        // Where the batches hold the GL elements of their data (GLResources); null: nothing is sent to the card
        void setGLElementSink(Resources resources, IGLElementSink sink);

        // Main thread, before Resources.init: those of these data that exist, loaded at once and held by the owner
        <T extends DataType> List<T> loadBeforeInit(Resources resources, Class<T> type, List<String> names,
                                                    String owner);

        // Main thread: the owner holds the data, loaded and on the card with everything it draws (or its fallback)
        boolean isReady(Resources resources, DataType data, String owner);

        // Main thread, at a draw: neither loaded nor failed, nothing is drawn meanwhile. Reported once by data when
        // nothing holds it: nothing reads it, it would stay missing without a word
        boolean isAwaited(DataType data);
    }

    private static final AccessSlot<IResourcesAccess> RESOURCES = new AccessSlot<>(Resources.class);

    public static IResourcesAccess resources() { return RESOURCES.get(); }

    public static void setResources(IResourcesAccess access) { RESOURCES.set(access); }
}
