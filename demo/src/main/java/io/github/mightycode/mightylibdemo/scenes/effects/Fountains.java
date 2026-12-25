package io.github.mightycode.mightylibdemo.scenes.effects;

import io.github.mightycode.mightylib.graphics.particles.EmissionShapes;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.ParticleStream;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;

import java.util.Random;

/** Emitters built in Java that turn around the middle of the picture, each with its color and its light. */
final class Fountains {
    private static final Color4f[][] COLORS = {
            {new Color4f("#FFD070"), new Color4f("#FF5020")},
            {new Color4f("#80F0FF"), new Color4f("#2050FF")},
            {new Color4f("#FFA0F0"), new Color4f("#8020FF")}};
    // Seconds, mean life of a particle
    private static final float LIFE = 1.5f;
    private static final long SEED = 21;

    private final IClock clock;
    private final float centerX;
    private final float centerY;
    private final PointLight2D[] lights = new PointLight2D[COLORS.length];
    private final ParticleStream[] streams = new ParticleStream[COLORS.length];
    private Particles2D particles;
    private int count;
    private float time;

    Fountains(IClock clock, Lighting2D lighting, float centerX, float centerY) {
        this.clock = clock;
        this.centerX = centerX;
        this.centerY = centerY;
        for (int i = 0; i < lights.length; ++i) {
            lights[i] = new PointLight2D(420, 420);
            lights[i].setColor(COLORS[i][0]).setIntensity(1.4f);
            lighting.add(lights[i]);
        }
    }

    // Made again, with about this many particles alive together
    void resize(int count) {
        unload();
        this.count = count;
        particles = new Particles2D("fountains").setClock(clock).setRandom(new Random(SEED));
        for (int i = 0; i < streams.length; ++i) {
            float share = (float) count / streams.length;
            ParticleEmitter.Builder emitter = ParticleEmitter.builder().rate(share / LIFE)
                    .lifetime(0.6f * LIFE, 1.4f * LIFE).warmUp(2 * LIFE).capacity(Math.max(16, (int) (share * 1.6f)))
                    .shape(EmissionShapes.circle(10)).speed(30, 150).drag(0.8f).gravity(0, 60).size(3, 7)
                    .scale(FloatCurve.linear(1, 0.2f)).color(ColorGradient.linear(COLORS[i][0], COLORS[i][1]))
                    .alpha(FloatCurve.of(new float[]{0, 0.7f, 1}, new float[]{1, 1, 0}))
                    .blend(EBlendMode.ADDITIVE).light(ELightReception2D.NONE);
            streams[i] = particles.stream(new ParticleEffectData("fountain" + i, ParticleEffect.of(emitter.build())),
                    x(i), y(i));
        }
        place();
    }

    // The number asked: those alive are about as many
    int count() {
        return count;
    }

    int aliveCount() {
        return particles.aliveCount();
    }

    private float angle(int fountain) {
        return time * 0.6f + fountain * (float) (2 * Math.PI) / streams.length;
    }

    private float x(int fountain) {
        return centerX + 430 * (float) Math.cos(angle(fountain));
    }

    private float y(int fountain) {
        return centerY + 130 * (float) Math.sin(angle(fountain));
    }

    private void place() {
        for (int i = 0; i < streams.length; ++i) {
            streams[i].setPosition(x(i), y(i));
            lights[i].setPosition(x(i), y(i));
        }
    }

    void update(float seconds) {
        time += seconds;
        place();
        particles.update();
    }

    void display() {
        particles.display();
    }

    void unload() {
        if (particles != null) {
            particles.unload();
            particles = null;
        }
    }
}
