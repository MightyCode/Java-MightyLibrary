package io.github.mightycode.mightylib.random.internal;

import io.github.mightycode.mightylib.random.SeededRandom;
import io.github.mightycode.mightylib.utils.internal.AccessSlot;

/** The access of the engine to the package-private members of the generators (AccessSlot). */
public final class RandomAccess {
    private RandomAccess() {}

    public interface ISeededRandom {
        // How many times the generator was sent to a place of its draws (its creation, setSeed, setState): what the
        // engine remembers of the draws made before no longer counts once it changed
        int runs(SeededRandom random);
    }

    private static final AccessSlot<ISeededRandom> SEEDED = new AccessSlot<>(SeededRandom.class);

    public static ISeededRandom seeded() { return SEEDED.get(); }

    public static void setSeeded(ISeededRandom access) { SEEDED.set(access); }
}
