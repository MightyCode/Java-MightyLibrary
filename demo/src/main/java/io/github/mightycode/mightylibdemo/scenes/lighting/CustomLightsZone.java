package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.entities.Entity;
import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.entities.Light2DComponent;
import io.github.mightycode.mightylib.entities.SpriteComponent;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector4f;

/**
 * The zone custom of Lighting2D: what a game writes on the hooks of the lighting. A cone of light of the game
 * (ConeLight, its own shader) that turns, with its shadows; an occluder of the game (PolygonOccluder, an
 * IOcclusionDrawer) and one of the engine that turn, and two that don't; the shaft of light of a window drawn freely
 * into the light image (WindowShaft, an ILightImageDrawer); a light of an entity made in Java whose pattern is a clip
 * of a set of animations (Light2DComponent.setPattern), a light whose region of texture is changed by hand
 * (PointLight2D.setTextureRegion); a draw of the demo with its own shader, lit and cut as the draws of the engine
 * (shaders/2D/lighting/litWaves2DF.glsl).
 */
public final class CustomLightsZone {
    public static final float WIDTH = 600;
    public static final float HEIGHT = 400;
    /** The shader of the draw of the demo lit by the lighting (shaders.json of the demo). */
    public static final String LIT_SHADER = "litWaves2D";
    private static final String FLAME_SET = "demoFlame";
    private static final String FLAME_TEXTURE = "lightFlame";
    // The frames side by side in lightFlame.png, and the time of each when changed by hand
    private static final int FLAME_FRAMES = 4;
    private static final float FRAME_SECONDS = 0.11f;
    private static final float CONE_SPEED = 1.2f;
    private static final float OCCLUDER_SPEED = 0.6f;

    private final ConeLight cone;
    private final TurnedBar turning;
    private final PolygonOccluder triangle;
    private final WindowShaft shaft;
    private final PointLight2D sheet;
    private final RectangleRenderer waves;
    private final Vector4f region = new Vector4f();
    private float frameTime;
    private int frame;

    /**
     * @param resources the resources of the scene (the set demoFlame, batch anim)
     * @param x         the left of the zone, in pixels of the world
     * @param y         the top of the zone, in pixels of the world
     */
    public CustomLightsZone(Lighting2D lighting, EntityWorld world, ZoneShapes shapes, Resources resources,
                            float x, float y) {
        shapes.rectangle(x, y, WIDTH, HEIGHT, new Color4f(0.55f, 0.53f, 0.5f, 1f));
        // The wall at the top and its window, a light that receives no light
        shapes.rectangle(x, y, WIDTH, 40, new Color4f(0.35f, 0.33f, 0.32f, 1f));
        shapes.rectangle(x + 400, y + 8, 70, 24, new Color4f(0.75f, 0.85f, 1f, 1f))
                .setLightReception(ELightReception2D.NONE);
        shaft = new WindowShaft(x + 400, y + 32, 70, y + HEIGHT, -90, new Color4f(0.32f, 0.3f, 0.22f, 1f));
        lighting.addImageDrawer(shaft);

        // The cone, at its lamp
        cone = new ConeLight(420, 0.45f);
        cone.setDirection(0f).setColor(new Color4f(1f, 0.95f, 0.8f, 1f)).setIntensity(1.6f).setShadows(true)
                .setPosition(x + 60, y + 200);
        lighting.add(cone);
        shapes.rectangle(x + 54, y + 194, 12, 12, new Color4f(1f, 0.95f, 0.75f, 1f))
                .setLightReception(ELightReception2D.NONE);

        // Two pillars, a bar that turns between them and the cone, and a triangle of the game that turns under it
        for (float[] pillar : new float[][]{{x + 300, y + 130, 24, 80}, {x + 300, y + 300, 24, 60}}) {
            lighting.addOccluder(new Occluder2D(pillar[2], pillar[3]).setPosition(pillar[0], pillar[1]));
            shapes.rectangle(pillar[0] - pillar[2] * 0.5f, pillar[1] - pillar[3] * 0.5f, pillar[2], pillar[3],
                    new Color4f(0.4f, 0.38f, 0.36f, 1f));
        }
        turning = new TurnedBar(lighting, x + 190, y + 200, 90, 14, new Color4f(0.45f, 0.3f, 0.2f, 1f));
        triangle = new PolygonOccluder(x + 245, y + 268, 18, 3, new Color4f(0.3f, 0.4f, 0.25f, 1f));
        lighting.addOcclusionDrawer(triangle);

        // A brazier in Java whose light plays the clip flicker of the set of the flames
        Animator flicker = new Animator(resources, resources.getResource(AnimationSetData.class, FLAME_SET));
        flicker.play("flicker");
        Entity brazier = new Entity("brazier").setSize(16, 10);
        brazier.setPosition(x + 452, y + 285);
        brazier.add(new SpriteComponent(ZoneShapes.rectangleOf(16, 10, new Color4f(0.3f, 0.2f, 0.15f, 1f))))
                .setOwnsRenderer(true);
        brazier.add(new Light2DComponent(new PointLight2D(220, 200).setColor(new Color4f(1f, 0.6f, 0.25f, 1f))
                .setIntensity(2.2f).setShadows(true)).setPattern(flicker));
        world.add(brazier);

        // A light whose frame of the sheet is changed by hand
        sheet = new PointLight2D(140, 140);
        sheet.setTexture(FLAME_TEXTURE).setFalloff(0f).setColor(new Color4f(0.6f, 0.8f, 1f, 1f))
                .setPosition(x + 520, y + 110);
        lighting.add(sheet);
        showFrame();

        // A draw of the demo with its own lit shader, under the brazier
        waves = new RectangleRenderer(LIT_SHADER);
        waves.setColorMode(new Color4f(0.85f, 0.8f, 0.6f, 1f));
        waves.setSizePix(240, 60);
        waves.setPosition(new Vector2f(x + 340, y + 310));
    }

    private void showFrame() {
        sheet.setTextureRegion(region.set((float) frame / FLAME_FRAMES, 0f, (float) (frame + 1) / FLAME_FRAMES, 1f));
    }

    /**
     * @param seconds  the time of the frame
     * @param turnCone whether the cone turns (its key held)
     */
    public void update(float seconds, boolean turnCone) {
        if (turnCone)
            cone.setDirection(cone.getDirection() + CONE_SPEED * seconds);
        turning.setAngle(turning.getAngle() + OCCLUDER_SPEED * seconds);
        triangle.setAngle(triangle.getAngle() - OCCLUDER_SPEED * seconds);
        frameTime += seconds;
        if (frameTime >= FRAME_SECONDS) {
            frameTime -= FRAME_SECONDS;
            frame = (frame + 1) % FLAME_FRAMES;
            showFrame();
        }
    }

    /** The turned occluders and the draw of the demo, after the shapes of the zones. */
    public void display(DrawBatch2D batch, Camera2D camera) {
        turning.display();
        triangle.display(batch, camera);
        waves.display();
    }

    public void unload() {
        cone.release();
        turning.unload();
        triangle.release();
        shaft.release();
        waves.unload();
    }
}
