package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.GUIList;
import io.github.mightycode.mightylib.graphics.gui.SVGDrawable;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.inputs.inputType.EInputType;
import io.github.mightycode.mightylib.inputs.inputType.InputSimple;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.svg.SVGDataLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;

import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

/**
 * The example of the page about the GUI: buttons drawn from one SVG file (assets/buttons/svg/menu-button.svg), a group
 * per state shown by an SVGDrawable, every button in nine-slice by the rectangle "slice" of the file (the corners kept
 * on the wide one too); one of them disabled. A click activates the button under the mouse.
 */
public class SVGButtons extends Scene {
    /** The action of a click (left button of the mouse). */
    public static final InputAction CLICK = InputAction.of("buttons:click");

    /** The settings of the game: its files in its jar, the click. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ButtonsPlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/buttons/), the loader of the SVG files, the click
    private static final class ButtonsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "buttons";
        }

        @Override
        public void register(EngineRegistry registry) {
            // The SVG files are read by an optional loader
            registry.resources().add(new SVGDataLoader()).classpath();
            registry.inputs().action(CLICK, new InputSimple(GLFW_MOUSE_BUTTON_1, EInputType.Mouse));
        }
    }

    private ButtonStyle style;
    private GUIList buttons;
    private int clicks;

    // The SVG file loaded before the launch
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"buttons"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.1f, 0.12f, 0.18f);

        // @start region=style
        // One style for every button: the states of the file, a white text
        style = new ButtonStyle()
                .setBackground(new SVGDrawable("menu-button"))
                .setTextColor(EGUIState.NORMAL, new Color4f(1f, 1f, 1f, 1f));
        // @end

        // @start region=buttons
        buttons = new GUIList(context().getInputManager(), context().getMouseManager());
        buttons.setupActivationActions(CLICK);
        buttons.put(0, button("Play", 40, 40, 160, 40));
        // Never hovered nor activated: drawn by the group "disabled"
        buttons.put(1, button("Locked", 220, 40, 160, 40).setEnabled(false));
        // Corners of the size of the file, edges stretched: the rectangle "slice" of the file
        buttons.put(2, button("A wide button", 40, 100, 340, 56));
        // @end
    }

    // A button of the style, its rectangle in virtual pixels of the screen
    private Button button(String text, float x, float y, float width, float height) {
        Button button = new Button(context(), style);
        button.setPosition(x, y).setSize(width, height).setText(text);
        return button;
    }

    // @start region=update
    @Override
    public void update() {
        super.update();
        // The states of the buttons (hovered, pressed, disabled) and the one activated at this tick
        buttons.update();
        if (buttons.getActivated() != null)
            ++clicks;
    }
    // @end

    /** The buttons, by id: 0 Play, 1 Locked, 2 the wide one. */
    public Button button(int id) {
        return (Button) buttons.get(id);
    }

    /** The activations seen since the launch. */
    public int clicks() {
        return clicks;
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        buttons.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (buttons == null)
            return;
        // The buttons first, then their style (it owns the drawing)
        buttons.unload();
        style.unload();
    }
}
