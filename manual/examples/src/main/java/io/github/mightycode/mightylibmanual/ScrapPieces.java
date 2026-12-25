package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;

/** The example of the guide Particles about the image of an effect: one effect for every piece of a broken cart. */
public final class ScrapPieces {
    private ScrapPieces() {}

    // @start region=burst
    private static final String[] PIECES = {"wheel", "hood", "door"};

    /** Each piece flies off, drawn by its own clip. */
    public static void breakCart(Particles2D particles, ParticleEffectData scrap, float x, float y) {
        ParticleOptions options = new ParticleOptions();
        for (String piece : PIECES)
            particles.burst(scrap, x, y, options.clip(piece));
    }
    // @end
}
