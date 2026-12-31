package io.github.mightycode.mightylib.sounds;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.random.internal.RandomAccess;
import io.github.mightycode.mightylib.resources.sound.SoundDescription;

import java.util.List;
import java.util.Random;

// What is drawn at the launch of a described sound. Its generator is its own: the sounds do not change the draws of the
// game. Nothing is allocated
final class SoundDraw {
    private final Random random;

    SoundDraw(Random random) {
        this.random = random;
    }

    // Changes each time the generator goes back to a seed or a state; always the same for one of Java
    int run() {
        return random instanceof SeededRandom ? RandomAccess.seeded().runs((SeededRandom) random) : 0;
    }

    // The index of the variant the next launch plays, in the order of the description
    int variant(SoundDescription description, SoundHistory history) {
        int run = run();
        List<SoundDescription.Variant> variants = description.variants();
        if (description.order() == ESoundOrder.SEQUENCE)
            return (history.lastIndex(description, run) + 1) % variants.size();

        // By their weights, never the last one heard if there is another
        String excluded = history.lastVariant(run);
        double total = Weights(description, history, run, excluded);
        // Only the last one: played again
        if (total == 0) {
            excluded = null;
            total = Weights(description, history, run, null);
        }

        double left = random.nextDouble() * total;
        int drawn = -1;
        for (int i = 0; i < variants.size(); ++i) {
            SoundDescription.Variant variant = variants.get(i);
            if (IsOut(description, history, run, i, excluded))
                continue;
            drawn = i;
            left -= variant.weight();
            if (left < 0)
                break;
        }
        return drawn;
    }

    private static double Weights(SoundDescription description, SoundHistory history, int run, String excluded) {
        double total = 0;
        for (int i = 0; i < description.variants().size(); ++i) {
            if (!IsOut(description, history, run, i, excluded))
                total += description.variants().get(i).weight();
        }
        return total;
    }

    private static boolean IsOut(SoundDescription description, SoundHistory history, int run, int index,
                                 String excluded) {
        return description.variants().get(index).name().equals(excluded)
                || (description.order() == ESoundOrder.SHUFFLE && history.isInRound(description, index, run));
    }

    // Where a value is in its range, from 0 to 1
    float part() {
        return random.nextFloat();
    }

    static float Between(float min, float max, float part) {
        return min + (max - min) * part;
    }
}
