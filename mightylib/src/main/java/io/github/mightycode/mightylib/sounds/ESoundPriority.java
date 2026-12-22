package io.github.mightycode.mightylib.sounds;

/**
 * Which sounds keep a voice of the device when there are more sounds than voices: the lowest priority gives its voice
 * first, then the least loud sound, then the oldest.
 */
public enum ESoundPriority {
    LOW,
    NORMAL,
    HIGH,
    /** Never gives its voice to another sound (a music, a dialogue): for a few sounds only. */
    ALWAYS
}
