package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Screenshot;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;
import org.joml.Vector2i;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.*;

/**
 * Screenshot.request: P saves the whole window, O the region of the yellow frame (the center quarter, fixed on the screen) at the scale
 * 0.5, as PNG files in screenshots/ of the folder of the player. The pixels are read at the end of the next display,
 * then encoded by the workers: the state of each future (waiting, written, failed) is shown with the path of its file.
 * Nothing is written without a key.
 * Check: python tools/scenario.py "scene ScreenshotScene2D" wait-loaded "input key P" "input key O" "wait 30"
 */
public class ScreenshotScene2D extends Scene {
    private static final int SHOWN_REQUESTS = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");

    private static final class Request {
        final String what;
        final File file;
        final CompletableFuture<File> result;
        // Once done: the state does not change any more (the size of the file read once)
        private String finalState;

        Request(String what, File file, CompletableFuture<File> result) {
            this.what = what;
            this.file = file;
            this.result = result;
        }

        String state() {
            if (!result.isDone())
                return "waiting";
            if (finalState == null) {
                finalState = result.isCompletedExceptionally()
                        ? "failed: " + result.handle((written, error) -> error.getMessage()).join()
                        : "written, " + file.length() + " bytes";
            }
            return finalState;
        }
    }

    private final List<Request> requests = new ArrayList<>();
    private String shownStates = "";

    private RectangleRenderer rectangle;
    // The frame of the region: fixed on the screen, as the region of the window
    private RectangleRenderer frameRenderer;
    private Text help;
    private Text states;

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("P saves the whole window",
                        "O saves the region of the yellow frame at half its size");

        DemoCamera.free(this);
        setClearColor(0.12f, 0.14f, 0.2f);
        Camera2D hud = screenCamera2D();

        rectangle = new RectangleRenderer("colorShape2D");
        frameRenderer = new RectangleRenderer("colorShape2D");
        frameRenderer.setReferenceCamera(hud);
        help = text(new Vector2f(30, 20), 24, hud).setText(
                "P : screenshot of the window    O : the yellow frame at the scale 0.5    ESCAPE : menu\n"
                        + "Saved in screenshots/ of the folder of the player");
        states = text(new Vector2f(30, 90), 20, hud);
        showStates();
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

    // The center quarter of the window, in its pixels (top left origin)
    private int[] region() {
        Vector2i size = context().getWindow().getInfo().getSizeRef();
        return new int[]{size.x / 4, size.y / 4, size.x / 2, size.y / 2};
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }

        Window window = context().getWindow();
        if (keyboard.keyPressed(GLFW_KEY_P))
            request("window", null, 1f, window);
        if (keyboard.keyPressed(GLFW_KEY_O))
            request("region x0.5", region(), 0.5f, window);

        showStates();
    }

    private void request(String what, int[] region, float scale, Window window) {
        String date = LocalDateTime.now(ZoneId.systemDefault()).format(DATE);
        File file = engine().playerData().resolve("screenshots/scene_" + date + "_"
                + (region == null ? "window" : "region") + ".png").toFile();
        requests.add(new Request(what, file, Screenshot.request(file, region, scale, window)));
        while (requests.size() > SHOWN_REQUESTS)
            requests.remove(0);
    }

    // The text changes only when a state does
    private void showStates() {
        StringBuilder text = new StringBuilder(requests.isEmpty() ? "No screenshot asked yet" : "");
        for (Request request : requests) {
            if (text.length() > 0)
                text.append('\n');
            text.append(request.what).append(" : ").append(request.state()).append("\n    ")
                    .append(request.file.getPath());
        }
        if (!text.toString().equals(shownStates)) {
            shownStates = text.toString();
            states.setText(shownStates);
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        // Something to capture: a row of colored squares across the screen
        Vector2i size = context().getWindow().getInfo().getVirtualSizeRef();
        for (int i = 0; i < 12; ++i) {
            rectangle.setColorMode(new Color4f(0.2f + 0.06f * i, 0.8f - 0.05f * i, 0.4f + (i % 3) * 0.2f, 1f));
            rectangle.setPosition(new Vector2f(60 + i * (size.x - 120) / 12f, size.y * 0.62f));
            rectangle.setSizePix((size.x - 120) / 12f - 10, 90);
            rectangle.display();
        }

        // The frame of the region of O, in virtual units: four thin bars
        float x = size.x / 4f, y = size.y / 4f, width = size.x / 2f, height = size.y / 2f, line = 3f;
        Color4f frame = new Color4f(0.95f, 0.85f, 0.3f, 1f);
        bar(x, y, width, line, frame);
        bar(x, y + height - line, width, line, frame);
        bar(x, y, line, height, frame);
        bar(x + width - line, y, line, height, frame);

        help.display();
        states.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    private void bar(float x, float y, float width, float height, Color4f color) {
        frameRenderer.setColorMode(color);
        frameRenderer.setPosition(new Vector2f(x, y));
        frameRenderer.setSizePix(width, height);
        frameRenderer.display();
    }

    @Override
    public void unload() {
        super.unload();

        rectangle.unload();
        frameRenderer.unload();
        help.unload();
        states.unload();
    }
}
