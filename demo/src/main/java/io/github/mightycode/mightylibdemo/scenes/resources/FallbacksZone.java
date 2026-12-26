package io.github.mightycode.mightylibdemo.scenes.resources;

import io.github.mightycode.mightylib.graphics.renderer._2D.Animation2DRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.shader.ShaderData;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.animation.AnimationSetData;
import io.github.mightycode.mightylib.resources.animation.Animator;
import io.github.mightycode.mightylib.resources.texture.Texture;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scheduling.ScheduledAction;
import io.github.mightycode.mightylib.sounds.SoundSettings;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoZoneArea;
import org.joml.Vector2f;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_B;

/**
 * Resources that can't be used, replaced by their fallbacks instead of crashing (debug mode, not strict), created
 * on B and removed on B again or with the scene: without B the scene makes no resource fail. Top row: an unknown
 * texture (checkerboard), a texture whose file is missing, a shader whose files are missing (plain magenta), an
 * unknown animation; below: an unknown layered picture (blue stripes, the fallback of LayeredTextureData), a shader
 * whose GLSL does not compile and one whose #include is missing (magenta instead of green, one log line each), then a
 * text with an unknown font (boxes). The last square is not a failure: its texture takes two seconds to come, nothing
 * is drawn meanwhile. B also plays an unknown sound (strident beep).
 */
public final class FallbacksZone {
    /** Creates the broken resources, then removes them. */
    public static final int CREATE = GLFW_KEY_B;
    private static final String BROKEN_TEXTURE = "brokenTexture";
    private static final String BROKEN_SHADER = "brokenShader";
    private static final String NOT_COMPILING_SHADER = "notCompilingShader";
    private static final String MISSING_INCLUDE_SHADER = "missingIncludeShader";
    private static final String LATE_TEXTURE = "lateTexture";
    private static final int LATE_TEXTURE_SIZE = 64;
    private static final double LATE_SECONDS = 2;
    private static final SoundSettings UNKNOWN_SOUND = new SoundSettings("missingSound").node("noise");

    private static final float SIZE = 200;
    private static final float STEP = 240;
    private static final float TOP = 120;

    private final Scene scene;
    private final DemoZoneArea area;
    private Text status;

    // The data created on B (removed on B again), empty while the fallbacks are hidden
    private final List<DataType> created = new ArrayList<>();
    private final List<RectangleRenderer> squares = new ArrayList<>();
    private final List<Text> labels = new ArrayList<>();
    private Animation2DRenderer unknownAnimation;
    private Text unknownFont;
    // Gives its data to the late texture; null while the fallbacks are hidden
    private ScheduledAction lateArrival;

    // rect = {left, top, width, height} in units of the world
    public FallbacksZone(Scene scene, float[] rect) {
        this.scene = scene;
        area = new DemoZoneArea(rect);
    }

    public void launch() {
        area.launch();
        area.text(DemoZoneArea.MARGIN, DemoZoneArea.MARGIN, 26).setText("Fallbacks");
        status = area.text(DemoZoneArea.MARGIN, 56, 18);
        showStatus();
    }

    private void showStatus() {
        if (created.isEmpty()) {
            status.setText("B creates resources that can't be used: unknown or missing texture, shader, "
                    + "animation, layered picture, font and sound, each replaced by its fallback;\n"
                    + "beside them, a texture still loading: nothing is drawn until it is there");
        } else if (squares.isEmpty()) {
            status.setText("Reading the broken resources...");
        } else {
            status.setText("Each one is drawn with its fallback, the late texture appears once loaded; B removes them");
        }
    }

    public void update() {
        if (scene.context().getKeyboardManager().keyPressed(CREATE)) {
            if (created.isEmpty())
                show();
            else
                hide();
            showStatus();
        }

        // The renderers wait for the data read on the workers: their shaders choose the camera when created
        if (!created.isEmpty() && squares.isEmpty() && createdDataDone()) {
            createRenderers();
            showStatus();
        }

        if (unknownAnimation != null)
            unknownAnimation.update();
    }

    // The data read by their loaders: they fail (missing files, missing include) or their GL element does (GLSL)
    private void show() {
        String folder = scene.engine().shaders().folder();
        String vertex = folder + "2D/essential/colorShape2DV.glsl";
        add(TextureData.class, new TextureData(BROKEN_TEXTURE, "textures/missing/brokenTexture.png"));
        add(ShaderData.class, new ShaderData(BROKEN_SHADER, true,
                "shaders/missing/brokenV.glsl", "shaders/missing/brokenF.glsl"));
        add(ShaderData.class, new ShaderData(NOT_COMPILING_SHADER, true,
                vertex, folder + "fallbackDemo/notCompilingF.glsl"));
        add(ShaderData.class, new ShaderData(MISSING_INCLUDE_SHADER, true,
                vertex, folder + "fallbackDemo/missingIncludeF.glsl"));

        scene.engine().sound().play(UNKNOWN_SOUND);
    }

    private void add(Class<? extends DataType> type, DataType data) {
        scene.engine().resources().addResourceAndSetUp(type, data);
        created.add(data);
    }

    private boolean createdDataDone() {
        for (DataType data : created) {
            if (!data.isLoaded() && !data.hasFailed())
                return false;
        }
        return true;
    }

    private void createRenderers() {
        square("texture2D", "missingTexture", 0, 0, "Unknown texture");
        square("texture2D", BROKEN_TEXTURE, 1, 0, "Missing file");
        square(BROKEN_SHADER, "error", 2, 0, "Missing shader");

        Animator animator = new Animator(
                scene.engine().resources().getResource(AnimationSetData.class, "missingAnimation"));
        unknownAnimation = new Animation2DRenderer("texture2D");
        unknownAnimation.init(animator);
        unknownAnimation.setScale(new Vector2f(12));
        unknownAnimation.setPosition(new Vector2f(area.x() + x(3), area.y() + y(0)));
        label(3, 0, "Unknown animation");

        RectangleRenderer layers = place(new RectangleRenderer("texture2D"), 0, 1, "Unknown layers: stripes");
        layers.setMainTextureChannel(LayersZone.LayeredTexture(scene.engine().resources(),
                scene.engine().glResources(), "missingLayers"));
        colorSquare(NOT_COMPILING_SHADER, 1, "GLSL not compiling");
        colorSquare(MISSING_INCLUDE_SHADER, 2, "Missing #include");

        createLateTexture();

        // White: the glyphs are the fallback checkerboard multiplied by the color of the text
        unknownFont = new Text();
        unknownFont.setFont("missingFont")
                .setFontSize(40)
                .setReference(EDirection.LeftUp)
                .setColor(new Color4f(1, 1, 1, 1))
                .setPosition(new Vector2f(area.x() + DemoZoneArea.MARGIN, area.y() + y(2)))
                .setText("Unknown font: boxes");
    }

    // Its renderer asks for the texture at once, its data is added to the resources two seconds later: a long loading
    private void createLateTexture() {
        BufferedImage image = new BufferedImage(LATE_TEXTURE_SIZE, LATE_TEXTURE_SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setPaint(new GradientPaint(0, 0, Color.CYAN, LATE_TEXTURE_SIZE, LATE_TEXTURE_SIZE, Color.BLUE));
        graphics.fillRect(0, 0, LATE_TEXTURE_SIZE, LATE_TEXTURE_SIZE);
        graphics.dispose();

        TextureData data = new TextureData(LATE_TEXTURE, "generated");
        data.setBufferedImage(image);
        data.setPreloaded();
        place(new RectangleRenderer("texture2D"), 3, 1, "Still loading: nothing, then drawn")
                .setMainTextureChannel((Texture) scene.engine().glResources().acquire(data, true));
        lateArrival = scene.scheduler().after(LATE_SECONDS, () -> {
            scene.engine().resources().addPreLoadedResource(data);
            created.add(data);
        });
    }

    private static float x(int column) {
        return DemoZoneArea.MARGIN + column * STEP;
    }

    private static float y(int row) {
        return TOP + row * (SIZE + 60);
    }

    private void square(String shader, String texture, int column, int row, String label) {
        place(new RectangleRenderer(shader), column, row, label).setMainTextureChannel(texture);
    }

    // Green if the shader worked, magenta (fallback) as it fails
    private void colorSquare(String shader, int column, String label) {
        place(new RectangleRenderer(shader), column, 1, label).setColorMode(new Color4f(0, 1, 0, 1));
    }

    private RectangleRenderer place(RectangleRenderer renderer, int column, int row, String label) {
        renderer.setSizePix(SIZE, SIZE);
        renderer.setPosition(new Vector2f(area.x() + x(column), area.y() + y(row)));
        squares.add(renderer);
        label(column, row, label);
        return renderer;
    }

    private void label(int column, int row, String content) {
        Text text = new Text();
        text.setFontSize(18)
                .setReference(EDirection.LeftUp)
                .setColor(new Color4f(0.95f, 0.95f, 0.95f, 1f))
                .setPosition(new Vector2f(area.x() + x(column), area.y() + y(row) + SIZE + 8))
                .setText(content);
        labels.add(text);
    }

    // The renderers first (they give back the elements of the data), then the data
    private void hide() {
        for (RectangleRenderer square : squares)
            square.unload();
        squares.clear();
        for (Text label : labels)
            label.unload();
        labels.clear();
        if (unknownAnimation != null) {
            unknownAnimation.unload();
            unknownAnimation = null;
            unknownFont.unload();
            unknownFont = null;
        }

        if (lateArrival != null) {
            lateArrival.cancel();
            lateArrival = null;
        }
        for (DataType data : created)
            scene.engine().resources().deleteResource(data);
        created.clear();
    }

    public void display() {
        area.display();
        for (RectangleRenderer square : squares)
            square.display();
        for (Text label : labels)
            label.display();
        if (unknownAnimation != null) {
            unknownAnimation.display();
            unknownFont.display();
        }
    }

    public void unload() {
        hide();
        area.unload();
    }
}
