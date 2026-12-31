package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector2fc;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * A light of a 2D lighting (Lighting2D.add), drawn added into its light image at each frame: what is drawn after
 * with the camera of the lighting is brightened by it. Position in world units, color given in sRGB, intensity
 * multiplying it (above 1 allowed). Extensible: a subclass gives the box it lights (bounds, for the culling) and draws
 * itself (draw); PointLight2D is the one of the engine. Its setters are redefined only to return the type of the
 * subclass, so that they chain with its own (as PointLight2D does). Main thread.
 */
public abstract class Light2D {
    private final Vector2f position = new Vector2f();
    private final Color4f color = new Color4f(1f, 1f, 1f, 1f);
    private float intensity = 1f;
    private float airIntensity;
    private boolean enabled = true;
    private boolean shadows;
    // In pixels at zoom 1; negative: the one of the lighting
    private float shadowDepth = -1f;
    // Null: that of the lighting
    private EOccluderLight2D occluderLight;
    // Null: that of the lighting
    private EShadowEdge2D shadowEdge;
    private ILightAnchor2D anchor;
    // The lights of the lighting it is in, null when none
    private LightList list;
    // Where it was drawn at the last drawing of the image: its anchor read once then (placed: read at least once)
    private final Vector2f drawnPosition = new Vector2f();
    private boolean placed;

    protected Light2D() {}

    /** Its position in world units, used when it has no anchor. */
    public Light2D setPosition(float x, float y) {
        position.set(x, y);
        return this;
    }

    public final Vector2fc getPosition() {
        return position;
    }

    /** Its color, given in sRGB (decoded to linear when drawn); the alpha is ignored. */
    public Light2D setColor(Color4f color) {
        if (color == null)
            throw new IllegalArgumentException("The color of a light is not null");
        this.color.set(color.x, color.y, color.z, color.w);
        return this;
    }

    /** A copy of its color, in sRGB. */
    public final Color4f getColor() {
        return new Color4f(color.x, color.y, color.z, color.w);
    }

    /** What its color is multiplied by: 0 or more, above 1 for a light brighter than its color. */
    public Light2D setIntensity(float intensity) {
        if (!(intensity >= 0f) || Float.isInfinite(intensity))
            throw new IllegalArgumentException("The intensity of a light is 0 or more: " + intensity);
        this.intensity = intensity;
        return this;
    }

    public final float getIntensity() {
        return intensity;
    }

    /**
     * Its intensity in the air: drawn again, added over the view by Lighting2D.drawAir, with its color multiplied by
     * it (the glow of a light in a dusty room); 0 (the default) for none.
     */
    public Light2D setAirIntensity(float airIntensity) {
        if (!(airIntensity >= 0f) || Float.isInfinite(airIntensity))
            throw new IllegalArgumentException("The intensity of a light in the air is 0 or more: " + airIntensity);
        this.airIntensity = airIntensity;
        return this;
    }

    public final float getAirIntensity() {
        return airIntensity;
    }

    /** A light turned off is not drawn, and stays in its lighting. */
    public Light2D setEnabled(boolean enabled) {
        this.enabled = enabled;
        return this;
    }

    public final boolean isEnabled() {
        return enabled;
    }

    /**
     * Whether its light is stopped by the occluders of its lighting (grids, Occluder2D, drawers); false by default
     * (a light without shadows costs no occlusion image). A light with shadows draws the occlusion image around its
     * box (bounds); without a box it is shadowed inside the view only.
     */
    public Light2D setShadows(boolean shadows) {
        this.shadows = shadows;
        return this;
    }

    public final boolean castsShadows() {
        return shadows;
    }

    /**
     * How deep its light goes into an occluder, in pixels of the camera of the lighting at zoom 1 (world units x its
     * pixels per unit: the zoom makes it larger with the world), measured from the nearest face it lights, whatever its
     * angle: full on that face, it fades evenly to nothing at that depth (16: over 16 pixels; the other side of a
     * thinner occluder still has some light). 0 for walls whose face stays dark; negative (the default) for the depth
     * of its lighting (Lighting2D.setShadowDepth). Read by the look FADE only (setOccluderLight).
     */
    public Light2D setShadowDepth(float depth) {
        if (Float.isNaN(depth) || Float.isInfinite(depth))
            throw new IllegalArgumentException("The shadow depth of a light is a number: " + depth);
        this.shadowDepth = depth;
        return this;
    }

    /** Its own shadow depth, negative when it takes the one of its lighting (Lighting2D.shadowDepthOf). */
    public final float getShadowDepth() {
        return shadowDepth;
    }

    /** How its light looks in the occluders; null (the default): as its lighting says (Lighting2D.setOccluderLight). */
    public Light2D setOccluderLight(EOccluderLight2D occluderLight) {
        this.occluderLight = occluderLight;
        return this;
    }

    /** Its own look in the occluders, null when it takes the one of its lighting (Lighting2D.occluderLightOf). */
    public final EOccluderLight2D getOccluderLight() {
        return occluderLight;
    }

    /** The edge of the shadows it casts; null (the default): as its lighting says (Lighting2D.setShadowEdge). */
    public Light2D setShadowEdge(EShadowEdge2D shadowEdge) {
        this.shadowEdge = shadowEdge;
        return this;
    }

    /** Its own edge of shadow, null when it takes the one of its lighting (Lighting2D.shadowEdgeOf). */
    public final EShadowEdge2D getShadowEdge() {
        return shadowEdge;
    }

    /** What gives its position when the image is drawn (null: its own position). */
    public Light2D setAnchor(ILightAnchor2D anchor) {
        this.anchor = anchor;
        return this;
    }

    public final ILightAnchor2D getAnchor() {
        return anchor;
    }

    /** The lighting it is in, null when none. */
    public final Lighting2D getLighting() {
        return list == null ? null : list.owner();
    }

    /** Where it was drawn at the last drawing of the image of its lighting, in world units. */
    public final Vector2fc getDrawnPosition() {
        return drawnPosition;
    }

    /** Writes its color decoded to linear into out (multiplied by the intensity drawn, the value added). */
    protected final Vector3f linearColor(Vector3f out) {
        return out.set(ToLinear(color.x), ToLinear(color.y), ToLinear(color.z));
    }

    // ---- Hooks ----

    /**
     * Hook: the box this light can brighten when drawn at (x, y), in world units, written into out as min x, min y,
     * max x, max y; false for none (always drawn). Read when the image is drawn, to leave out a light out of the view.
     */
    protected abstract boolean bounds(float x, float y, Vector4f out);

    /**
     * Hook: draws the light at (x, y) in world units, its linear color multiplied by intensity: added draws
     * (EBlendMode.ADDITIVE) of linear values through {@code camera}, never through Lighting2D.getCamera: the image can
     * be drawn by another one (its view at the pixels of the image). It can change from a call to the next: a renderer
     * drawn alone is given it (setReferenceCamera) at each call. By the batch of the view or alone.
     * Into the light image (its intensity), or over the view for its glow in the air (its air intensity, drawAir).
     * A light of a game makes and frees its own material of the shader EngineResources.LIGHT_2D (or of its own
     * shader), and asks its state with ELightReception2D.NONE: a light receives no light. With shadows
     * (Lighting2D.isShadowed), its material is given the occlusion image by Lighting2D.bindOcclusion, its vertices
     * carry the values of Lighting2D.shadowOf and their place in the image (IOcclusion2D.toOcclusion), and its shader
     * stops its light with utils/shadow2D.glsl.
     */
    protected abstract void draw(Lighting2D lighting, DrawBatch2D batch, Camera2D camera, float x, float y,
                                 float intensity);

    // ---- Lighting ----

    // The lights it is in: null when removed
    final void setList(LightList list) {
        this.list = list;
    }

    final LightList list() {
        return list;
    }

    // Before it is culled and drawn: its anchor read once
    final Vector2fc placeForDrawing() {
        placed = true;
        if (anchor != null)
            anchor.position(this, drawnPosition);
        else
            drawnPosition.set(position);
        return drawnPosition;
    }

    // Where it was drawn in the image (drawAir): placed now when it was not drawn yet
    final Vector2fc placeOfImage() {
        return placed ? drawnPosition : placeForDrawing();
    }

    // Exact sRGB curve, as utils/colorSpace.glsl
    static float ToLinear(float value) {
        if (value <= 0.04045f)
            return value / 12.92f;
        return (float) Math.pow((value + 0.055f) / 1.055f, 2.4f);
    }
}
