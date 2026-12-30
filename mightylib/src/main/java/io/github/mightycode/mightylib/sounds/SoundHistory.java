package io.github.mightycode.mightylib.sounds;

// What the service remembers of a described sound, by its name: shared by all that play it, kept when it is reloaded
final class SoundHistory {
    // The name of the last variant drawn, null before the first one, and the run of the generator (SoundDraw.run) it
    // was drawn in
    private String lastVariant;
    private int run;

    // The voices that play it now
    int voices;
    // The tick at which one of them without voice was not worth any of these voices: neither is the next one
    long refusedTick = -1;

    // When the last one heard started, by the clock of the service
    double lastStart = Double.NEGATIVE_INFINITY;
    // Within a tick: the loudest of the new launches that start
    PlayedSound starter;

    // The name of the last variant drawn in this run of the generator, null for none: the same seed gives the same
    // variants, whatever was heard before
    String lastVariant(int run) {
        return this.run == run ? lastVariant : null;
    }

    // A variant drawn in this run is heard; one of a previous run, that waited to start, does not replace those of the
    // current one
    void heard(String variant, int run) {
        if (run - this.run < 0)
            return;
        lastVariant = variant;
        this.run = run;
    }
}
