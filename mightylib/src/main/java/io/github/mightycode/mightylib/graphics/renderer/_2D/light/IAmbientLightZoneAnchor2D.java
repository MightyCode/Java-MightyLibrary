package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import org.joml.Vector2f;

/**
 * Where a zone of ambient light is, given when its lighting draws its light image (once per frame): an entity, a
 * moving room. Main thread.
 */
@FunctionalInterface
public interface IAmbientLightZoneAnchor2D {
    /** Writes the center of the zone now, in world units, into out. */
    void position(AmbientLightZone2D zone, Vector2f out);
}
