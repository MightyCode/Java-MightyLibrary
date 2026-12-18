package io.github.mightycode.mightylib.graphics.gui;

import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.NineSlice;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RoundedRectangleRenderer;
import io.github.mightycode.mightylib.main.Views;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A plain rectangle, its corners rounded or not, of one color per state: a state without its own color takes the
 * NORMAL one, DISABLED the NORMAL one faded (half its alpha).
 */
public final class ColorDrawable implements IGUIDrawable {
    private final StateColors colors;
    private float cornerRadius;

    // Created at the first draw, on the main thread
    private Material material;
    private RoundedRectangleRenderer rounded;
    private Camera2D roundedCamera;
    private final NineSlice rectangle = new NineSlice();
    private final Color4f roundedColor = new Color4f();
    private final Vector2f position = new Vector2f();
    private final Vector3f scale = new Vector3f();

    /** A rectangle of this color in every state (copied, not null), until a state is given its own. */
    public ColorDrawable(Color4f normal) {
        colors = new StateColors(normal);
    }

    /** The color of a state (copied); null removes it, except for NORMAL. */
    public ColorDrawable setColor(EGUIState state, Color4f color) {
        colors.set(state, color);
        return this;
    }

    /** The color drawn in this state, after the fallbacks (not to be changed). */
    public Color4f color(EGUIState state) {
        return colors.get(state);
    }

    /** Radius of the four corners, in units of the camera; 0 (the default) for sharp corners. */
    public ColorDrawable setCornerRadius(float radius) {
        cornerRadius = Math.max(0, radius);
        return this;
    }

    public float getCornerRadius() {
        return cornerRadius;
    }

    @Override
    public void draw(Camera2D camera, float x, float y, float width, float height, EGUIState state) {
        if (width <= 0 || height <= 0)
            return;

        Color4f color = colors.get(state);
        if (cornerRadius > 0) {
            drawRounded(camera, x, y, width, height, color);
            return;
        }

        if (material == null) {
            material = new Material(EngineResources.COLOR_SHAPE_2D);
            material.retain();
        }
        rectangle.destination(x, y, width, height);
        Views.current().batch2D().drawNineSlice(material, camera, rectangle, color, 0, 0f);
    }

    private void drawRounded(Camera2D camera, float x, float y, float width, float height, Color4f color) {
        if (rounded == null) {
            rounded = new RoundedRectangleRenderer();
            // The color is read at each display: changed in place
            rounded.setColorMode(roundedColor);
        }

        roundedColor.set(color);
        if (roundedCamera != camera) {
            roundedCamera = camera;
            rounded.setReferenceCamera(camera);
        }
        rounded.setCornerRadius(cornerRadius);
        rounded.setPosition(position.set(x, y));
        // In units of the camera, whatever its pixels per unit
        rounded.setScale(scale.set(width, height, 1f));
        rounded.display();
    }

    @Override
    public void unload() {
        if (material != null) {
            material.release();
            material = null;
        }
        if (rounded != null) {
            rounded.unload();
            rounded = null;
            roundedCamera = null;
        }
    }
}
