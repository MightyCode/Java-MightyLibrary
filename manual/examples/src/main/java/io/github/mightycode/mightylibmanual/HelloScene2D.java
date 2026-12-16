package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * The smallest 2D scene of the manual (home page): a colored rectangle that turns, drawn on a cleared screen.
 */
// @start region=scene
public class HelloScene2D extends Scene {
    // Radians per second
    private static final float TURN_SPEED = 1.5f;

    private RectangleRenderer square;
    private float angle;

    // Once the resources of the scene are loaded: create what it draws
    @Override
    public void launch(String[] args) {
        setClearColor(0.1f, 0.12f, 0.18f);

        square = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        square.setColorMode(new Color4f(0.95f, 0.6f, 0.2f, 1f));
        square.setSizePix(120, 120);
        square.setPosition(new Vector2f(200, 150));
        // Drawn by super.display(), released by super.unload()
        addDisplayable(square);
    }

    // At each tick of the game
    @Override
    public void update() {
        super.update();
        angle += TURN_SPEED * GameTime.DeltaTime();
        square.setRotationZ(angle);
    }

    // At each frame
    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }
}
// @end
