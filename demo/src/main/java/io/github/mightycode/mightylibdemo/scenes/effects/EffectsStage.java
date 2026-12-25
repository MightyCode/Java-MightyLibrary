package io.github.mightycode.mightylibdemo.scenes.effects;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;

import java.util.Random;
import java.util.function.Function;

/**
 * What the scene Effects2D draws in its world: the ground and its marks, the knights, the emitters of the files and
 * those that turn. It plays alone, the same way at each launch.
 */
public final class EffectsStage {
    private static final float GROUND_TOP = 560;
    private static final float GROUND_HEIGHT = 160;
    // Explosions, from place to place
    private static final float[][] EXPLOSIONS = {{260, 200}, {980, 330}, {620, 150}, {1100, 180}, {180, 420}};

    private final IClock clock;
    private final float width;
    // The vehicle and every effect read from a file
    private final EntityWorld world;
    private final Fountains fountains;
    private Targets targets;
    private ScrollingGround ground;
    private ParticleEffectData explosion;
    private int explosions;

    public EffectsStage(IClock clock, Lighting2D lighting, float width, long seed) {
        this.clock = clock;
        this.width = width;
        world = new EntityWorld("effects").setClock(clock);
        world.particles().setRandom(new Random(seed));
        fountains = new Fountains(clock, lighting, width / 2, 300);
    }

    /** knight: the animation set of the knights; effects: a particle effect by its name. */
    public void launch(AnimationSetData knight, Function<String, ParticleEffectData> effects) {
        ground = new ScrollingGround(world, width, GROUND_TOP, GROUND_HEIGHT, effects.apply("demoTracks"),
                effects.apply("demoDebris"));
        targets = new Targets(clock, knight, effects.apply("demoImpact"), 60, 90, width - 120, 420);
        explosion = effects.apply("demoExplosion");
        world.particles().stream(effects.apply("demoAmbient"), width * 0.25f, 380);
        world.particles().stream(effects.apply("demoAmbient"), width * 0.75f, 380);
    }

    /** The knights and the particles of the turning emitters, made again when their number changes. */
    public void resize(int knights, int particles) {
        if (targets.count() != knights)
            targets.resize(knights);
        if (fountains.count() != particles)
            fountains.resize(particles);
    }

    public void explode() {
        float[] place = EXPLOSIONS[explosions++ % EXPLOSIONS.length];
        world.particles().burst(explosion, place[0], place[1]);
    }

    public void update(float seconds) {
        ground.update(seconds);
        targets.update(seconds, world.particles());
        fountains.update(seconds);
        world.update();
    }

    public int targetCount() {
        return targets.count();
    }

    /** The particles alive, those of the files and of the turning emitters. */
    public int aliveCount() {
        return world.particles().aliveCount() + fountains.aliveCount();
    }

    public void display() {
        ground.display();
        targets.display();
        // The vehicle and the particles of the files, by layer
        world.draw();
        fountains.display();
    }

    // Also for a stage whose launch failed
    public void unload() {
        if (targets != null)
            targets.unload();
        fountains.unload();
        world.clear();
        world.unregister();
        if (ground != null)
            ground.unload();
    }
}
