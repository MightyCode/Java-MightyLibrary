package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.MainLoop;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import io.github.mightycode.mightylibdemo.main.Main;
import org.joml.Vector2f;

import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;

/**
 * Two engines with windows on one thread: L launches a second engine of the demo (MainLoop.launch) in its own window,
 * on the menu, whose arrows play a sound. Each window gets its own keys and mouse, both engines play their sounds at
 * once, closing the second window stops the second engine only. ESCAPE goes back to the menu, the second engine runs
 * on: back in the scene, L launches another one only once it stopped.
 * Each engine has its own log: its thresholds (log level in its console), its problems (command problems), and its
 * lines named "--[name] ..." in the terminal while both run.
 * Check: python tools/scenario.py "scene TwoEnginesScene" wait-loaded "input key L" "wait 2" "?engines" "?gl summary"
 * "log \[ 5"
 */
public class TwoEnginesScene extends Scene {
    private static final String HELP = "L: launch a second engine of the demo (its own window, menu, sounds)\n"
            + "ZQSD / arrows, right drag, wheel: camera\nESCAPE: menu (the second engine runs on)";

    private Text help;
    private Text state;
    // The exit status of the second engine, null before L. Kept across the visits of the scene (ESCAPE, then back): one
    // second engine at a time, its folder of the player is its own. Read and written on the GLFW thread only, where
    // every engine with windows runs
    private static CompletableFuture<Integer> second;
    private String shownState;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("L launches a second engine of the demo in its own window");

        DemoCamera.free(this);
        setClearColor(0.1f, 0.12f, 0.18f);
        Camera2D hud = screenCamera2D();

        help = text(new Vector2f(40, 40), 26, hud).setText(HELP);
        state = text(new Vector2f(40, 160), 26, hud);
        showState();
    }

    private static Text text(Vector2f position, float size, Camera2D hud) {
        Text text = new Text();
        text.setFontSize(size)
                .setReference(EDirection.LeftUp)
                .setAlignment(ETextAlignment.Left)
                .setPosition(position)
                .setColor(new Color4f(1f))
                .setText(" ");
        text.setReferenceCamera(hud);
        return text;
    }

    // The demo once more: another title, no debug server, a folder of the player of its own
    private static EngineConfig secondConfig() {
        return Main.createConfig()
                .setProjectName("Java-MightyLibrary (second engine)")
                .setDebugServerPort(0)
                .setPlayerDataFolder(EngineConfig.DEFAULT_PLAYER_DATA_FOLDER + "second-engine/");
    }

    // A second engine unless one runs
    private static void launchSecond() {
        if (second == null || second.isDone())
            second = MainLoop.launch(secondConfig());
    }

    @Override
    public void update() {
        super.update();

        if (context().getInputManager().inputPressed(ActionId.ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        if (context().getInputManager().getKeyboardManager().keyPressed(GLFW_KEY_L))
            launchSecond();

        showState();
    }

    // Written again only when it changes
    private void showState() {
        String text;
        if (second == null)
            text = "Second engine: not launched";
        else if (!second.isDone())
            text = "Second engine: running (close its window to stop it)";
        else
            text = "Second engine: stopped, exit status " + second.getNow(-1) + " (L launches it again)";

        if (!text.equals(shownState)) {
            shownState = text;
            state.setText(text);
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        help.display();
        state.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        help.unload();
        state.unload();
    }
}
