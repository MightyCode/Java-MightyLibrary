package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.light.Lighting2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.light.PointLight2D;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * The smallest lit scene (2D lighting): a dark ambient and a warm point light over a wall. What is drawn on the
 * screen camera (a HUD) is not lit.
 */
// @start region=scene
public class LitRoom extends Scene {
    @Override
    public void launch(String[] args) {
        setClearColor(0.5f, 0.5f, 0.55f);

        // The lighting of the scene: its image is drawn at each frame, before the world
        Lighting2D lighting = enableLighting2D();
        lighting.setAmbient(new Color4f(0.15f, 0.15f, 0.25f, 1f));

        PointLight2D torch = new PointLight2D(240, 240);
        torch.setColor(new Color4f(1f, 0.75f, 0.4f, 1f)).setIntensity(1.5f).setPosition(200, 150);
        lighting.add(torch);

        // Drawn with the camera of the scene: lit
        RectangleRenderer wall = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        wall.setColorMode(new Color4f(0.8f, 0.8f, 0.75f, 1f));
        wall.setSizePix(400, 300);
        wall.setPosition(new Vector2f(0, 0));
        addDisplayable(wall);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }
}
// @end
