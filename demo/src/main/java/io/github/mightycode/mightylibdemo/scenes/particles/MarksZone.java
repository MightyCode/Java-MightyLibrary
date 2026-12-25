package io.github.mightycode.mightylibdemo.scenes.particles;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ParticleComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

/**
 * Marks left on a ground that scrolls under a vehicle that stays in place: its tracks (an emitter carried by the
 * entity) and what falls off it, which flies over it for one second, then stays on the ground under it. The marks
 * never end by themselves: the oldest leave their place to the new ones.
 */
public final class MarksZone {
    // Units per second
    private static final float SCROLL = 60;
    private static final int STRIPES = 10;
    private static final float DEBRIS_PERIOD = 1.4f;
    private static final float LENGTH = 70;
    private static final float WIDTH = 46;
    private static final Color4f STRIPE = new Color4f(0.3f, 0.26f, 0.2f, 1f);
    private static final Color4f HULL = new Color4f(0.42f, 0.55f, 0.35f, 1f);

    private final DemoZoneArea area;
    private final RectangleRenderer[] stripes = new RectangleRenderer[STRIPES];
    private final ParticleFrame2D ground = new ParticleFrame2D();
    private final ParticleOptions onGround = new ParticleOptions().frame(ground);
    private EntityWorld world;
    private ParticleEffectData debris;
    private Entity vehicle;
    private float scrolled;
    private float untilDebris = 0.6f;

    public MarksZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch(EntityWorld world, ParticleEffectData tracks, ParticleEffectData debris) {
        this.world = world;
        this.debris = debris;
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 18)
                .setText("The ground scrolls with its marks; the debris fly over the vehicle, then stay under it");
        for (int i = 0; i < STRIPES; ++i) {
            stripes[i] = new RectangleRenderer("colorShape2D");
            stripes[i].setColorMode(STRIPE);
            stripes[i].setSizePix(4, area.height() - 70);
        }

        RectangleRenderer hull = new RectangleRenderer("colorShape2D");
        hull.setColorMode(HULL);
        hull.setSizePix(LENGTH, WIDTH);
        vehicle = new Entity("vehicle").setBox(area.x() + area.width() * 0.75f, area.centerY() + 10, LENGTH, WIDTH);
        vehicle.add(new SpriteComponent(hull));
        // One stream per track, on the ground: the entity carries them
        vehicle.add(new ParticleComponent(tracks, onGround).setOffset(4, 5));
        vehicle.add(new ParticleComponent(tracks, onGround).setOffset(4, WIDTH - 5));
        world.add(vehicle);
        placeStripes();
    }

    /** Before the update of the world: the marks of this tick are left on the ground where it is then. */
    public void update(float seconds) {
        scrolled += SCROLL * seconds;
        ground.setPosition(-scrolled, 0);
        placeStripes();
        untilDebris -= seconds;
        if (untilDebris <= 0) {
            untilDebris += DEBRIS_PERIOD;
            world.particles().burst(debris, vehicle.x() + LENGTH / 2, vehicle.y() + WIDTH / 2, onGround);
        }
    }

    private void placeStripes() {
        float spacing = area.width() / STRIPES;
        for (int i = 0; i < STRIPES; ++i) {
            float along = (i * spacing - scrolled) % area.width();
            stripes[i].setPosition(new Vector2f(area.x() + (along < 0 ? along + area.width() : along),
                    area.y() + 55));
        }
    }

    public void display() {
        area.display();
        for (RectangleRenderer stripe : stripes)
            stripe.display();
    }

    public void unload() {
        area.unload();
        for (int i = 0; i < STRIPES; ++i) {
            if (stripes[i] != null)
                stripes[i].unload();
            stripes[i] = null;
        }
    }
}
