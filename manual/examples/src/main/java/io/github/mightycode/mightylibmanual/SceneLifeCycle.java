package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningBehaviour;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningOption;
import io.github.mightycode.mightylib.physics.tweenings.ETweeningType;
import io.github.mightycode.mightylib.physics.tweenings.type.FloatTweening;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.data.JSONFile;
import io.github.mightycode.mightylib.resources.texture.TextureData;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.MightyMath;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;
import org.json.JSONArray;
import org.json.JSONObject;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The example of the page about the life cycle of a scene: a small but complete scene whose methods are in the order
 * the engine calls them. It uses two kinds of resources: a JSON file declared in its batch
 * (assets/lifecycle/batchs/lifecycle.batch), released by the engine, and a texture computed by the code in init,
 * released by the scene in release.
 */
public class SceneLifeCycle extends Scene {
    /** The settings of the game: add {@code setStartScene(SceneLifeCycle::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig().setVirtualSize(960, 540).addPlugin(new LifeCyclePlugin());
    }

    // The files of the game in its jar (src/main/resources/assets/lifecycle/)
    private static final class LifeCyclePlugin implements IPlugin {
        @Override
        public String namespace() {
            return "lifecycle";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    /**
     * The name of the texture created by the scene. A name is unique by type in the whole game: a name owned by a
     * scene starts with the name of the scene.
     */
    public static final String GENERATED_TEXTURE = "sceneLifeCycleGenerated";
    private static final int GENERATED_TEXTURE_SIZE = 128;

    // Created in launch, released in unload: null while the scene loads, so release must not use them
    private Text title, message;
    private final List<RectangleRenderer> squares = new ArrayList<>();
    private FloatTweening turn;

    // The constructor runs in the code that asks for the scene, while the previous scene is still the current one:
    // it only keeps parameters, it never loads a resource nor creates a GL object

    // @start region=batches
    // The batches of the scene (batchs/<name>.batch in the sources of the game): before init, the engine adds a
    // reference to each resource they list and loads the missing ones while the loading scene is displayed. When the
    // scene is left, it removes these references: a resource that no other batch or owner references is unloaded.
    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{ "lifecycle" };
    }
    // @end

    // @start region=init
    // First step, while the batches start to load: their resources are not ready yet, and neither are the cameras
    // and the virtual scene. Declare here what the scene needs besides its batches, such as a resource made by the
    // code. Everything added here is released in release(), never in unload(): a scene left while it loads is
    // never launched nor unloaded, but always released.
    @Override
    public void init(String[] args) {
        // A texture computed by the code instead of read from a file
        BufferedImage image = new BufferedImage(GENERATED_TEXTURE_SIZE, GENERATED_TEXTURE_SIZE,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.setPaint(new GradientPaint(0, 0, new Color(80, 200, 255),
                GENERATED_TEXTURE_SIZE, GENERATED_TEXTURE_SIZE, new Color(160, 60, 200)));
        graphics.fillRect(0, 0, GENERATED_TEXTURE_SIZE, GENERATED_TEXTURE_SIZE);
        graphics.setColor(Color.WHITE);
        graphics.fillOval(GENERATED_TEXTURE_SIZE / 4, GENERATED_TEXTURE_SIZE / 4,
                GENERATED_TEXTURE_SIZE / 2, GENERATED_TEXTURE_SIZE / 2);
        graphics.dispose();

        // "generated": no file behind it, the engine never reads it again from the disk
        TextureData data = new TextureData(GENERATED_TEXTURE, "generated");
        data.setBufferedImage(image);
        data.setPreloaded();
        // Referenced "manually": it stays loaded until deleteResource in release()
        resources().addPreLoadedResource(data);
    }
    // @end

    // @start region=launch
    // Second step, once every resource of the batches and of init is loaded: the cameras and the virtual scene
    // exist, create here what the scene displays. The loading scene stays on screen until the GL objects created
    // here are sent to the GPU, so the first frame of the scene is complete. No need to call super.launch.
    @Override
    public void launch(String[] args) {
        // The JSON file of the batch configures the scene: change the file, not the code
        JSONObject config = resources().getResource(JSONFile.class, "sceneLifeCycle").getObject();

        JSONArray background = config.getJSONArray("backgroundColor");
        setClearColor(background.getFloat(0), background.getFloat(1), background.getFloat(2));
        JSONArray textColor = config.getJSONArray("textColor");
        Color4f color = new Color4f(textColor.getFloat(0), textColor.getFloat(1), textColor.getFloat(2), 1f);

        // Added with addDisplayable: drawn by super.display(), released by super.unload()
        title = new Text();
        title.setFontSize(48).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(480, 30)).setColor(color).setText(config.getString("title"));
        message = new Text();
        message.setFontSize(22).setReference(EDirection.Up).setAlignment(ETextAlignment.Center)
                .setPosition(new Vector2f(480, 100)).setColor(color).setText(config.getString("message"));
        addDisplayable(title);
        addDisplayable(message);

        // Kept by the scene: drawn in display(), released in unload(). The renderer holds a reference on the
        // generated texture until its own unload
        float size = config.getFloat("squareSize");
        JSONArray places = config.getJSONArray("squares");
        for (int i = 0; i < places.length(); ++i) {
            JSONObject place = places.getJSONObject(i);
            RectangleRenderer square = new RectangleRenderer(EngineResources.TEXTURE_2D);
            square.setMainTextureChannel(GENERATED_TEXTURE);
            square.setSizePix(size, size);
            square.setPosition(new Vector2f(place.getFloat("x"), place.getFloat("y")));
            squares.add(square);
        }

        // A value computed over time: a full turn, back and forth
        turn = new FloatTweening();
        turn.setTweeningOption(ETweeningOption.LoopReversed)
                .setTweeningValues(ETweeningType.Sinusoidal, ETweeningBehaviour.InOut)
                .initTwoValue(config.getFloat("turnSeconds"), 0f, MightyMath.PI_FLOAT * 2f);
    }
    // @end

    // @start region=update
    // At each tick (EngineConfig.setTps), once the scene is launched: the logic of the game (inputs, movements,
    // physics), never drawing. super.update() updates the objects added with addUpdatable. A scene change asked
    // here happens at the start of the next tick.
    @Override
    public void update() {
        super.update();

        turn.update();
        for (int i = 0; i < squares.size(); ++i)
            squares.get(i).setRotationZ(i % 2 == 0 ? turn.value() : -turn.value());
    }

    // At the end of each tick, after the update of the scene: for logic that must see the whole tick done. Call
    // super.postUpdate(): it post-updates the objects added with addUpdatable
    @Override
    public void postUpdate() {
        super.postUpdate();
    }
    // @end

    // @start region=display
    // At each frame (EngineConfig.setFps), apart from the ticks: drawing only. The scene draws on its virtual
    // scene, at the virtual size of the game, then setAndDisplayRealScene() scales it to the window.
    @Override
    public void display() {
        setVirtualScene();
        clear();

        // In this order: the last drawn is above
        for (RectangleRenderer square : squares)
            square.display();
        super.display();

        setAndDisplayRealScene();
    }
    // @end

    // @start region=unload
    // When the scene is left, only if launch() was called: release what launch() created. Each renderer frees its
    // GL objects and its references on the textures; a forgotten one is a leak. super.unload() releases the
    // virtual scene and the objects added with addUpdatable and addDisplayable. The resources of the batches are not
    // released here: the engine removes the references of the batches itself.
    @Override
    public void unload() {
        super.unload();

        for (RectangleRenderer square : squares)
            square.unload();
        squares.clear();
    }
    // @end

    // @start region=release
    // When the scene is left, after unload(), always, even when it was left while it loaded: release what init()
    // created. deleteResource removes the texture of init; its GL texture is freed when its last user lets it go
    // (the squares, already unloaded). No need to call super.release.
    @Override
    public void release() {
        resources().deleteResource(TextureData.class, GENERATED_TEXTURE);
    }
    // @end

    /** The squares drawn with the generated texture, for the test; empty before launch and after unload. */
    public List<RectangleRenderer> squares() {
        return Collections.unmodifiableList(squares);
    }
}
