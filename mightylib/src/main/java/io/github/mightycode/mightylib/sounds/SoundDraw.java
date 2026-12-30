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

    /**
     * The index of a variant, by their weights, never the last one drawn if there is another.
     *
     * @param last the name of the last one drawn, null for none
     */
    int variant(List<SoundDescription.Variant> variants, String last) {
        double total = Weights(variants, last);
        String excluded = last;
        // Only the last one: played again
        if (total == 0) {
            excluded = null;
            total = Weights(variants, null);
        }

        double left = random.nextDouble() * total;
        int drawn = -1;
        for (int i = 0; i < variants.size(); ++i) {
            SoundDescription.Variant variant = variants.get(i);
            if (variant.name().equals(excluded))
                continue;
            drawn = i;
            left -= variant.weight();
            if (left < 0)
                break;
        }
        return drawn;
    }

    private static double Weights(List<SoundDescription.Variant> variants, String excluded) {
        double total = 0;
        for (int i = 0; i < variants.size(); ++i) {
            SoundDescription.Variant variant = variants.get(i);
            if (!variant.name().equals(excluded))
                total += variant.weight();
        }
        return total;
    }

    // Where a value is in its range, from 0 to 1
    float part() {
        return random.nextFloat();
    }

    static float Between(float min, float max, float part) {
        return min + (max - min) * part;
    }
}
