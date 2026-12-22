package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.ELightReception2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * A white plate drawn under dark texts, that no light changes: readable on a dark background, in a dark zone as in a
 * lit one. One plate serves every text of a camera, at the size of each.
 */
public final class TextPlate {
    private static final Color4f COLOR = new Color4f(1f, 1f, 1f, 1f);
    // Around the text, in parts of the size of its font
    private static final float MARGIN_X = 0.45f;
    private static final float MARGIN_Y = 0.15f;

    private final RectangleRenderer plate;

    /** A plate for the texts seen by this camera; null: the texts of the world, on the camera of the scene. */
    public TextPlate(Camera camera) {
        plate = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        plate.setColorMode(COLOR);
        plate.setLightReception(ELightReception2D.NONE);
        plate.setReferenceCamera(camera);
    }

    /** Draws the plate around the text, then the text; nothing for an empty text. */
    public void display(Text text) {
        if (text.text().isEmpty())
            return;

        float marginX = text.getFontSize() * MARGIN_X;
        float marginY = text.getFontSize() * MARGIN_Y;
        Vector2f corner = text.leftUpPosition();
        Vector2f size = text.size();
        plate.setPosition(new Vector2f(corner.x - marginX, corner.y - marginY));
        // In units of the camera, as the size of the text
        plate.setScale(new Vector3f(size.x + 2 * marginX, size.y + 2 * marginY, 1f));
        plate.display();
        text.display();
    }

    /** Releases the plate; the texts stay to their owner. */
    public void unload() {
        plate.unload();
    }
}
