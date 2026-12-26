package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EffectOptions;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;

/** The example of the page about animations: clips played once by the world, the sparks and the smoke of a shell. */
public final class OneShotEffects {
    private OneShotEffects() {}

    // @start region=effect
    // The same options serve every call
    private static final EffectOptions BIG = new EffectOptions().scale(2f).flip(true, false).layer(3).speed(1.5f);

    static void shellLands(EntityWorld world, AnimationSetData effects, Entity tank, ParticleFrame2D ground,
                           float x, float y) {
        world.effect(effects, "burst", x, y);
        world.effect(effects, "burst", x, y, BIG);
        // Rises, units per second
        world.effect(effects, "puff", x, y, new EffectOptions().velocity(0f, -2f));
        // Follows the tank from this point
        world.effect(effects, "puff", x, y, new EffectOptions().attachTo(tank));
        // Goes with the ground, which speeds up or stops
        world.effect(effects, "burst", x, y, new EffectOptions().frame(ground));
    }
    // @end
}
