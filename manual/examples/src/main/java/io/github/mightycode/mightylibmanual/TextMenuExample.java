package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.ColorDrawable;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.gui.TextMenu;
import io.github.mightycode.mightylib.graphics.gui.TextMenuEntry;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.inputs.Gamepad;
import io.github.mightycode.mightylib.inputs.InputAction;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.sound.SoundData;
import io.github.mightycode.mightylib.resources.sound.SoundLoader;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;

import static io.github.mightycode.mightylib.inputs.inputType.Bindings.any;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.button;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.key;
import static io.github.mightycode.mightylib.inputs.inputType.Bindings.mouse;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_DOWN;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_UP;
import static org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_1;

/**
 * The example of the guide Text menus: the title screen of a game (TextMenu), an entry disabled until there is a game
 * to continue, two hidden until the options are asked, one of them a value changed by Left and Right, the sounds of the
 * menu, a style of its own, and a menu read by one player.
 */
public class TextMenuExample extends Scene {
    // @start region=actions
    static final InputAction UP = InputAction.of("title:up");
    static final InputAction DOWN = InputAction.of("title:down");
    static final InputAction VALIDATE = InputAction.of("title:validate");
    static final InputAction CLICK = InputAction.of("title:click");

    static final class TitlePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "title";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.inputs()
                    .action(UP, any(key(GLFW_KEY_UP), button(Gamepad.BUTTON_DPAD_UP)))
                    .action(DOWN, any(key(GLFW_KEY_DOWN), button(Gamepad.BUTTON_DPAD_DOWN)))
                    .action(VALIDATE, any(key(GLFW_KEY_ENTER), button(Gamepad.BUTTON_SOUTH)))
                    .action(CLICK, mouse(GLFW_MOUSE_BUTTON_1));
            // The sounds of the menu are in the jar of the game (assets/title/)
            registry.resources().classpath().add(new SoundLoader());
        }
    }
    // @end

    /** The settings of the game: its actions and its sounds. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new TitlePlugin());
    }

    private static final String[] LEVELS = {"Easy", "Normal", "Hard"};
    private static final String WEBSITE = "https://example.org/my-game";
    private static final String WEBSITE_LABEL = "Website";

    private TextMenu menu;
    private TextMenuEntry resume, sound, level, website;
    private int chosenLevel;
    private ButtonStyle style;
    private ColorDrawable news;
    private String done = "";

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"title"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.1f, 0.12f, 0.18f);

        // @start region=menu
        menu = new TextMenu(context());
        menu.setPosition(200, 60).setSpacing(40).setFontSize(24)
                .setupActions(UP, DOWN, VALIDATE).setClickActions(CLICK);
        menu.add("Play", this::play);
        resume = menu.add("Continue", this::resume).setEnabled(false);
        menu.add("Options", this::showOptions);
        sound = menu.add("Sound: on", this::switchSound).setVisible(false);
        level = menu.add("Level: " + LEVELS[chosenLevel], () -> changeLevel(1)).setVisible(false);
        website = menu.add(WEBSITE_LABEL, this::showWebsite);
        TextMenuEntry quit = menu.add("Quit", () -> context().requestClose());
        // @end

        // @start region=side
        level.onSide(direction -> changeLevel(direction == EDirection.Right ? 1 : -1));
        // @end

        // @start region=space
        quit.setSpaceBefore(20);
        // @end

        // @start region=icon
        // A yellow square: there is something new on the website
        news = new ColorDrawable(new Color4f(1f, 0.85f, 0.3f, 1f));
        website.setIconAfter(news, 8, 8);
        // @end

        // @start region=sounds
        menu.setMoveSound(resources().getResource(SoundData.class, "tick"))
                .setValidateSound(resources().getResource(SoundData.class, "confirm"));
        // @end

        // @start region=style
        style = ButtonStyle.textOnly()
                .setTextColor(EGUIState.NORMAL, new Color4f(0.8f, 0.8f, 0.85f, 1f))
                .setTextColor(EGUIState.HOVERED, new Color4f(1f, 0.85f, 0.3f, 1f))
                .setTextColor(EGUIState.PRESSED, new Color4f(1f, 0.85f, 0.3f, 1f))
                .setTextDecoration(EGUIState.HOVERED, "- ", " -");
        menu.setStyle(style);
        // @end
    }

    private void play() {
        done = "play";
        // There is a game to continue from now on
        resume.setEnabled(true);
    }

    private void resume() {
        done = "continue";
    }

    // @start region=change
    private void showOptions() {
        sound.setVisible(!sound.isVisible());
        level.setVisible(sound.isVisible());
    }

    private void switchSound() {
        boolean on = sound.label().endsWith("off");
        sound.setLabel(on ? "Sound: on" : "Sound: off");
    }
    // @end

    // @start region=level
    private void changeLevel(int way) {
        chosenLevel = Math.floorMod(chosenLevel + way, LEVELS.length);
        level.setLabel("Level: " + LEVELS[chosenLevel]);
    }
    // @end

    // @start region=link
    private void showWebsite() {
        // No browser: the player can still read the address
        if (!engine().links().open(WEBSITE))
            website.setLabel(WEBSITE);
        website.setIconAfter(null, 0, 0);
    }
    // @end

    // @start region=tick
    @Override
    public void update() {
        super.update();
        menu.update();
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        menu.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (menu == null)
            return;
        menu.unload();
        // Given to the menu, still ours
        style.unload();
        news.unload();
    }
    // @end

    // @start region=player
    /** The menu of one player, in their half of the screen: only their keys or their gamepad move it. */
    TextMenu menuOf(int player, float left) {
        TextMenu theirs = new TextMenu(context());
        theirs.setInputs(context().getInputManager().player(player)).setMouse(null)
                .setupActions(UP, DOWN, VALIDATE)
                .setAlignment(ETextAlignment.Left).setPosition(left, 60).setSpacing(40);
        return theirs;
    }
    // @end

    TextMenu menu() {
        return menu;
    }

    /** What the last action did: play, continue, or nothing yet (empty). */
    String done() {
        return done;
    }
}
