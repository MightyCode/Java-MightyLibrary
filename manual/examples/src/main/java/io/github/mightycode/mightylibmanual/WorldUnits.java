package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import org.joml.Vector2f;

/**
 * The example of the page about the units of the world: under 16 pixels per unit, an emblem of 32 pixels and the same
 * emblem drawn at 64 pixels with 32 pixels per unit (assets/units/textures/textures.json) are both 2 units wide, and a
 * text of 16 pixels of font is one line of about one unit.
 */
public class WorldUnits extends Scene {
    // @start region=config
    /** The settings of the game: add {@code setStartScene(WorldUnits::new)} in your main class. */
    public static EngineConfig config() {
        // A unit of the world is a tile of 16 pixels
        return new EngineConfig().setPixelsPerUnit(16).addPlugin(new UnitsPlugin());
    }
    // @end

    // The files of the game in its jar (src/main/resources/assets/units/)
    private static final class UnitsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "units";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath();
        }
    }

    private RectangleRenderer emblem, emblemHD;
    private Text title;

    @Override
    public void launch(String[] args) {
        setClearColor(0.18f, 0.2f, 0.24f);

        // @start region=images
        // 32 pixels, no pixelsPerUnit in textures.json: those of the camera, 32 / 16 = 2 units
        emblem = new RectangleRenderer(EngineResources.TEXTURE_2D);
        emblem.setMainTextureChannel("emblem");
        emblem.setSizeToTexture();
        emblem.setPosition(new Vector2f(2, 2));

        // 64 pixels, "pixelsPerUnit": 32 in textures.json: 64 / 32 = 2 units, the same size, twice finer
        emblemHD = new RectangleRenderer(EngineResources.TEXTURE_2D);
        emblemHD.setMainTextureChannel("emblemHD");
        emblemHD.setSizeToTexture();
        emblemHD.setPosition(new Vector2f(5, 2));
        // @end

        // @start region=text
        // 16 pixels of font, divided by the 16 pixels per unit of the camera: about one unit per line
        title = new Text();
        title.setFontSize(16).setReference(EDirection.LeftUp).setColor(new Color4f(1f, 1f, 1f, 1f))
                .setPosition(new Vector2f(2, 5)).setText("Same size, twice finer");
        // @end

        addDisplayable(emblem);
        addDisplayable(emblemHD);
        addDisplayable(title);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        super.display();
        setAndDisplayRealScene();
    }

    /** The emblem of 32 pixels, for the test. */
    public RectangleRenderer emblem() {
        return emblem;
    }

    /** The emblem of 64 pixels at 32 pixels per unit, for the test. */
    public RectangleRenderer emblemHD() {
        return emblemHD;
    }

    /** The text of 16 pixels of font, for the test. */
    public Text title() {
        return title;
    }
}
