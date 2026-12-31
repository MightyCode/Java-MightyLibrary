package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.resources.sound.SoundDescription;

import java.util.BitSet;
import java.util.List;

// What the service remembers of a described sound, by its name: shared by all that play it, kept when it is reloaded
final class SoundHistory {
    // The name of the last variant drawn, null before the first one, and the run of the generator (SoundDraw.run) it
    // was drawn in
    private String lastVariant;
    private int run;
    // Its index, in the version of the description it was drawn from, and the variants of this version heard since all
    // of them were: never all
    private int lastIndex;
    private SoundDescription description;
    private final BitSet round = new BitSet();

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

    // The index of the last variant drawn in this run, -1 for none; in a new version of the description, where its name
    // is
    int lastIndex(SoundDescription description, int run) {
        String last = lastVariant(run);
        if (last == null)
            return -1;
        List<SoundDescription.Variant> variants = description.variants();
        if (lastIndex < variants.size() && variants.get(lastIndex).name().equals(last))
            return lastIndex;
        for (int i = 0; i < variants.size(); ++i) {
            if (variants.get(i).name().equals(last))
                return i;
        }
        return -1;
    }

    // Heard since all the variants were. A new run or a new version of the description starts a new round
    boolean isInRound(SoundDescription description, int index, int run) {
        return this.run == run && this.description == description && round.get(index);
    }

    // A variant drawn in this run is heard; one of a previous run, that waited to start, does not replace those of the
    // current one
    void heard(SoundDescription description, int index, int run) {
        if (run - this.run < 0)
            return;
        if (this.run != run || this.description != description)
            round.clear();
        round.set(index);
        if (round.cardinality() == description.variants().size())
            round.clear();
        lastVariant = description.variants().get(index).name();
        lastIndex = index;
        this.description = description;
        this.run = run;
    }
}
