package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.Engine;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.Locale;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_L;

/**
 * A loading while the game runs: L generates six big textures on the workers (Java2D), adds them on the main thread
 * (converted to pixels by the resource workers, then sent to the GPU by strips with the share of each frame given to
 * the loading in game, EngineConfig.setInGameLoadingShare), L again removes them. The witness square turns with the
 * real time: a frozen frame shows as a jump, written with the longest frame since L.
 */
public final class LoadingZone {
    /** Loads the big textures, then removes them. */
    public static final int LOAD = GLFW_KEY_L;
    /** The textures loaded by L. */
    public static final int TEXTURE_COUNT = 6;
    private static final int TEXTURE_SIZE = 2048;
    private static final float CELL = 180;
    private static final float TOP = 110;
    private static final float WITNESS = 90;
    private static final float TURNS_PER_SECOND = 0.5f;
    // The times of the frames change each frame: written every few ticks, not to make the mesh of the text each frame
    private static final int REFRESH_TICKS = 20;

    private final Scene scene;
    private final DemoZoneArea area;
    private Text status;
    private Text frames;
    private RectangleRenderer witness;

    // Main thread: the pictures made by the workers, waiting for the next update (it has the view of the scene)
    private final BufferedImage[] arrived = new BufferedImage[TEXTURE_COUNT];
    private final TextureData[] textures = new TextureData[TEXTURE_COUNT];
    private final RectangleRenderer[] squares = new RectangleRenderer[TEXTURE_COUNT];
    private boolean loading;
    // Incremented by each L and by the unload: a picture of an older request, arriving late, is dropped
    private int request;

    private final long start = System.nanoTime();
    private long lastFrame;
    private double lastFrameMs;
    private double longestFrameMs;
    private int ticks;

    // rect = {left, top, width, height} in units of the world
    public LoadingZone(Scene scene, float[] rect) {
        this.scene = scene;
        area = new DemoZoneArea(rect);
    }

    private static String textureName(int index) {
        return "resources2DLoading" + index;
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Loading in game");
        status = area.text(DemoZoneArea.MARGIN, 56, 18);
        frames = area.text(DemoZoneArea.MARGIN + 3 * CELL + 20, TOP + WITNESS + 40, 18);

        witness = new RectangleRenderer("colorShape2D");
        witness.setColorMode(new Color4f(1f, 0.75f, 0.2f, 1f));
        witness.setSizePix(WITNESS, WITNESS);
        witness.setReferenceDirection(EDirection.None);
        witness.setPosition(new Vector2f(area.x() + DemoZoneArea.MARGIN + 3 * CELL + 30 + WITNESS / 2f,
                area.y() + TOP + 10 + WITNESS / 2f));
        showStatus();
        showFrames();
    }

    public void update() {
        if (scene.context().getKeyboardManager().keyPressed(LOAD)) {
            if (loading)
                free();
            else
                load();
        }
        addArrived();

        float seconds = (System.nanoTime() - start) / 1e9f;
        witness.setRotationZ((float) (seconds * TURNS_PER_SECOND * 2 * Math.PI));
        showStatus();
        if (++ticks % REFRESH_TICKS == 0)
            showFrames();
    }

    private void showStatus() {
        if (!loading) {
            status.setText("L loads six generated textures of " + TEXTURE_SIZE + " x " + TEXTURE_SIZE
                    + " while the scene runs: the square keeps turning");
        } else {
            status.setText("Generated on the workers: " + generatedCount() + " / " + TEXTURE_COUNT
                    + ", on the GPU: " + readyCount() + " / " + TEXTURE_COUNT + ". L removes them");
        }
    }

    private void showFrames() {
        frames.setText(String.format(Locale.ROOT, "Last frame %.1f ms\nLongest since L %.1f ms",
                lastFrameMs, longestFrameMs));
    }

    // The pictures are made on the workers, the data added on the main thread
    private void load() {
        loading = true;
        longestFrameMs = 0;
        int current = ++request;
        Engine engine = scene.engine();
        for (int i = 0; i < TEXTURE_COUNT; ++i) {
            int index = i;
            engine.workers().execute(() -> {
                BufferedImage image = Generate(index);
                engine.mainThread().execute(() -> {
                    if (current == request)
                        arrived[index] = image;
                });
            });
        }
    }

    // Filled by Java2D (fast), converted to pixels by the resource workers once added
    private static BufferedImage Generate(int index) {
        BufferedImage image = new BufferedImage(TEXTURE_SIZE, TEXTURE_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setPaint(new GradientPaint(0, 0, Color.getHSBColor(index / (float) TEXTURE_COUNT, 0.8f, 1f),
                TEXTURE_SIZE, TEXTURE_SIZE, Color.DARK_GRAY));
        graphics.fillRect(0, 0, TEXTURE_SIZE, TEXTURE_SIZE);
        graphics.dispose();
        return image;
    }

    // The renderers reference the textures, sent to the GPU over the next frames
    private void addArrived() {
        for (int i = 0; i < TEXTURE_COUNT; ++i) {
            if (arrived[i] != null) {
                add(i, arrived[i]);
                arrived[i] = null;
            }
        }
    }

    private void add(int index, BufferedImage image) {
        TextureData data = new TextureData(textureName(index), "generated");
        data.setBufferedImage(image);
        data.setPreloaded();
        scene.engine().resources().addPreLoadedResource(data);
        textures[index] = data;

        RectangleRenderer square = new RectangleRenderer("texture2D");
        square.setMainTextureChannel(textureName(index));
        square.setSizePix(CELL - 10, CELL - 10);
        square.setPosition(new Vector2f(area.x() + DemoZoneArea.MARGIN + (index % 3) * CELL,
                area.y() + TOP + (index / 3) * CELL));
        squares[index] = square;
    }

    private int generatedCount() {
        int count = 0;
        for (TextureData texture : textures) {
            if (texture != null)
                ++count;
        }
        return count;
    }

    /** The textures sent to the GPU, out of TEXTURE_COUNT. */
    public int readyCount() {
        int count = 0;
        for (TextureData texture : textures) {
            if (texture == null)
                continue;
            Texture element = scene.engine().glResources().getResource(Texture.class, texture.glElementName());
            if (element != null && element.isLoaded())
                ++count;
        }
        return count;
    }

    // The renderers first (they give back the textures), then the data; the pictures still made are dropped
    private void free() {
        ++request;
        loading = false;
        for (int i = 0; i < TEXTURE_COUNT; ++i) {
            arrived[i] = null;
            if (squares[i] != null) {
                squares[i].unload();
                squares[i] = null;
            }
            if (textures[i] != null) {
                scene.engine().resources().deleteResource(textures[i]);
                textures[i] = null;
            }
        }
    }

    public void display() {
        long now = System.nanoTime();
        if (lastFrame != 0) {
            lastFrameMs = (now - lastFrame) / 1e6;
            if (loading)
                longestFrameMs = Math.max(longestFrameMs, lastFrameMs);
        }
        lastFrame = now;

        area.display();
        for (RectangleRenderer square : squares) {
            if (square != null)
                square.display();
        }
        witness.display();
    }

    public void unload() {
        free();
        area.unload();
        if (witness != null) {
            witness.unload();
            witness = null;
        }
    }
}
