package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.gui.Button;
import io.github.mightycode.mightylib.graphics.gui.ButtonStyle;
import io.github.mightycode.mightylib.graphics.gui.EGUIState;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.GamepadManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.screen.MenuScreen;
import io.github.mightycode.mightylib.scenes.screen.RollingScreen;
import io.github.mightycode.mightylib.scenes.screen.Screen;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * The example of the guide Screens: a level with its pause in one line, a confirmation over it, the pause of a gamepad
 * unplugged, a bag written by the game that does not stop it, a screen registered by the game and replaced by a mod, and two that roll: the credits and
 * the best times.
 */
public class PauseMenu extends Scene {
    // @start region=register
    static final Identifier OPTIONS = Identifier.of("adventure", "options");

    static final class AdventurePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "adventure";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.screens().register(OPTIONS, MenuScreen.class,
                    () -> new MenuScreen().setTitle("Options").add("Back"), "The options of the game");
        }
    }
    // @end

    // @start region=replace
    static final class HardModePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "hardmode";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.screens().replace(OPTIONS, MenuScreen.class,
                    () -> new MenuScreen().setTitle("No options here").add("Suffer"), "The options of the hard mode");
        }
    }
    // @end

    /** The settings of the game: the screens of its plugin. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new AdventurePlugin());
    }

    private RectangleRenderer walker;
    private float walked;
    private boolean left;

    // @start region=pause
    @Override
    public void launch(String[] args) {
        screens().setPauseScreen(this::pause);
        createLevel();
    }

    private Screen pause() {
        return new MenuScreen().setTitle("Pause")
                .add("Resume")
                .addKeepingOpen("Options", () -> screens().open(OPTIONS))
                .addKeepingOpen("Leave", () -> screens().open(confirmation()));
    }
    // @end

    private void createLevel() {
        // @start region=focus
        screens().setPausesOnFocusLost(true);
        // @end
        setClearColor(0.2f, 0.4f, 0.5f);
        walker = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        walker.setReferenceCamera(screenCamera2D());
        walker.setColorMode(new Color4f(1, 0.9f, 0.4f, 1));
        walker.setSizePix(30, 30);
    }

    // @start region=confirmation
    private Screen confirmation() {
        return new MenuScreen().setMessage("Leave the level? What you found is lost.")
                .add("Leave", this::leave)
                .add("Stay");
    }
    // @end

    private void leave() {
        left = true;
        screens().closeAll();
    }

    // @start region=bag
    /** What the player carries, from the right edge; the game goes on behind it. */
    static final class Bag extends Screen {
        private ButtonStyle style;
        private Button apple;
        private int apples = 3;

        Bag() {
            setPausesGame(false).setSlide(EDirection.Right, 0.2f);
        }

        @Override
        protected void launch() {
            style = ButtonStyle.textOnly().setTextColor(EGUIState.NORMAL, new Color4f(1, 1, 1, 1));
            apple = group().add(new Button(context(), style));
            apple.setPosition(screenCamera2D().getViewWidth() - 220, 60).setSize(200, 40);
            showApples();
        }

        private void showApples() {
            apple.setText("Eat an apple (" + apples + ")").setEnabled(apples > 0);
        }

        @Override
        protected void update() {
            if (group().activated() == apple) {
                --apples;
                showApples();
            }
        }

        @Override
        protected void unload() {
            // The group unloads its elements, not the style they share
            style.unload();
        }

        int apples() {
            return apples;
        }
    }
    // @end

    /** Opens the bag over the level. */
    Bag openBag() {
        // @start region=open
        Bag bag = screens().open(new Bag());
        // @end
        return bag;
    }

    // @start region=credits
    void openCredits() {
        screens().open(new RollingScreen()
                .addTitle("The Lost Lever")
                .add("A game by Ada")
                .addSpace(40)
                .addTitle("Music")
                .add("\"Under the hill\", Grace\nCC BY 4.0"));
    }
    // @end

    // @start region=times
    /** The best times, a column of names and one of times under a title. */
    static final class BestTimes extends RollingScreen {
        private static final String[] NAMES = {"Ada", "Grace", "Alan"}, TIMES = {"1:02", "1:15", "2:40"};

        @Override
        protected void placeContent() {
            float middle = screenCamera2D().getViewWidth() / 2;
            place(newText().setText("Best times"), middle, 0);
            // Read once: both columns are at the same height
            float top = contentHeight() + 20;
            place(column(NAMES, EDirection.RightUp), middle - 10, top);
            place(column(TIMES, EDirection.LeftUp), middle + 10, top);
        }

        private Text column(String[] lines, EDirection reference) {
            return newText().setReference(reference).setText(String.join("\n", lines));
        }
    }
    // @end

    // @start region=unplugged
    private void pauseForALostGamepad() {
        GamepadManager gamepads = inputs().getGamepadManager();
        // True until the player has one again: under a menu, the pause waits for it to close
        if (!gamepads.isGamepadLost(0) || !screens().isEmpty())
            return;

        // Said once: the player may go on with the keyboard
        gamepads.forgetLostGamepad(0);
        screens().openPause(new MenuScreen().setTitle("Gamepad unplugged")
                .setMessage("Plug it back, or go on with the keyboard.")
                .add("Resume"));
    }
    // @end

    // @start region=update
    @Override
    public void update() {
        super.update();
        pauseForALostGamepad();
        // Called under a screen too, but no key is seen there, and this delta is 0 in a pause
        walked += 60 * engine().time().game().delta();
        walker.setPosition(new Vector2f(walked, 200));
    }
    // @end

    @Override
    public void display() {
        setVirtualScene();
        clear();
        walker.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        if (walker != null)
            walker.unload();
    }

    /** How far the walker went, in virtual pixels. */
    float walked() {
        return walked;
    }

    /** Whether the player chose to leave. */
    boolean isLeft() {
        return left;
    }
}
