package io.github.mightycode.mightylibdemo.scenes.lighting;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.Occluder2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * A rectangle of the world that stops the light, turned around its center: an occluder of the engine
 * (Occluder2D.setRotation) and its drawing, turned alike. Main thread.
 */
public final class TurnedBar {
    private final Occluder2D occluder;
    private final RectangleRenderer rectangle;

    /**
     * @param centerX its center, in world units
     * @param centerY its center, in world units
     * @param width   its width before it turns, in world units
     * @param height  its height before it turns, in world units
     */
    public TurnedBar(Lighting2D lighting, float centerX, float centerY, float width, float height, Color4f color) {
        occluder = new Occluder2D(width, height).setPosition(centerX, centerY);
        lighting.addOccluder(occluder);
        rectangle = ZoneShapes.rectangleOf(width, height, color);
        rectangle.setReferenceDirection(EDirection.None);
        rectangle.setPosition(new Vector2f(centerX, centerY));
    }

    /** Its turn around its center, in radians. */
    public void setAngle(float radians) {
        occluder.setRotation(radians);
        rectangle.setRotationZ(radians);
    }

    public float getAngle() {
        return occluder.getRotation();
    }

    /** Not enabled, it stops no light; not to be displayed then. */
    public void setEnabled(boolean enabled) {
        occluder.setEnabled(enabled);
    }

    public void display() {
        rectangle.display();
    }

    public void unload() {
        rectangle.unload();
    }
}
