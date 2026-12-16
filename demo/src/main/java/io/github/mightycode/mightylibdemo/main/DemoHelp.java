package io.github.mightycode.mightylibdemo.main;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.utils.IUpdatable;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.scenes.DemoScenes;
import io.github.mightycode.mightylibdemo.scenes.EDemoGroup;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_A;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_D;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_CONTROL;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT_SHIFT;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_S;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_W;

/**
 * The help panel of a scene of the demo: its keys and its commands (the description of a scene only says what it
 * shows). Closed at the start, with the reminder "F1: help" in the bottom right corner; F1 (ActionId.HELP) opens and
 * closes it. Drawn on the screen camera of the scene, over what the scene draws: the scene calls display() last, in
 * its own display. Updated and unloaded with the scene.
 * {@code help = DemoHelp.of(this); help.keys(help.key(GLFW_KEY_E) + " pulls a lever").commands("entities list");}
 * The line of the free camera is added when the scene called DemoCamera.free, the line of the zones when the scene
 * declares zones in DemoScenes.
 */
public final class DemoHelp implements IUpdatable {
    private static final Color4f PANEL_COLOR = new Color4f(0.04f, 0.06f, 0.12f, 0.92f);
    private static final Color4f TITLE_COLOR = new Color4f(1f, 0.85f, 0.4f, 1f);
    private static final Color4f TEXT_COLOR = new Color4f(0.95f, 0.95f, 0.95f, 1f);
    private static final Color4f HINT_COLOR = new Color4f(0.8f, 0.8f, 0.8f, 1f);

    // Of the height of the virtual window: the panel reads the same in a small window (480 x 270)
    private static final float TEXT_SIZE = 1f / 40f;
    private static final float MIN_TEXT_SIZE = 8f;
    private static final float MAX_TEXT_SIZE = 26f;
    private static final float TITLE_SCALE = 1.4f;
    // Of the width of the virtual window, the widest the text gets before it wraps
    private static final float MAX_WIDTH = 0.86f;

    private final Scene scene;
    private final List<String> keys = new ArrayList<>();
    private final List<String> commands = new ArrayList<>();

    private final RectangleRenderer panel;
    private final Text title;
    private final Text text;
    private final Text hint;

    private boolean open;
    // The text or the place of the panel is to compute again (a line added, the panel opened for the first time)
    private boolean dirty = true;

    private DemoHelp(Scene scene) {
        this.scene = scene;

        Vector2i window = scene.context().getWindow().getInfo().getVirtualSizeRef();
        float size = Math.max(MIN_TEXT_SIZE, Math.min(MAX_TEXT_SIZE, window.y * TEXT_SIZE));

        panel = new RectangleRenderer("colorShape2D");
        panel.setColorMode(PANEL_COLOR);
        panel.setReferenceCamera(scene.screenCamera2D());

        title = new Text();
        title.setFontSize(size * TITLE_SCALE).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setColor(TITLE_COLOR);
        title.setReferenceCamera(scene.screenCamera2D());

        text = new Text();
        text.setFontSize(size).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setColor(TEXT_COLOR).setMaxWidth(window.x * MAX_WIDTH);
        text.setReferenceCamera(scene.screenCamera2D());

        hint = new Text();
        hint.setFontSize(size).setReference(EDirection.RightDown).setAlignment(ETextAlignment.Right)
                .setColor(HINT_COLOR).setPosition(new Vector2f(window.x - size * 0.6f, window.y - size * 0.4f))
                .setText(DemoHelpText.HINT);
        hint.setReferenceCamera(scene.screenCamera2D());
    }

    /** The help of this scene (call it in the launch of the scene): updated and unloaded with it. */
    public static DemoHelp of(Scene scene) {
        DemoHelp help = new DemoHelp(scene);
        scene.addUpdatable(help);
        return help;
    }

    /** More lines of the section of the keys, one per key or group of keys ("E pulls a lever"). */
    public DemoHelp keys(String... lines) {
        keys.addAll(Arrays.asList(lines));
        dirty = true;
        return this;
    }

    /** More lines of the section of the commands, one per command as typed in the console ("entities list"). */
    public DemoHelp commands(String... lines) {
        commands.addAll(Arrays.asList(lines));
        dirty = true;
        return this;
    }

    @Override
    public void update() {
        if (scene.context().getInputManager().inputPressed(ActionId.HELP))
            open = !open;
    }

    @Override
    public void postUpdate() {}

    /** Draws the reminder, or the panel when it is open: the last draw of the display of the scene. */
    public void display() {
        if (!open) {
            hint.display();
            return;
        }

        if (dirty)
            layout();
        panel.display();
        title.display();
        text.display();
    }

    // The panel in the middle of the window, around its title and its text
    private void layout() {
        dirty = false;

        Class<? extends Scene> type = scene.getClass();
        EDemoGroup group = DemoScenes.GroupOf(type);
        title.setText(DemoHelpText.Title(DemoScenes.RelativeName(type), group == null ? null : group.label()));

        InputAction drag = DemoCamera.DragOf(scene);
        String cameraLine = drag == null ? null : cameraLine(drag);
        String zonesLine = DemoScenes.ZonesOf(type).isEmpty() ? null : DemoHelpText.ZONES;
        text.setText(DemoHelpText.Build(keys, cameraLine, zonesLine, commands));

        Vector2i window = scene.context().getWindow().getInfo().getVirtualSizeRef();
        float padding = text.getFontSize();
        float gap = padding * 0.5f;
        Vector2f titleSize = title.size();
        Vector2f textSize = text.size();
        float width = Math.max(titleSize.x, textSize.x);
        float height = titleSize.y + gap + textSize.y;
        float left = (window.x - width) * 0.5f;
        float top = Math.max(padding, (window.y - height) * 0.5f);

        panel.setPosition(new Vector2f(left - padding, top - padding));
        panel.setSizePix(width + 2 * padding, height + 2 * padding);
        title.setPosition(new Vector2f(left, top));
        text.setPosition(new Vector2f(left, top + titleSize.y + gap));
    }

    /**
     * The label of a key (GLFW_KEY_..., a position) in the layout of the keyboard of the scene, the name the lines of
     * the keys give it: "Z" for GLFW_KEY_W on an AZERTY keyboard; a key of the row of the digits by its digit
     * (DemoHelpText.KeyName).
     */
    public String key(int glfwKey) {
        return DemoHelpText.KeyName(glfwKey,
                scene.context().getInputManager().getKeyboardManager().keyLabel(glfwKey));
    }

    /**
     * The line of the keys of the free 3D camera (AxisId.freeCamera3DInputs), named by their labels, for keys(...):
     * moving, up and down, faster.
     */
    public String camera3DKeys() {
        return key(GLFW_KEY_W) + " " + key(GLFW_KEY_A) + " " + key(GLFW_KEY_S) + " " + key(GLFW_KEY_D)
                + " and the mouse move the camera, " + key(GLFW_KEY_SPACE) + " and " + key(GLFW_KEY_LEFT_CONTROL)
                + " up and down, " + key(GLFW_KEY_LEFT_SHIFT) + " faster";
    }

    // The keys of the free camera named by their labels in the layout of the keyboard of the scene
    private String cameraLine(InputAction drag) {
        return DemoHelpText.CameraLine(key(GLFW_KEY_W), key(GLFW_KEY_A), key(GLFW_KEY_S), key(GLFW_KEY_D),
                drag.equals(ActionId.MIDDLE_CLICK) ? "middle" : "right");
    }

    @Override
    public void unload() {
        panel.unload();
        title.unload();
        text.unload();
        hint.unload();
    }
}
