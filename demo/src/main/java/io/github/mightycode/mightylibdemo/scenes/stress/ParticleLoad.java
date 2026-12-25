package io.github.mightycode.mightylibdemo.scenes.stress;

import io.github.mightycode.mightylib.graphics.particles.EmissionShapes;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;

import java.util.Random;

/**
 * The mode particles of Stress2D: about N particles alive, born and ended at the same rate by ten emitters, their
 * size, their color and their alpha changing over their life, over the whole view.
 */
public final class ParticleLoad {
    private static final int EMITTERS = 10;
    // Seconds: the mean life, and how far the lives are from it
    private static final float LIFE = 2f;
    private static final float SPREAD = 0.5f;

    private final Particles2D particles;
    private final int count;

    /** count = the particles alive together, about; width, height = the area they are born in, units. */
    public ParticleLoad(int count, float width, float height, long seed) {
        this.count = count;
        particles = new Particles2D("stress").setRandom(new Random(seed));
        Random colors = new Random(seed);
        ParticleEffect.Builder effect = ParticleEffect.builder();
        for (int i = 0; i < EMITTERS; ++i) {
            effect.emitter("e" + i, ParticleEmitter.builder().rate(count / LIFE / EMITTERS)
                    .lifetime(LIFE - SPREAD, LIFE + SPREAD).warmUp(LIFE + SPREAD)
                    .capacity(Math.max(16, count / EMITTERS * 2)).shape(EmissionShapes.rectangle(width, height))
                    .speed(10, 60).gravity(0, 40).drag(0.3f).size(3, 10).spin(-3, 3)
                    .scale(FloatCurve.linear(1, 0.3f))
                    .alpha(FloatCurve.of(new float[]{0, 0.2f, 1}, new float[]{0, 1, 0}))
                    .color(ColorGradient.linear(RandomColor(colors), RandomColor(colors))));
        }
        particles.stream(new ParticleEffectData("stress", effect.build()), width / 2, height / 2);
    }

    private static Color4f RandomColor(Random random) {
        return new Color4f(random.nextFloat(), random.nextFloat(), random.nextFloat(), 1f);
    }

    /** The number asked: those alive are about as many. */
    public int count() {
        return count;
    }

    public int aliveCount() {
        return particles.aliveCount();
    }

    public void update() {
        particles.update();
    }

    public void display() {
        particles.display();
    }

    public void unload() {
        particles.unload();
    }
}
