package io.github.mightycode.mightylibdemo.scenes.particles;

import io.github.mightycode.mightylib.graphics.particles.EmissionPoint;
import io.github.mightycode.mightylib.graphics.particles.IEmissionShape;
import io.github.mightycode.mightylib.graphics.particles.IParticleBehavior;
import io.github.mightycode.mightylib.graphics.particles.ParticleBuffer;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.color.ColorGradient;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;

import java.util.Random;

/**
 * An effect built in Java, with what a game writes itself: a shape of emission (a heart) and a behavior (a whirl
 * around the middle of the zone), in particles of its own, made, updated and drawn by the zone without entities. Their
 * generator has a seed: the same picture at each launch.
 */
public final class CodeZone {
    private static final long SEED = 12;

    // The outline of a heart, this many units per unit of its formula
    private static final class Heart implements IEmissionShape {
        private static final float SCALE = 7;

        @Override
        public void emit(Random random, EmissionPoint point) {
            double t = random.nextFloat() * 2 * Math.PI;
            double sin = Math.sin(t);
            float x = (float) (16 * sin * sin * sin);
            float y = (float) -(13 * Math.cos(t) - 5 * Math.cos(2 * t) - 2 * Math.cos(3 * t) - Math.cos(4 * t));
            point.set(x * SCALE, y * SCALE, (float) Math.atan2(y, x));
        }
    }

    // Turns the speeds around a point, a little toward it
    private static final class Whirl implements IParticleBehavior {
        private static final float TURN = 260;
        private static final float PULL = 60;
        private final float centerX;
        private final float centerY;

        private Whirl(float centerX, float centerY) {
            this.centerX = centerX;
            this.centerY = centerY;
        }

        @Override
        public void update(ParticleBuffer particles, float seconds) {
            for (int i = 0; i < particles.count(); ++i) {
                if (!particles.isAlive(i))
                    continue;
                float dx = particles.x(i) - centerX;
                float dy = particles.y(i) - centerY;
                float distance = Math.max(20, (float) Math.sqrt(dx * dx + dy * dy));
                float life = particles.life(i);
                particles.setVelocity(i,
                        particles.velocityX(i) + (-dy * TURN * life - dx * PULL) / distance * seconds,
                        particles.velocityY(i) + (dx * TURN * life - dy * PULL) / distance * seconds);
            }
        }
    }

    private final DemoZoneArea area;
    private Particles2D particles;

    public CodeZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch(IClock clock) {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18)
                .setText("An effect built in Java: a shape and a behavior of the demo, without entities");
        float x = area.centerX();
        float y = area.centerY() + 15;
        ParticleEmitter.Builder heart = ParticleEmitter.builder().rate(160).lifetime(1.2f, 2.4f).warmUp(2)
                .capacity(512).shape(new Heart()).speed(4, 14).size(3, 6).blend(EBlendMode.ADDITIVE)
                .scale(FloatCurve.linear(1, 0.3f))
                .color(ColorGradient.linear(new Color4f("#FF5080"), new Color4f("#6040FF")))
                .alpha(FloatCurve.of(new float[]{0, 0.1f, 0.6f, 1}, new float[]{0, 1, 1, 0}))
                .behavior(new Whirl(x, y));
        particles = new Particles2D("code").setClock(clock).setRandom(new Random(SEED));
        particles.stream(new ParticleEffectData("demoHeart", ParticleEffect.of(heart.build())), x, y);
    }

    public void update() {
        particles.update();
    }

    public int aliveCount() {
        return particles.aliveCount();
    }

    public void display() {
        area.display();
        particles.display();
    }

    public void unload() {
        area.unload();
        if (particles != null) {
            particles.unload();
            particles = null;
        }
    }
}
