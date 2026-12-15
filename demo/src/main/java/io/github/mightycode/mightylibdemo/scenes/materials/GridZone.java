package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer.EBlendMode;
import io.github.mightycode.mightylib.graphics.renderer.Material;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_T;

/**
 * A grid of sprites drawing with one Material: a change of its texture or of its blend mode is made once, every
 * sprite follows. The sprites lie on a grey panel, where the additive and the multiply modes can both be seen.
 */
public final class GridZone {
    /** The keys of the zone (GLFW_KEY_..., positions), for the help of the scene. */
    public static final int TEXTURE = GLFW_KEY_T;
    public static final int BLEND = GLFW_KEY_B;

    private static final String[] TEXTURES = {"painting", "hexagon", "slime"};
    private static final EBlendMode[] BLENDS = {EBlendMode.ALPHA, EBlendMode.ADDITIVE, EBlendMode.MULTIPLY};
    private static final int COLUMNS = 6;
    private static final int ROWS = 3;
    private static final float SPRITE = 80;
    private static final float STEP = 95;
    // The panel under the sprites: a margin of PADDING around the grid
    private static final float PADDING = 10;

    private final DemoZoneArea area;

    // One material for the whole grid: changed once, every sprite changes
    private Material material;
    private RectangleRenderer panel;
    private final List<RectangleRenderer> sprites = new ArrayList<>();
    private int textureIndex;
    private int blendIndex;
    private Text state;

    // rect = {left, top, width, height} in units of the world
    public GridZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("One material for a grid of sprites");

        float left = area.x() + DemoZoneArea.MARGIN;
        float top = area.y() + 70;
        panel = new RectangleRenderer("colorShape2D");
        panel.setColorMode(new Color4f(0.5f, 0.5f, 0.55f, 1f));
        panel.setSizePix(2 * PADDING + (COLUMNS - 1) * STEP + SPRITE, 2 * PADDING + (ROWS - 1) * STEP + SPRITE);
        panel.setPosition(new Vector2f(left, top));

        // Retained by each sprite, freed with the last one
        material = new Material("texture2D").setMainTexture(TEXTURES[0]);
        for (int row = 0; row < ROWS; ++row) {
            for (int column = 0; column < COLUMNS; ++column) {
                RectangleRenderer sprite = new RectangleRenderer(material);
                sprite.setSizePix(SPRITE, SPRITE);
                sprite.setPosition(new Vector2f(left + PADDING + column * STEP, top + PADDING + row * STEP));
                sprites.add(sprite);
            }
        }

        state = area.text(DemoZoneArea.MARGIN, 70 + 2 * PADDING + (ROWS - 1) * STEP + SPRITE + 15, 20);
        showState();
    }

    public void update(KeyboardManager keyboard) {
        boolean changed = false;
        if (keyboard.keyPressed(TEXTURE)) {
            textureIndex = (textureIndex + 1) % TEXTURES.length;
            material.setMainTexture(TEXTURES[textureIndex]);
            changed = true;
        }
        if (keyboard.keyPressed(BLEND)) {
            blendIndex = (blendIndex + 1) % BLENDS.length;
            material.setBlendMode(BLENDS[blendIndex]);
            changed = true;
        }
        if (changed)
            showState();
    }

    private void showState() {
        state.setText("Texture " + TEXTURES[textureIndex] + ", blend " + BLENDS[blendIndex] + ", "
                + material.references() + " references, version " + material.version());
    }

    public void display() {
        area.display();
        panel.display();
        for (RectangleRenderer sprite : sprites)
            sprite.display();
    }

    // The material is freed with its last sprite
    public void unload() {
        area.unload();
        if (panel != null)
            panel.unload();
        for (RectangleRenderer sprite : sprites)
            sprite.unload();
        sprites.clear();
    }
}
