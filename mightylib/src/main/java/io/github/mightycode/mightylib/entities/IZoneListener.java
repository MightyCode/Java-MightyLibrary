package io.github.mightycode.mightylib.entities;

/**
 * Receives the entries and the exits of the zone of an entity ({@link ArcadeZoneComponent#setListener}), during the
 * update of that entity: a method may do anything, removing entities included. Every method does nothing by default.
 */
public interface IZoneListener {
    /** An entity is in the zone and was not at the last update of the zone. */
    default void onZoneEnter(Entity other) {
        // Nothing by default
    }

    /**
     * An entity told by {@link #onZoneEnter} is no longer in the zone: once for each entry, also when it left its world
     * ({@link Entity#isInWorld()} is then false) or its body the physics.
     */
    default void onZoneExit(Entity other) {
        // Nothing by default
    }
}
