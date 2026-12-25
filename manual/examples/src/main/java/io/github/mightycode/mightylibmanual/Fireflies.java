package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.particles.EmissionPoint;
import io.github.mightycode.mightylib.graphics.particles.IEmissionShape;
import io.github.mightycode.mightylib.graphics.particles.IParticleBehavior;
import io.github.mightycode.mightylib.graphics.particles.ParticleBuffer;
import io.github.mightycode.mightylib.graphics.particles.ParticleEffect;
import io.github.mightycode.mightylib.graphics.particles.ParticleEmitter;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.FloatCurve;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import java.util.Random;

/**
 * Fireflies in a scene without entities: an effect built by the code, born on a ring (a shape of the game) and
 * swaying as they fly (a behavior of the game), in particles the scene makes itself.
 */
public class Fireflies extends Scene {
    // @start region=shape
    /** Births on a circle, going along it. */
    static final class Ring implements IEmissionShape {
        private final float radius;

        Ring(float radius) {
            this.radius = radius;
        }

        @Override
        public void emit(Random random, EmissionPoint point) {
            double angle = random.nextFloat() * 2 * Math.PI;
            point.set((float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius,
                    (float) (angle + Math.PI / 2));
        }
    }
    // @end

    // @start region=behavior
    /** Pushes each particle up and down as it ages. */
    static final class Sway implements IParticleBehavior {
        @Override
        public void update(ParticleBuffer particles, float seconds) {
            for (int i = 0; i < particles.count(); ++i) {
                if (!particles.isAlive(i))
                    continue;
                float push = 60 * (float) Math.cos(particles.age(i) * 4);
                particles.setVelocity(i, particles.velocityX(i), particles.velocityY(i) + push * seconds);
            }
        }
    }
    // @end

    private Particles2D particles;

    // @start region=scene
    @Override
    public void launch(String[] args) {
        ParticleEmitter.Builder glow = ParticleEmitter.builder()
                .rate(10).lifetime(3, 5).warmUp(4).shape(new Ring(120)).speed(10, 25)
                .size(3).color(new Color4f("#E8FF90")).alpha(FloatCurve.of(new float[]{0, 0.3f, 0.7f, 1},
                        new float[]{0, 1, 1, 0}))
                .blend(EBlendMode.ADDITIVE).light(ELightReception2D.NONE)
                .behavior(new Sway());

        particles = new Particles2D("fireflies");
        particles.stream(new ParticleEffectData("fireflies", ParticleEffect.of(glow.build())), 640, 360);
    }

    @Override
    public void update() {
        super.update();
        particles.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        particles.display();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (particles != null)
            particles.unload();
    }
    // @end

    public Particles2D particles() {
        return particles;
    }
}
