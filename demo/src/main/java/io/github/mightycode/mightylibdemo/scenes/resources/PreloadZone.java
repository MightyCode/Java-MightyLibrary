package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.Resources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.SceneManagerInterface;
import io.github.mightycode.mightylibdemo.main.ActionId;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.json.JSONObject;

import java.util.function.Supplier;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * The preload of the next scene: P loads the batches of a scene in advance while this one runs
 * (SceneManagerInterface.preloadScene), P again cancels it; Enter then sets that scene, whose loading screen is
 * short. Another scene set ends the preload.
 */
public final class PreloadZone {
    /** Preloads the next scene, then cancels the preload. */
    public static final int PRELOAD = GLFW_KEY_P;
    private static final int REFRESH_TICKS = 20;

    /** A scene to preload, only built, and the batches it loads. */
    public static final class Next {
        final Scene scene;
        final String[] batches;

        public Next(Scene scene, String... batches) {
            this.scene = scene;
            this.batches = batches.clone();
        }
    }

    private final Scene scene;
    private final DemoZoneArea area;
    private final String name;
    private final Supplier<Next> factory;
    private SceneManagerInterface manager;
    private Text status;
    private Next next;
    private boolean enterWithoutPreload;
    private int ticks;

    // rect = {left, top, width, height} in units of the world; name: the one of the scene the factory builds
    public PreloadZone(Scene scene, float[] rect, String name, Supplier<Next> factory) {
        this.scene = scene;
        area = new DemoZoneArea(rect);
        this.name = name;
        this.factory = factory;
    }

    public void launch(SceneManagerInterface sceneManager) {
        manager = sceneManager;
        next = null;
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Preload of the next scene");
        status = area.text(DemoZoneArea.MARGIN, 56, 18);
        showStatus();
    }

    public void update() {
        if (scene.context().getKeyboardManager().keyPressed(PRELOAD)) {
            if (next == null) {
                next = factory.get();
                manager.preloadScene(next.scene, new String[]{});
            } else {
                manager.cancelPreload();
                next = null;
            }
            enterWithoutPreload = false;
            showStatus();
        }

        if (scene.context().getInputManager().inputPressed(ActionId.ENTER)) {
            if (next != null) {
                manager.setNewScene(next.scene, new String[]{});
                return;
            }
            enterWithoutPreload = true;
            showStatus();
        }

        if (++ticks % REFRESH_TICKS == 0)
            showStatus();
    }

    private void showStatus() {
        if (next != null) {
            status.setText(describePreload(scene.engine().resources())
                    + "\nEnter switches to " + name + ", P cancels the preload");
        } else if (enterWithoutPreload) {
            status.setText("Enter only switches to a preloaded scene: P first");
        } else {
            status.setText("P preloads " + name + " while this scene runs, then Enter switches to it");
        }
    }

    // Loaded data / data of the batches of the next scene
    private String describePreload(Resources resources) {
        int loaded = 0;
        int total = 0;
        long cpu = 0;
        long gpu = 0;
        for (String batch : next.batches) {
            JSONObject preview = resources.describeBatch(batch);
            if (preview.has("error"))
                continue;

            loaded += preview.getInt("loaded");
            total += preview.getInt("withDependencies");
            cpu += preview.getLong("cpuBytes");
            gpu += preview.getLong("gpuBytes");
        }

        return name + " preloaded: " + loaded + " / " + total + " data, " + (cpu >> 10) + " KiB CPU, "
                + (gpu >> 10) + " KiB GPU";
    }

    public void display() {
        area.display();
    }

    // The preload is not cancelled here: the scene set next ends it, unless it is the preloaded one
    public void unload() {
        area.unload();
        next = null;
    }
}
