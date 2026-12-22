package io.github.mightycode.mightylib.sounds;

// What the service remembers of a described sound, by its name: shared by all that play it, kept when it is reloaded
final class SoundHistory {
    // The name of the last variant drawn, null before the first one
    String lastVariant;
}
