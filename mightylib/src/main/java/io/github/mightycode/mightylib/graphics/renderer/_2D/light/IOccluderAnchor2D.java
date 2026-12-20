package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.joml.Vector2f;

/**
 * Where an occluder is, given when its lighting draws its occlusion image (once per frame): an entity, a moving
 * platform. Main thread.
 */
@FunctionalInterface
public interface IOccluderAnchor2D {
    /** Writes the center of the occluder now, in world units, into out. */
    void position(Occluder2D occluder, Vector2f out);
}
