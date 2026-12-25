package io.github.mightycode.mightylibdemo.scenes.effects;

import io.github.mightycode.mightylib.entities.AnimationComponent;
import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.FlashComponent;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.main.utils.IClock;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

/** Rows of tinted knights hit one after the other: each hit flashes its knight and plays an impact on it. */
final class Targets {
    private static final float SCALE = 4;
    private static final int COLUMNS = 24;
    // Seconds between two hits, and of a flash
    private static final float HIT_PERIOD = 0.12f;
    private static final float FLASH = 0.15f;
    // Prime with the usual counts: the hits jump from place to place, the same ones at each launch
    private static final int HIT_STEP = 7;
    private static final Color4f WHITE = new Color4f(1f, 1f, 1f, 1f);
    private static final Color4f RED = new Color4f(1f, 0.1f, 0.1f, 1f);
    private static final Color4f[] TINTS = {WHITE, new Color4f(0.7f, 0.85f, 1f, 1f),
            new Color4f(1f, 0.8f, 0.6f, 1f), new Color4f(0.75f, 1f, 0.75f, 1f)};

    private final EntityWorld world;
    private final AnimationSetData knight;
    private final ParticleEffectData impact;
    // The area of the knights: left, top, width, height
    private final float[] area;
    private final List<Entity> knights = new ArrayList<>();
    private final List<FlashComponent> flashes = new ArrayList<>();
    private int hits;
    private float untilHit;

    Targets(IClock clock, AnimationSetData knight, ParticleEffectData impact, float... area) {
        world = new EntityWorld("targets").setClock(clock);
        this.knight = knight;
        this.impact = impact;
        this.area = area;
    }

    // Made again: placed by rows, those of a row closer when there are many
    void resize(int count) {
        world.clear();
        knights.clear();
        flashes.clear();
        int columns = Math.max(1, Math.min(count, Math.max(COLUMNS, (int) Math.sqrt(count * 3.0))));
        int rows = Math.max(1, (count + columns - 1) / columns);
        for (int i = 0; i < count; ++i) {
            Animation2DRenderer renderer = new Animation2DRenderer(EngineResources.TEXTURE_2D);
            renderer.setMainTextureChannel("knight");
            renderer.init(new Animator(knight));
            renderer.setScale(new Vector2f(SCALE));
            renderer.setTint(TINTS[i % TINTS.length]);
            Entity entity = new Entity("target").setPosition(area[0] + area[2] * (i % columns + 0.5f) / columns,
                    area[1] + area[3] * ((float) (i / columns) + 1f) / rows);
            entity.add(new AnimationComponent(renderer));
            flashes.add(entity.add(new FlashComponent()));
            knights.add(entity);
            world.add(entity);
        }
    }

    int count() {
        return knights.size();
    }

    // particles: where the impacts are played
    void update(float seconds, Particles2D particles) {
        untilHit -= seconds;
        if (untilHit <= 0 && !knights.isEmpty()) {
            untilHit += HIT_PERIOD;
            int target = hits * HIT_STEP % knights.size();
            // One hit out of five is a long wound
            if (hits % 5 == 4)
                flashes.get(target).blink(RED, 0.2f, 1f);
            else
                flashes.get(target).play(WHITE, FLASH);
            particles.burst(impact, knights.get(target).x(), knights.get(target).y() - 8 * SCALE);
            ++hits;
        }
        world.update();
    }

    void display() {
        world.draw();
    }

    void unload() {
        world.clear();
        world.unregister();
    }
}
