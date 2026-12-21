package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import org.joml.Vector2f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4fc;

/**
 * A light that brightens a rectangle centered on its position: faded from its center to its edge (radial falloff,
 * an ellipse when its width and height differ), or the pattern of a texture (a halo, a stained glass), turned by its
 * rotation. Drawn by the batch: many point lights cost few draw calls. Main thread.
 */
public final class PointLight2D extends Light2D {
    private static final float[] CORNERS = {-1f, -1f, 1f, -1f, 1f, 1f, -1f, 1f};

    private float width;
    private float height;
    private float falloff = 2f;
    private float rotation;
    // Name of the texture of its pattern, null for none (the white texture)
    private String texture;
    // Region of the texture read: left, right, top, bottom (no limit when right <= left)
    private final Vector4f region = new Vector4f(0f, 1f, 0f, 1f);
    private final Vector3f light = new Vector3f();
    private final Vector4f shadow = new Vector4f();
    private final Vector2f corner = new Vector2f();

    /** A light of 4 x 4 world units. */
    public PointLight2D() {
        this(4f, 4f);
    }

    /** A light brightening width x height world units around its position. */
    public PointLight2D(float width, float height) {
        setSize(width, height);
    }

    /** The rectangle it brightens, in world units, centered on its position. */
    public PointLight2D setSize(float width, float height) {
        if (!(width > 0f) || !(height > 0f) || Float.isInfinite(width) || Float.isInfinite(height))
            throw new IllegalArgumentException("The size of a light is above 0: " + width + " x " + height);
        this.width = width;
        this.height = height;
        return this;
    }

    public float getWidth() {
        return width;
    }

    public float getHeight() {
        return height;
    }

    /**
     * How it fades from its center (full) to its edge (none): (1 - distance)^exponent, 2 by default; 0 for no falloff
     * (the whole rectangle, or the texture alone).
     */
    public PointLight2D setFalloff(float exponent) {
        if (!(exponent >= 0f) || Float.isInfinite(exponent))
            throw new IllegalArgumentException("The falloff of a light is 0 or more: " + exponent);
        falloff = exponent;
        return this;
    }

    public float getFalloff() {
        return falloff;
    }

    /** Its turn around its position, in radians. */
    public PointLight2D setRotation(float radians) {
        rotation = radians;
        return this;
    }

    public float getRotation() {
        return rotation;
    }

    /**
     * The texture of its pattern (textures.json; decoded to linear when sRGB), multiplied by its color and falloff;
     * null for none.
     */
    public PointLight2D setTexture(String name) {
        texture = name;
        return this;
    }

    public String getTexture() {
        return texture;
    }

    /**
     * The part of its texture read: u0, v0, u1, v1 in x, y, z, w (a frame of a sheet, changed at each frame for an
     * animated pattern); null for the whole texture.
     */
    public PointLight2D setTextureRegion(Vector4fc region) {
        if (region == null)
            this.region.set(0f, 1f, 0f, 1f);
        else
            this.region.set(Math.min(region.x(), region.z()), Math.max(region.x(), region.z()),
                    Math.min(region.y(), region.w()), Math.max(region.y(), region.w()));
        return this;
    }

    /** The part of its texture read, written in out: u0, v0, u1, v1 in x, y, z, w (0, 0, 1, 1: the whole texture). */
    public Vector4f getTextureRegion(Vector4f out) {
        return out.set(region.x, region.z, region.y, region.w);
    }

    @Override
    protected boolean bounds(float x, float y, Vector4f out) {
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        if (rotation != 0f) {
            float radius = (float) Math.sqrt(halfWidth * halfWidth + halfHeight * halfHeight);
            halfWidth = radius;
            halfHeight = radius;
        }
        out.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight);
        return true;
    }

    @Override
    protected void draw(Lighting2D lighting, DrawBatch2D batch, float x, float y, float intensity) {
        Material material = lighting.lightMaterial(texture);
        // A light receives no light: the image is not read while it is drawn in the air
        int state = batch.state(material, lighting.getCamera(), ELightReception2D.NONE);
        // Its program or its texture still loading: drawn once loaded
        if (state < 0)
            return;

        linearColor(light).mul(intensity);
        float cos = (float) Math.cos(rotation);
        float sin = (float) Math.sin(rotation);
        float halfWidth = width * 0.5f;
        float halfHeight = height * 0.5f;
        // Corners of the region (min, max even when its coordinates were given in another order)
        float left = region.x, right = region.y, top = region.z, bottom = region.w;
        boolean shadowed = lighting.shadowOf(this, x, y, shadow);
        IOcclusion2D occlusion = lighting.occlusion();

        batch.beginDraw(state);
        for (int i = 0; i < 4; ++i) {
            float localX = CORNERS[i * 2];
            float localY = CORNERS[i * 2 + 1];
            float offsetX = localX * halfWidth;
            float offsetY = localY * halfHeight;
            float cornerX = x + offsetX * cos - offsetY * sin;
            float cornerY = y + offsetX * sin + offsetY * cos;
            batch.put(cornerX, cornerY);
            batch.put(localX, localY);
            batch.put(localX < 0f ? left : right, localY < 0f ? top : bottom);
            batch.put(left, right, top, bottom);
            batch.put(light.x, light.y, light.z, falloff);
            if (shadowed)
                occlusion.toOcclusion(cornerX, cornerY, corner);
            else
                corner.set(0f, 0f);
            batch.put(corner.x, corner.y);
            batch.put(shadow.x, shadow.y, shadow.z, shadow.w);
        }
        batch.index(0);
        batch.index(1);
        batch.index(2);
        batch.index(0);
        batch.index(2);
        batch.index(3);
        batch.endDraw();
    }
}
