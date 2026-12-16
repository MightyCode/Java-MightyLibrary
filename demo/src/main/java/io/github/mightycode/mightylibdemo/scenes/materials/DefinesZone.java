package io.github.mightycode.mightylibdemo.scenes.materials;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.IShaderService;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_I;

/**
 * The defines of the shaders. Two entries of resources/shaders/shaders.json on the same files: definesDemo2D without
 * define (left), definesDemoTinted2D with "defines": {"TINT": ...} (right, tinted blue). The key sets or removes the
 * global define DEMO_INVERT (IShaderService.setDefine): every shader is read again, the colors of both squares are
 * inverted. The define is removed at the unload if the zone set it; one set before (command shaders) is left.
 */
public final class DefinesZone {
    /** The key of the zone (GLFW_KEY_..., a position), for the help of the scene. */
    public static final int INVERT_KEY = GLFW_KEY_I;

    private static final String INVERT = "DEMO_INVERT";
    private static final float SQUARE = 200;

    private final IShaderService shaders;
    private final DemoZoneArea area;

    private RectangleRenderer plain;
    private RectangleRenderer tinted;
    private Text state;
    private boolean shownInverted;
    // DEMO_INVERT set by this zone: removed at its unload
    private boolean setHere;

    // rect = {left, top, width, height} in units of the world; shaders = the shader service of the engine
    public DefinesZone(IShaderService shaders, float[] rect) {
        this.shaders = shaders;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Defines of the shaders");

        float centerY = area.y() + 70 + SQUARE / 2f;
        plain = square("definesDemo2D", new Vector2f(area.centerX() - 130, centerY));
        tinted = square("definesDemoTinted2D", new Vector2f(area.centerX() + 130, centerY));

        state = area.text(DemoZoneArea.MARGIN, 70 + SQUARE + 20, 20);
        shownInverted = shaders.defines().containsKey(INVERT);
        showState();
    }

    private static RectangleRenderer square(String shader, Vector2f center) {
        RectangleRenderer square = new RectangleRenderer(shader);
        square.setColorMode(new Color4f(1f, 0.85f, 0.5f, 1f));
        square.setReferenceDirection(EDirection.None);
        square.setSizePix(SQUARE, SQUARE);
        square.setPosition(center);
        return square;
    }

    private void showState() {
        state.setText("Same GLSL files, two entries of shaders.json. Left: definesDemo2D, no define. Right: "
                + "definesDemoTinted2D, the define TINT of its entry.\nGlobal define " + INVERT + ": "
                + (shownInverted ? "set" : "not set") + ", every shader is read again when it changes.");
    }

    public void update(KeyboardManager keyboard) {
        if (keyboard.keyPressed(INVERT_KEY)) {
            if (shaders.defines().containsKey(INVERT)) {
                shaders.removeDefine(INVERT);
                setHere = false;
            } else {
                shaders.setDefine(INVERT, "");
                setHere = true;
            }
        }

        // Also changed by the command shaders
        boolean inverted = shaders.defines().containsKey(INVERT);
        if (inverted != shownInverted) {
            shownInverted = inverted;
            showState();
        }
    }

    public void display() {
        area.display();
        plain.display();
        tinted.display();
    }

    // A global define stays until removed: the other scenes find the shaders as they were
    public void unload() {
        if (setHere)
            shaders.removeDefine(INVERT);
        area.unload();
        if (plain != null)
            plain.unload();
        if (tinted != null)
            tinted.unload();
    }
}
