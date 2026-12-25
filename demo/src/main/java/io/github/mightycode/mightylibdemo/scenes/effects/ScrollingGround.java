package io.github.mightycode.mightylibdemo.scenes.effects;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.ParticleComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.particles.ParticleFrame2D;
import io.github.mightycode.mightylib.graphics.particles.ParticleOptions;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.particles.ParticleEffectData;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/** The ground that scrolls under a vehicle, with the tracks and the debris left on it. */
final class ScrollingGround {
    // Units per second
    private static final float SCROLL = 60;
    private static final int STRIPES = 16;
    private static final float DEBRIS_PERIOD = 1.4f;
    private static final float LENGTH = 70;
    private static final float WIDTH = 46;

    private final float width;
    private final RectangleRenderer ground;
    private final RectangleRenderer[] stripes = new RectangleRenderer[STRIPES];
    private final float top;
    private final ParticleFrame2D frame = new ParticleFrame2D();
    private final ParticleOptions onGround = new ParticleOptions().frame(frame);
    private final EntityWorld world;
    private final ParticleEffectData debris;
    private final Entity vehicle;
    private float scrolled;
    private float untilDebris = DEBRIS_PERIOD;

    // Over the whole width of the view, from top down
    ScrollingGround(EntityWorld world, float width, float top, float height, ParticleEffectData tracks,
                    ParticleEffectData debris) {
        this.world = world;
        this.width = width;
        this.top = top;
        this.debris = debris;
        ground = rectangle(width, height, new Color4f(0.36f, 0.31f, 0.25f, 1f));
        ground.setPosition(new Vector2f(0, top));
        for (int i = 0; i < STRIPES; ++i)
            stripes[i] = rectangle(4, height, new Color4f(0.26f, 0.22f, 0.18f, 1f));

        vehicle = new Entity("vehicle").setBox(width * 0.75f, top + height / 2 - WIDTH / 2, LENGTH, WIDTH);
        vehicle.add(new SpriteComponent(rectangle(LENGTH, WIDTH, new Color4f(0.42f, 0.55f, 0.35f, 1f))));
        // One stream per track, left on the ground: the entity carries them
        vehicle.add(new ParticleComponent(tracks, onGround).setOffset(4, 5));
        vehicle.add(new ParticleComponent(tracks, onGround).setOffset(4, WIDTH - 5));
        world.add(vehicle);
        placeStripes();
    }

    private static RectangleRenderer rectangle(float sizeX, float sizeY, Color4f color) {
        RectangleRenderer rectangle = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        rectangle.setColorMode(color);
        rectangle.setSizePix(sizeX, sizeY);
        return rectangle;
    }

    // Before the update of the world: the marks of this tick are left on the ground where it is then
    void update(float seconds) {
        scrolled += SCROLL * seconds;
        frame.setPosition(-scrolled, 0);
        placeStripes();
        untilDebris -= seconds;
        if (untilDebris <= 0) {
            untilDebris += DEBRIS_PERIOD;
            world.particles().burst(debris, vehicle.x() + LENGTH / 2, vehicle.y() + WIDTH / 2, onGround);
        }
    }

    private void placeStripes() {
        for (int i = 0; i < STRIPES; ++i) {
            float along = (i * width / STRIPES - scrolled) % width;
            stripes[i].setPosition(new Vector2f(along < 0 ? along + width : along, top));
        }
    }

    void display() {
        ground.display();
        for (RectangleRenderer stripe : stripes)
            stripe.display();
    }

    // The renderer of the vehicle goes with its entity
    void unload() {
        ground.unload();
        for (RectangleRenderer stripe : stripes)
            stripe.unload();
    }
}
