package io.github.mightycode.mightylib.sounds;

// What the service remembers of a described sound, by its name: shared by all that play it, kept when it is reloaded
final class SoundHistory {
    // The name of the last variant drawn, null before the first one
    String lastVariant;

    // The voices that play it now
    int voices;
    // The tick at which one of them without voice was not worth any of these voices: neither is the next one
    long refusedTick = -1;

    // When the last one heard started, by the clock of the service
    double lastStart = Double.NEGATIVE_INFINITY;
    // Within a tick: the loudest of the new launches that start
    PlayedSound starter;
}
