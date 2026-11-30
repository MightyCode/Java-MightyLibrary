package io.github.mightycode.mightylib.resources.internal;

import io.github.mightycode.mightylib.resources.ResourceLoader;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

import java.util.List;

/** The access of the other packages of the engine to the package-private members of the package resources (AccessSlot). */
public final class ResourcesAccess {
    private ResourcesAccess() {}

    public interface IResourcesAccess {
        // The loaders, in their order (those of the plugins, the engine first); unmodifiable
        List<ResourceLoader> loaders(Resources resources);

        // Where the batches hold the GL elements of their data (GLResources); null: nothing is sent to the card
        void setGLElementSink(Resources resources, IGLElementSink sink);
    }

    private static final AccessSlot<IResourcesAccess> RESOURCES = new AccessSlot<>(Resources.class);

    public static IResourcesAccess resources() { return RESOURCES.get(); }

    public static void setResources(IResourcesAccess access) { RESOURCES.set(access); }
}
