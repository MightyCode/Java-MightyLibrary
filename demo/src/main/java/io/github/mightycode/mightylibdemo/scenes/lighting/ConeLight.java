package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Light2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A light written by the game, as a game writes its own: a cone from its position along a direction, faded to its
 * radius, with soft sides, stopped by the occluders. Drawn by the batch in the format of the lights of the engine
 * (BatchFormats.LIGHT, registered for its shader by DemoPlugin) with the vertex shader of the engine and its own
 * fragment shader (shaders/2D/lighting/coneLight2DF.glsl, its half angle a uniform of its material). Its material is
 * made at its first drawing and freed by release (the zone that owns it). Main thread.
 */
public final class ConeLight extends Light2D {
    /** The shader of the cones (shaders.json of the demo). */
    public static final String SHADER = "coneLight2D";
    private static final String HALF_ANGLE = "coneHalfAngle";

    private float radius;
    private float direction;
    private float halfAngle;
    private float falloff = 1.5f;
    private Material material;
    private final Vector3f light = new Vector3f();
    private final Vector4f shadow = new Vector4f();
    private final Vector2f corner = new Vector2f();
    // The corners of its quad in the space of the cone: x along its direction, 1 at its radius
    private final float[] local = new float[8];

    /**
     * @param radius    how far it lights, in world units
     * @param halfAngle half of its opening, in radians, above 0 and up to PI (a full disc)
     */
    public ConeLight(float radius, float halfAngle) {
        setRadius(radius);
        setHalfAngle(halfAngle);
    }

    public ConeLight setRadius(float radius) {
        if (!(radius > 0f) || Float.isInfinite(radius))
            throw new IllegalArgumentException("The radius of a cone is above 0: " + radius);
        this.radius = radius;
        return this;
    }

    /** Where it points, in radians from the x axis of the world (y down: clockwise on the screen). */
    public ConeLight setDirection(float radians) {
        direction = radians;
        return this;
    }

    public float getDirection() {
        return direction;
    }

    public ConeLight setHalfAngle(float radians) {
        if (!(radians > 0f) || radians > (float) Math.PI)
            throw new IllegalArgumentException("The half angle of a cone is above 0 and up to PI: " + radians);
        halfAngle = radians;
        if (material != null)
            material.updateShaderValue(HALF_ANGLE, halfAngle);
        return this;
    }

    /** (1 - distance)^exponent from its position to its radius, 1.5 by default; 0 for none. */
    public ConeLight setFalloff(float exponent) {
        if (!(exponent >= 0f) || Float.isInfinite(exponent))
            throw new IllegalArgumentException("The falloff of a cone is 0 or more: " + exponent);
        falloff = exponent;
        return this;
    }

    // Its position, the two ends of its arc, and the points of the arc on the axes it crosses
    @Override
    protected boolean bounds(float x, float y, Vector4f out) {
        out.set(x, y, x, y);
        include(out, x, y, direction - halfAngle);
        include(out, x, y, direction + halfAngle);
        for (int quarter = 0; quarter < 4; ++quarter) {
            double axis = quarter * Math.PI * 0.5;
            if (Math.abs(Math.IEEEremainder(axis - direction, 2.0 * Math.PI)) <= halfAngle)
                include(out, x, y, (float) axis);
        }
        return true;
    }

    private void include(Vector4f box, float x, float y, float angle) {
        float pointX = x + radius * (float) Math.cos(angle);
        float pointY = y + radius * (float) Math.sin(angle);
        box.set(Math.min(box.x, pointX), Math.min(box.y, pointY), Math.max(box.z, pointX), Math.max(box.w, pointY));
    }

    @Override
    protected void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y, float intensity) {
        if (material == null) {
            material = new Material(SHADER).setMainTexture(EngineResources.WHITE_TEXTURE)
                    .setBlendMode(EBlendMode.ADDITIVE).addShaderValue(HALF_ANGLE, Float.class, halfAngle);
            material.retain();
        }
        // A light receives no light; the occlusion image given to its material at each drawing (it can grow)
        int state = batch.state(lighting.bindOcclusion(material), camera, ELightReception2D.NONE);
        // Its program still loading: drawn once loaded
        if (state < 0)
            return;

        linearColor(light).mul(intensity);
        boolean shadowed = lighting.shadowOf(this, x, y, shadow);
        corners();
        float cos = (float) Math.cos(direction);
        float sin = (float) Math.sin(direction);

        batch.beginDraw(state);
        for (int i = 0; i < 4; ++i) {
            float localX = local[i * 2];
            float localY = local[i * 2 + 1];
            float cornerX = x + radius * (localX * cos - localY * sin);
            float cornerY = y + radius * (localX * sin + localY * cos);
            batch.put(cornerX, cornerY);
            batch.put(localX, localY);
            // No texture: the coordinates and the region of the format, unused by its shader
            batch.put(0f, 0f);
            batch.put(0f, 1f, 0f, 1f);
            batch.put(light.x, light.y, light.z, falloff);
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

    // The quad around the cone in its space: from its position (or behind it, past a quarter turn) to its radius
    private void corners() {
        float back = Math.min(0f, (float) Math.cos(halfAngle));
        float side = halfAngle >= Math.PI * 0.5 ? 1f : (float) Math.sin(halfAngle);
        local[0] = back;
        local[1] = -side;
        local[2] = 1f;
        local[3] = -side;
        local[4] = 1f;
        local[5] = side;
        local[6] = back;
        local[7] = side;
    }

    /** Frees its material (made at its first drawing); drawn again, it makes another. */
    public void release() {
        if (material != null) {
            material.release();
            material = null;
        }
    }
}
