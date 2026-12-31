package io.github.mightycode.mightylib.physics.arcade;

/**
 * Receives the entries and the exits of an {@link ArcadeZone} ({@link ArcadeZone#setListener}), at the end of each
 * step, after the events of the bodies ({@link IArcadeListener}), on the thread of the step: the exits of every zone
 * of the world first, then the entries. A method may change the bodies and the zones, remove or add some, but not step
 * the world. Every method does nothing by default.
 */
public interface IArcadeZoneListener {
    /** A body is in the zone at the end of this step, and was not the last time the listener was told. */
    default void onZoneEnter(ArcadeZone zone, ArcadeBody body) {
        // Nothing by default
    }

    /**
     * A body told by {@link #onZoneEnter} is no longer in the zone: once for each entry, also when it was taken out of
     * the world ({@link ArcadeBody#isInWorld()} is then false) or the zone was disabled.
     */
    default void onZoneExit(ArcadeZone zone, ArcadeBody body) {
        // Nothing by default
    }
}
