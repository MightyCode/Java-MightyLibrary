package io.github.mightycode.mightylibdemo.scenes.greenhouse;

/**
 * What a bed of the greenhouse holds: time alone takes it from GROWING to WITHERED. UNKNOWN: a seed of a mod that is not
 * there any more, which the time does not change.
 */
public enum EBedState {
    EMPTY,
    GROWING,
    RIPE,
    WITHERED,
    UNKNOWN
}
