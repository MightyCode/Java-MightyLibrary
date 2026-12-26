package io.github.mightycode.mightylib.scenes.screen;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderValue;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

// The color between a screen and what is below, over the whole virtual screen. Its camera is its own: it stays in
// place whatever the screen does with its cameras
final class ScreenVeil {
    private final Camera2D camera;
    private final RectangleRenderer renderer;
    private final Color4f color = new Color4f();
    private final ShaderValue colorValue;
    private final Vector2f size = new Vector2f();

    ScreenVeil(Camera2D camera) {
        this.camera = camera;
        renderer = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        renderer.setReferenceCamera(camera);
        renderer.setPosition(new Vector2f(0, 0));
        colorValue = renderer.setColorMode(color);
        resize();
    }

    private void resize() {
        if (size.x == camera.getViewWidth() && size.y == camera.getViewHeight())
            return;

        size.set(camera.getViewWidth(), camera.getViewHeight());
        renderer.setSizePix(size.x, size.y);
    }

    // Part of the opacity of the color, from 0 (nothing) to 1
    void display(Color4f wanted, float part) {
        if (wanted.w * part <= 0)
            return;

        resize();
        color.set(wanted.x, wanted.y, wanted.z, wanted.w * part);
        colorValue.markChanged();
        renderer.display();
    }

    void unload() { renderer.unload(); }
}
