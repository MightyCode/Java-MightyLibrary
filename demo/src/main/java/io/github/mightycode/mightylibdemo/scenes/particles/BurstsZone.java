package io.github.mightycode.mightylibdemo.scenes.particles;

import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.particles.Particles2D;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

/**
 * Effects played once: an impact where the left button is clicked, and an explosion of three emitters (textured
 * debris that turn, a flash, half a second of smoke that plays a clip), started by a key and by itself.
 */
public final class BurstsZone {
    // Seconds between two explosions started by the zone, and between two impacts
    private static final float EXPLOSION_PERIOD = 2.5f;
    private static final float IMPACT_PERIOD = 0.6f;

    private final DemoZoneArea area;
    private Particles2D particles;
    private ParticleEffectData impact;
    private ParticleEffectData explosion;
    private float untilExplosion = 0.5f;
    private float untilImpact = 0.2f;
    private int impacts;
    private final ParticleOptions tinted = new ParticleOptions().scale(1.5f).tint(0.5f, 0.8f, 1f, 1f);

    public BurstsZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch(Particles2D particles, ParticleEffectData impact, ParticleEffectData explosion) {
        this.particles = particles;
        this.impact = impact;
        this.explosion = explosion;
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18)
                .setText("An impact at the left click (on the right: larger and tinted), an explosion of "
                        + "three emitters");
    }

    public void update(float seconds) {
        untilExplosion -= seconds;
        if (untilExplosion <= 0) {
            untilExplosion += EXPLOSION_PERIOD;
            explode();
        }
        untilImpact -= seconds;
        if (untilImpact <= 0) {
            untilImpact += IMPACT_PERIOD;
            float y = area.y() + 110 + 45 * (impacts++ % 5);
            particles.burst(impact, area.x() + area.width() * 0.85f, y, tinted);
        }
    }

    public void explode() {
        particles.burst(explosion, area.x() + area.width() * 0.4f, area.centerY() + 40);
    }

    /** An impact at this place of the world, in the zone or not. */
    public void impact(Vector2f place) {
        particles.burst(impact, place.x, place.y);
    }

    public void display() {
        area.display();
    }

    public void unload() {
        area.unload();
    }
}
