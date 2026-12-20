package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.joml.Vector2f;

/**
 * Where a light is drawn, given when its lighting draws its light image (once per frame): an entity, a moving
 * platform. Main thread.
 */
@FunctionalInterface
public interface ILightAnchor2D {
    /** Writes the position of the light now, in world units, into out. */
    void position(Light2D light, Vector2f out);
}
