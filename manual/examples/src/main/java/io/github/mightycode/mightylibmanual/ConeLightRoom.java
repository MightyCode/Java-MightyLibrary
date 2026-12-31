package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.BatchFormats;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A light written by the game: a cone that turns, drawn by the batch in the format of the lights of the engine with
 * its own fragment shader (assets/cone/shaders of the jar), stopped by an occluder like the lights of the engine.
 */
public class ConeLightRoom extends Scene {
    /** The settings of the game: its shader in its jar, and the format its batch program reads. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ConePlugin());
    }

    // @start region=plugin
    private static final class ConePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "cone";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
            // Its entry of shaders.json names itself as its batch program ("batch": "coneLight2D"): the vertices it
            // reads are those of the lights of the engine
            registry.shaders().batchFormat(ConeLight.SHADER, BatchFormats.LIGHT);
        }
    }
    // @end

    // @start region=light
    /** A cone of light from its position along its direction, faded to its radius. */
    public static final class ConeLight extends Light2D {
        static final String SHADER = "coneLight2D";
        private static final float[] CORNERS = {0f, -1f, 1f, -1f, 1f, 1f, 0f, 1f};

        private final float radius;
        private final float halfAngle;
        private float direction;
        private Material material;
        private final Vector3f color = new Vector3f();
        private final Vector4f shadow = new Vector4f();
        private final Vector2f corner = new Vector2f();

        /** A cone up to a quarter turn on each side (halfAngle in radians, below PI / 2). */
        public ConeLight(float radius, float halfAngle) {
            this.radius = radius;
            this.halfAngle = halfAngle;
        }

        public void setDirection(float radians) {
            direction = radians;
        }

        // The box the culling reads: the square around the circle of its radius (simple and large enough)
        @Override
        protected boolean bounds(float x, float y, Vector4f out) {
            out.set(x - radius, y - radius, x + radius, y + radius);
            return true;
        }

        @Override
        protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                            float intensity) {
            if (material == null) {
                // Its own material, added into the image; its half angle a value of the material
                material = new Material(SHADER).setMainTexture(EngineResources.WHITE_TEXTURE)
                        .setBlendMode(EBlendMode.ADDITIVE).addShaderValue("coneHalfAngle", Float.class, halfAngle);
                material.retain();
            }
            // The occlusion image given at each drawing (it grows with the lights), the camera given (that of the
            // image drawn); a light receives no light
            int state = batch.state(lighting.bindOcclusion(material), camera, ELightReception2D.NONE);
            if (state < 0)
                return;

            linearColor(color).mul(intensity);
            boolean shadowed = lighting.shadowOf(this, x, y, shadow);
            float side = (float) Math.sin(halfAngle);
            float cos = (float) Math.cos(direction);
            float sin = (float) Math.sin(direction);
            batch.beginDraw(state);
            for (int i = 0; i < 4; ++i) {
                // The quad around the cone, in its space: x along its direction, 1 at its radius
                float localX = CORNERS[i * 2];
                float localY = CORNERS[i * 2 + 1] * side;
                float cornerX = x + radius * (localX * cos - localY * sin);
                float cornerY = y + radius * (localX * sin + localY * cos);
                // The attributes of BatchFormats.LIGHT, in their order
                batch.put(cornerX, cornerY);
                batch.put(localX, localY);
                batch.put(0f, 0f);
                batch.put(0f, 1f, 0f, 1f);
                batch.put(color.x, color.y, color.z, 0f);
                if (shadowed)
                    lighting.occlusion().toOcclusion(cornerX, cornerY, corner);
                else
                    corner.set(0f, 0f);
                batch.put(corner.x, corner.y);
                batch.put(shadow.x, shadow.y, shadow.z, shadow.w);
                // Given by a point: no size
                batch.put(0f, 0f, 0f, 0f);
                batch.put(0f, 0f, 0f);
            }
            batch.index(0);
            batch.index(1);
            batch.index(2);
            batch.index(0);
            batch.index(2);
            batch.index(3);
            batch.endDraw();
        }

        /** Frees its material: called by the scene that made it. */
        public void release() {
            if (material != null)
                material.release();
            material = null;
        }
    }
    // @end

    // @start region=scene
    private ConeLight cone;
    private float time;

    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);
        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.05f, 0.05f, 0.1f, 1f));

        cone = new ConeLight(300, 0.5f);
        cone.setColor(new Color4f(1f, 0.9f, 0.7f, 1f)).setIntensity(1.5f).setShadows(true).setPosition(80, 150);
        lighting.add(cone);

        // A pillar in the way: its shadow turns with the cone
        lighting.addOccluder(new Occluder2D(20, 60).setPosition(220, 150));
        RectangleRenderer pillar = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        pillar.setColorMode(new Color4f(0.6f, 0.55f, 0.5f, 1f));
        pillar.setSizePix(20, 60);
        pillar.setPosition(new Vector2f(210, 120));
        addDisplayable(pillar);
    }

    @Override
    public void update() {
        super.update();
        time += GameTime.DeltaTime();
        cone.setDirection(0.6f * (float) Math.sin(time));
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        cone.release();
    }
    // @end

    /** The cone of the scene. */
    public ConeLight cone() {
        return cone;
    }
}
