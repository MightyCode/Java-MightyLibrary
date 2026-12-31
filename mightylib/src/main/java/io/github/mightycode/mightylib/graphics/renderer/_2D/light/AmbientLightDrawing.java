package io.github.mightycode.mightylib.graphics.renderer._2D.light;

import io.github.mightycode.mightylib.graphics.internal.GLContext;
import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.FrameBuffer;
import io.github.mightycode.mightylib.graphics.renderer._2D.batch.DrawBatch2D;
import io.github.mightycode.mightylib.graphics.surface.BasicBindableObject;
import io.github.mightycode.mightylib.graphics.surface.TextureParameters;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import org.joml.Vector2fc;
import org.joml.Vector3fc;

/*
 * Draws the zones of ambient light of a lighting: into the light image before its lights, and into the image of the
 * ambient light alone, which the AMBIENT draws read instead of the ambient light of the view while a zone is visible
 * (made at the first one). A zone is a quad whose part (its alpha) is 1 out of its fades: it replaces what is under it.
 * Main thread.
 */
final class AmbientLightDrawing {
    private final AmbientLightZoneList zones;
    private FrameBuffer image;
    private Material material;
    private final float[] corners = new float[8];
    // The visible zones of the last placement, by their index in the copy of the list
    private int[] visible = new int[4];
    private int visibleCount;

    AmbientLightDrawing(AmbientLightZoneList zones) {
        this.zones = zones;
    }

    // Places the zones turned on (their anchor read once) and keeps those that touch the view: their number
    int place(LightCulling culling) {
        visibleCount = 0;
        int count = zones.startDrawing();
        if (visible.length < count)
            visible = new int[Math.max(count, visible.length * 2)];
        for (int i = 0; i < count; ++i) {
            AmbientLightZone2D zone = zones.drawnAt(i);
            if (zone == null || !zone.isEnabled())
                continue;
            zone.placeForDrawing();
            if (zone.getWidth() == 0f || zone.getHeight() == 0f)
                continue;
            zone.drawnCorners(corners);
            if (culling.visible(corners))
                visible[visibleCount++] = i;
        }
        return visibleCount;
    }

    int visibleCount() {
        return visibleCount;
    }

    // The image of the ambient light alone, of the size of the light image; null until a zone was visible
    FrameBuffer image() {
        return image;
    }

    void ensureImage(int width, int height) {
        if (image != null && (image.getWidth() != width || image.getHeight() != height)) {
            // The draws asked before may read it
            GLContext.FlushCurrentDraws(GLContext.CAUSE_FRAMEBUFFER);
            image.unload();
            image = null;
        }
        if (image == null)
            image = new FrameBuffer(new BasicBindableObject()
                    .setQualityTexture(TextureParameters.PIXEL_ART_PARAMETERS), width, height,
                    Lighting2D.IMAGE_FORMAT, false);
    }

    // Draws the visible zones into the image bound, cleared to the ambient light of the view (linear), through the
    // camera of the image
    void draw(DrawBatch2D batch, Camera2D camera, Vector3fc ambient) {
        if (visibleCount == 0)
            return;
        if (material == null) {
            material = new Material(EngineResources.AMBIENT_LIGHT_2D);
            material.setBlendMode(EBlendMode.ALPHA);
            material.retain();
        }
        int state = batch.state(material, camera, ELightReception2D.NONE);
        // Its program still loading: drawn once loaded
        if (state < 0)
            return;

        for (int i = 0; i < visibleCount; ++i) {
            // Null: removed since by the anchor of another one
            AmbientLightZone2D zone = zones.drawnAt(visible[i]);
            if (zone != null)
                draw(zone, batch, state, zone.isFaded() ? under(i, zone, ambient) : ambient);
        }
        // The lights over every zone, in a sorted view too
        Lighting2D.KeepOrder(batch);
    }

    // What the zone, the index-th visible one, fades to: the color of the last zone drawn before it at its center, or
    // the ambient light of the view (one answer for the whole zone, its curve is the same everywhere)
    private Vector3fc under(int index, AmbientLightZone2D zone, Vector3fc ambient) {
        Vector2fc center = zone.getDrawnPosition();
        for (int i = index - 1; i >= 0; --i) {
            AmbientLightZone2D other = zones.drawnAt(visible[i]);
            if (other != null && other.covers(center.x(), center.y()))
                return other.linearColor();
        }
        return ambient;
    }

    private void draw(AmbientLightZone2D zone, DrawBatch2D batch, int state, Vector3fc under) {
        Vector3fc color = zone.linearColor();
        float curve = Luminance(color) <= Luminance(under) ? 1f : 0f;
        zone.drawnCorners(corners);
        batch.beginDraw(state);
        for (int i = 0; i < 4; ++i) {
            batch.put(corners[i * 2], corners[i * 2 + 1]);
            batch.put(i == 0 || i == 3 ? 0f : zone.getWidth(), i < 2 ? 0f : zone.getHeight());
            batch.put(zone.getWidth(), zone.getHeight());
            batch.put(zone.getEdgeFadeLeft(), zone.getEdgeFadeTop(), zone.getEdgeFadeRight(),
                    zone.getEdgeFadeBottom());
            batch.put(color.x(), color.y(), color.z(), curve);
        }
        batch.index(0);
        batch.index(1);
        batch.index(2);
        batch.index(0);
        batch.index(2);
        batch.index(3);
        batch.endDraw();
    }

    // Of a linear color
    private static float Luminance(Vector3fc color) {
        return 0.2126f * color.x() + 0.7152f * color.y() + 0.0722f * color.z();
    }

    void release() {
        zones.clear();
        visibleCount = 0;
        if (material != null) {
            material.release();
            material = null;
        }
        if (image != null) {
            image.unload();
            image = null;
        }
    }
}
