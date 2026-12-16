package io.github.mightycode.mightylibdemo.scenes.devtools;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.graphics.utils.Screenshot;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.main.Window;
import io.github.mightycode.mightylib.main.WindowInfo;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.Camera2D;
import io.github.mightycode.mightylib.utils.Logger;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylibdemo.main.DemoPlugin;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4i;

import java.io.File;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_O;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_P;

/**
 * The zone "screenshot" of DevTools2D: Screenshot.request, P saves the whole window, O the region of the window under
 * the yellow frame (an object of the world: its place in the window is computed by the camera, clipped to the image)
 * at the scale 0.5, as PNG files in screenshots/ of the folder of the player. The pixels are read at the end of the
 * next display, then encoded by the workers: the state of each request (waiting, written, failed, refused) is written
 * in the zone with the path of its file.
 */
public final class ScreenshotZone {
    /** Saves the whole window. */
    public static final int WINDOW = GLFW_KEY_P;
    /** Saves the region of the yellow frame at half its size. */
    public static final int REGION = GLFW_KEY_O;
    private static final int SHOWN_REQUESTS = 6;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss-SSS");
    private static final Color4f FRAME_COLOR = new Color4f(0.95f, 0.85f, 0.3f, 1f);
    private static final float FRAME_LINE = 3f;
    private static final int SQUARES = 10;
    private static final Color4f[] SQUARE_COLORS = new Color4f[SQUARES];

    static {
        for (int i = 0; i < SQUARES; ++i)
            SQUARE_COLORS[i] = new Color4f(0.2f + 0.07f * i, 0.8f - 0.06f * i, 0.4f + (i % 3) * 0.2f, 1f);
    }

    private static final class Request {
        final String what;
        // Both null for a request refused before being asked: no file written
        final File file;
        final CompletableFuture<File> result;
        // Once done: the state does not change any more (the size of the file read once)
        private String finalState;

        Request(String what, File file, CompletableFuture<File> result) {
            this.what = what;
            this.file = file;
            this.result = result;
            if (result == null)
                finalState = "refused: frame off screen";
        }

        String state() {
            if (finalState != null)
                return finalState;
            if (!result.isDone())
                return "waiting";
            finalState = result.isCompletedExceptionally()
                    ? "failed: " + result.handle((written, error) -> error.getMessage()).join()
                    : "written, " + file.length() + " bytes";
            return finalState;
        }
    }

    private final Scene scene;
    private final DemoZoneArea area;
    // The yellow frame in the world: {left, top, width, height}
    private final float[] frame;

    private final List<Request> requests = new ArrayList<>();
    // True when a request is added: the states are written again, then while one of them is waiting
    private boolean statesChanged = true;
    // Given to the renderer at each frame, without allocation
    private final Vector2f place = new Vector2f();
    private RectangleRenderer rectangle;
    private Text states;

    /** Built in the init of the scene; rect = {left, top, width, height} in units of the world. */
    public ScreenshotZone(Scene scene, float[] rect) {
        this.scene = scene;
        this.area = new DemoZoneArea(rect);
        this.frame = new float[]{area.x() + area.width() * 0.2f, area.y() + area.height() * 0.5f,
                area.width() * 0.6f, area.height() * 0.4f};
    }

    /** Creates the background, the renderer of the squares and the frame, and the text: launch of the scene. */
    public void launch() {
        area.launch();
        rectangle = new RectangleRenderer("colorShape2D");
        states = area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 16);
        showStates();
    }

    /** P and O ask a screenshot; the states of the requests are written again when one changes. */
    public void update() {
        KeyboardManager keyboard = scene.context().getKeyboardManager();
        Window window = scene.context().getWindow();
        if (keyboard.keyPressed(WINDOW))
            request("window", null, 1f, window);
        if (keyboard.keyPressed(REGION)) {
            int[] region = frameRegion(window.getInfo());
            if (region == null) {
                Logger.Warn(DemoPlugin.CATEGORY, "The yellow frame is off the screen: no screenshot of its region");
                keep(new Request("region x0.5", null, null));
            } else {
                request("region x0.5", region, 0.5f, window);
            }
        }

        showStates();
    }

    // The region of the window under the frame: its four corners placed by the camera of the scene
    private int[] frameRegion(WindowInfo info) {
        Camera2D camera = scene.camera2D();
        Vector2f corner = new Vector2f();
        float left = Float.POSITIVE_INFINITY;
        float top = Float.POSITIVE_INFINITY;
        float right = Float.NEGATIVE_INFINITY;
        float bottom = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 4; ++i) {
            camera.worldToScreen(frame[0] + (i % 2) * frame[2], frame[1] + (i / 2) * frame[3], corner);
            left = Math.min(left, corner.x);
            right = Math.max(right, corner.x);
            top = Math.min(top, corner.y);
            bottom = Math.max(bottom, corner.y);
        }

        return WindowRegion(left, top, right, bottom, info.getImageRect(new Vector4i()), info.getVirtualSizeRef());
    }

    // The region of the window under a rectangle of the virtual scene (virtual pixels, top left origin, left <= right,
    // top <= bottom): {x, y, width, height} in pixels of the window (top left origin, what Screenshot.request takes),
    // clipped to the image of the scene (WindowInfo.getImageRect: x, y, width, height); null when nothing of it is on
    // the image

    static int[] WindowRegion(float left, float top, float right, float bottom, Vector4i image, Vector2i virtual) {
        float scaleX = image.z / (float) virtual.x;
        float scaleY = image.w / (float) virtual.y;
        int x0 = Math.round(Math.max(image.x, image.x + left * scaleX));
        int y0 = Math.round(Math.max(image.y, image.y + top * scaleY));
        int x1 = Math.round(Math.min(image.x + image.z, image.x + right * scaleX));
        int y1 = Math.round(Math.min(image.y + image.w, image.y + bottom * scaleY));
        if (x1 <= x0 || y1 <= y0)
            return null;

        return new int[]{x0, y0, x1 - x0, y1 - y0};
    }

    private File file(String what) {
        String date = LocalDateTime.now(ZoneId.systemDefault()).format(DATE);
        return scene.engine().playerData().resolve("screenshots/scene_" + date + "_" + what + ".png").toFile();
    }

    private void request(String what, int[] region, float scale, Window window) {
        File file = file(region == null ? "window" : "region");
        keep(new Request(what, file, Screenshot.request(file, region, scale, window)));
    }

    private void keep(Request request) {
        statesChanged = true;
        requests.add(request);
        while (requests.size() > SHOWN_REQUESTS)
            requests.remove(0);
    }

    // The text is written again when a request is added, and while one of them is waiting
    private void showStates() {
        boolean waiting = false;
        for (Request request : requests)
            waiting |= request.finalState == null;
        if (!statesChanged && !waiting)
            return;
        statesChanged = false;

        StringBuilder text = new StringBuilder(requests.isEmpty() ? "No screenshot asked yet" : "");
        for (Request request : requests) {
            if (text.length() > 0)
                text.append('\n');
            text.append(request.what).append(": ").append(request.state());
            if (request.file != null)
                text.append("\n    ").append(request.file.getPath());
        }
        states.setText(text.toString());
    }

    /** Draws the zone, a row of colored squares to capture and the yellow frame, in the world. */
    public void display() {
        area.display();

        float gap = 10f;
        float size = (area.width() - 2 * DemoZoneArea.MARGIN) / SQUARES - gap;
        for (int i = 0; i < SQUARES; ++i) {
            rectangle.setColorMode(SQUARE_COLORS[i]);
            rectangle.setPosition(place.set(area.x() + DemoZoneArea.MARGIN + i * (size + gap), frame[1] + frame[3] * 0.3f));
            rectangle.setSizePix(size, frame[3] * 0.4f);
            rectangle.display();
        }

        // The frame of the region of O: four thin bars
        float x = frame[0];
        float y = frame[1];
        float width = frame[2];
        float height = frame[3];
        bar(x, y, width, FRAME_LINE);
        bar(x, y + height - FRAME_LINE, width, FRAME_LINE);
        bar(x, y, FRAME_LINE, height);
        bar(x + width - FRAME_LINE, y, FRAME_LINE, height);
    }

    private void bar(float x, float y, float width, float height) {
        rectangle.setColorMode(FRAME_COLOR);
        rectangle.setPosition(place.set(x, y));
        rectangle.setSizePix(width, height);
        rectangle.display();
    }

    /** Frees what the launch created. */
    public void unload() {
        rectangle.unload();
        area.unload();
    }
}
