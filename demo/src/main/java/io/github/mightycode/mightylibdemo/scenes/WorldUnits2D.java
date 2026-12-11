package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.game.LayersTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer.Renderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.svg.SVGRenderer;
import io.github.mightycode.mightylib.graphics.text.ETextAlignment;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.ColorList;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;

/**
 * Units of the world: under a camera of 16 pixels per unit, side by side, an emblem of 32 pixels (the camera decides:
 * 2 units), the same emblem drawn at 64 pixels with 32 pixels per unit in textures.json (2 units too, finer), a text
 * of 16 pixels of font, an SVG file of 64 pixels (4 units) and a map of tiles of 16 pixels (1 unit each). Each one has
 * a label of 8 pixels under it. Z Q S D, right drag and wheel move the camera; ESC goes back to the menu.
 */
public class WorldUnits2D extends Scene {
    static final float PIXELS_PER_UNIT = 16;
    private static final int MAP_WIDTH = 4, MAP_HEIGHT = 2;

    private final List<Renderer> world = new ArrayList<>();
    private TileMap map;
    private LayersTileMapRenderer mapRenderer;
    private Text help;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"worldunits", "map-assets", "svg"};
    }

    @Override
    public void launch(String[] args) {
        setClearColor(0.18f, 0.2f, 0.24f);
        camera2D().setPixelsPerUnit(PIXELS_PER_UNIT);
        DemoCamera.free(this);

        world.add(sprite("worldUnitsLow", 2, 6));
        world.add(sprite("worldUnitsHigh", 7, 6));

        Text text = new Text();
        text.setFontSize(16).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setColor(ColorList.White()).setPosition(new Vector2f(12, 6.5f)).setText("Text");
        world.add(text);

        SVGRenderer svg = new SVGRenderer("coin");
        svg.setSizeToDocument();
        svg.setPosition(new Vector3f(17, 5, 0));
        world.add(svg);

        map = new TileMap(DataType.TYPE_SET_UP.IMMEDIATELY_IN_CURRENT_CONTEXT, "worldUnitsMap", "none");
        map.addTileset(engine().resources().getResource(TileSet.class, "waveCollapseTest"), 0);
        TileLayer layer = new TileLayer(new Vector2i(MAP_WIDTH, MAP_HEIGHT));
        for (int y = 0; y < MAP_HEIGHT; ++y) {
            for (int x = 0; x < MAP_WIDTH; ++x)
                layer.setTileType(x, y, (x + y) % 2 == 0 ? 0 : 5);
        }
        map.setInformation(new Vector2i(MAP_WIDTH, MAP_HEIGHT), new TileLayer[]{layer}, null, null);
        map.setPreloaded();
        engine().resources().addPreLoadedResource(map);
        mapRenderer = new LayersTileMapRenderer("texture2D", false);
        mapRenderer.setTileMap(map);
        for (String category : mapRenderer.getCategories())
            mapRenderer.getTileMapRenderer(category).setPosition(new Vector3f(23, 6, 0));

        world.add(label("32 px", 2, 8.5f));
        world.add(label("64 px, PPU 32", 7, 8.5f));
        world.add(label("font 16 px", 12, 8.5f));
        world.add(label("SVG 64 px", 17, 9.5f));
        world.add(label("tiles 16 px", 23, 8.5f));

        help = new Text();
        help.setReferenceCamera(screenCamera2D());
        help.setFontSize(20).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setColor(ColorList.White()).setPosition(new Vector2f(20, 20))
                .setText("Units of the world: camera of 16 pixels per unit (one image pixel = one screen pixel at zoom 1)\n"
                        + "ZQSD, right drag, wheel: camera   ESC: menu");
    }

    // A texture sized to its image pixels: divided by its pixels per unit, else by those of the camera
    private static RectangleRenderer sprite(String texture, float x, float y) {
        RectangleRenderer sprite = new RectangleRenderer("texture2D");
        sprite.setMainTextureChannel(texture);
        sprite.setSizeToTexture();
        sprite.setPosition(new Vector2f(x, y));
        return sprite;
    }

    private static Text label(String content, float x, float y) {
        Text text = new Text();
        text.setFontSize(8).setReference(EDirection.LeftUp).setAlignment(ETextAlignment.Left)
                .setColor(ColorList.LightGrey()).setPosition(new Vector2f(x, y)).setText(content);
        return text;
    }

    @Override
    public void update() {
        super.update();
        mapRenderer.update();

        if (context().getKeyboardManager().keyPressed(GLFW_KEY_ESCAPE))
            sceneManager().setNewScene(new MenuScene(), new String[]{});
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        mapRenderer.display();
        world.forEach(Renderer::display);
        help.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        world.forEach(Renderer::unload);
        mapRenderer.unload();
        help.unload();
        engine().resources().deleteResource(map);
    }
}
