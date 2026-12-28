package io.github.mightycode.mightylibdemo.scenes.windows;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.MainLoop;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import io.github.mightycode.mightylibdemo.main.Main;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_E;

/**
 * Two engines with windows on one thread: a second engine of the demo (MainLoop.launch) in its own window, on the
 * menu, whose arrows play a sound. Each window gets its own keys and mouse, both engines play their sounds at once,
 * closing the second window stops the second engine only; it runs on after the scene. Each engine has its own log:
 * its thresholds, its problems, and its lines named "--[name] ..." in the terminal while both run.
 */
public final class EnginesZone {
    /** The key of the zone (GLFW_KEY_..., a position), for the help of the scene. */
    public static final int LAUNCH = GLFW_KEY_E;

    // The exit status of the second engine, null before the first launch. Kept across the visits of the scene: one
    // second engine at a time, its folder of the player is its own. Read and written on the GLFW thread only, where
    // every engine with windows runs
    private static CompletableFuture<Integer> second;

    private final DemoZoneArea area;
    private Text state;
    private String shownState;

    // rect = {left, top, width, height} in units of the world
    public EnginesZone(float[] rect) {
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Two engines on one thread");
        state = area.text(DemoZoneArea.MARGIN, 70, 22);
        showState();
    }

    // The demo once more: another title, no debug server, a folder of the player of its own
    private static EngineConfig secondConfig() {
        EngineConfig config = Main.createConfig();
        // Inside the folder of the first one, wherever it is
        String folder = Path.of(config.getPlayerDataFolder(), "second-engine").toString();
        return config.setProjectName("Java-MightyLibrary (second engine)")
                .setDebugServerPort(0)
                .setPlayerDataFolder(folder);
    }

    public void update(KeyboardManager keyboard) {
        // A second engine unless one runs
        if (keyboard.keyPressed(LAUNCH))
            launchSecond();

        showState();
    }

    // Static as the engine it keeps, which outlives the zone
    private static void launchSecond() {
        if (second == null || second.isDone())
            second = MainLoop.launch(secondConfig());
    }

    // Written again only when it changes
    private void showState() {
        String text;
        if (second == null)
            text = "Second engine: not launched";
        else if (!second.isDone())
            text = "Second engine: running in its own window (closing it stops this engine only)";
        else
            text = "Second engine: stopped, exit status " + second.getNow(-1);

        if (!text.equals(shownState)) {
            shownState = text;
            state.setText(text);
        }
    }

    public void display() {
        area.display();
    }

    public void unload() {
        area.unload();
    }
}
