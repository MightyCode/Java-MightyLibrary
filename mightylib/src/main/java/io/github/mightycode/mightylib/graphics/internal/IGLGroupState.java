package io.github.mightycode.mightylib.graphics.internal;

/**
 * State kept by a share group for a part of the engine (the upload of the textures), one per class, created at its
 * first use (GLShareGroup.state). Main thread.
 */
public interface IGLGroupState {
    // The group ends, its root context current: delete the GL objects kept for the group (GenDeleteResources)
    void groupEnding();
}
