package io.github.mightycode.mightylib.graphics.particles;

import io.github.mightycode.mightylib.main.BareEngineExtension;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.extension.ExtendWith;
import org.lwjgl.BufferUtils;

import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;

/*
 * Bench of the CPU cost of 20 000 living particles without OpenGL: a step of the simulation (speed, gravity, curves
 * of scale and color, births and ends), and what a frame writes (each particle between its two last states, then
 * the copy of the instances into a native buffer, as the batch does). Only with -Dmightylib.bench=true: it measures,
 * it checks nothing (python tools/bench.py --no-gl). One JSON line per case: ns per particle (nsPerDraw) and ms per
 * frame, median of the passes after a warm-up.
 */
@EnabledIfSystemProperty(named = "mightylib.bench", matches = "true")
@ExtendWith(BareEngineExtension.class)
class ParticlesBenchTest {
    private static final int PARTICLES = 20000;
    private static final int WARM_UP_PASSES = 300;
    private static final int PASSES = 201;
    private static final float TICK = 1 / 60f;

    private static void report(String name, long[] nanos, int alive) {
        Arrays.sort(nanos);
        long median = nanos[nanos.length / 2];
        System.out.println(String.format(Locale.ROOT,
                "{\"bench\": \"particles\", \"case\": \"%s\", \"n\": %d, \"nsPerDraw\": %.1f, \"sendNsPerDraw\": 0.0,"
                        + " \"msPerFrame\": %.3f}",
                name, alive, median / (double) alive, median / 1e6));
    }

    @Test
    void benchTwentyThousandParticles() {
        Particles2D particles = new Particles2D().setRandom(new Random(11));
        // Ten emitters of 2 000 particles each, born and ended at the same rate: curves of scale, color and alpha
        ParticleEffect.Builder effect = ParticleEffect.builder();
        for (int i = 0; i < 10; ++i) {
            effect.emitter("e" + i, ParticleEmitter.builder().rate(PARTICLES / 10f / 2).lifetime(1.5f, 2.5f)
                    .speed(10, 60).gravity(0, 100).drag(0.3f).size(2, 6).spin(-3, 3).capacity(PARTICLES / 5)
                    .scale(FloatCurve.linear(1, 0.2f)).alpha(FloatCurve.of(new float[]{0, 0.2f, 1},
                            new float[]{0, 1, 0}))
                    .color(ColorGradient.linear(new Vector4f(1, 0.9f, 0.5f, 1), new Vector4f(0.8f, 0.2f, 0.1f, 1)))
                    .layer(i));
        }
        particles.stream(new ParticleEffectData("bench", effect.build()), 0, 0);
        for (int i = 0; i < 600; ++i)
            particles.update(TICK);
        int alive = particles.aliveCount();

        int[] regions = {0, Float.floatToRawIntBits(1), 0, Float.floatToRawIntBits(1)};
        IntBuffer target = BufferUtils.createIntBuffer(PARTICLES * 2 * ParticleBuffer.INSTANCE_WORDS);
        long[] simulate = new long[PASSES];
        long[] write = new long[PASSES];
        for (int pass = -WARM_UP_PASSES; pass < PASSES; ++pass) {
            long start = System.nanoTime();
            particles.update(TICK);
            long simulated = System.nanoTime();
            target.clear();
            for (ParticlePool pool : particles.drawOrder()) {
                ParticleBuffer buffer = pool.buffer;
                Particles2D.WriteInstances(buffer, regions, 0.5f, 0, 0);
                target.put(buffer.instances, buffer.first * ParticleBuffer.INSTANCE_WORDS,
                        (buffer.end - buffer.first) * ParticleBuffer.INSTANCE_WORDS);
            }
            long written = System.nanoTime();
            if (pass >= 0) {
                simulate[pass] = simulated - start;
                write[pass] = written - simulated;
            }
        }
        long[] both = new long[PASSES];
        for (int i = 0; i < PASSES; ++i)
            both[i] = simulate[i] + write[i];
        report("simulate", simulate, alive);
        report("write", write, alive);
        report("frame", both, alive);
    }
}
