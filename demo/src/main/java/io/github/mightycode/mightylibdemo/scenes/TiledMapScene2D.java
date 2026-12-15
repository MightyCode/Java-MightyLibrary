package io.github.mightycode.mightylibdemo.scenes;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.graphics.text.Text;
import io.github.mightycode.mightylib.inputs.KeyboardManager;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.EMapObjectShape;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSet;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import io.github.mightycode.mightylib.utils.math.geometry.EDirection;
import io.github.mightycode.mightylibdemo.main.DemoCamera;
import io.github.mightycode.mightylibdemo.main.DemoHelp;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_G;
import static org.lwjgl.glfw.GLFW.GLFW_KEY_R;

/**
 * A map made with Tiled (resources/tiled: map, tile set, crate template, project of classes), read by the Tiled
 * reader: its slices drawn one by one, the crates of its object layer drawn between them (the grass of the Front layer
 * over them), falling on the tiles of the Ground layer, which block by the zones of their tiles (half tiles, quarters,
 * thin one-ways) through a rule on their classes (Block: Solid, Platform: OneWay).
 */
public class TiledMapScene2D extends Scene {
    private static final String MAP = "tiledRoom";
    private static final Color4f OBJECT_COLOR = new Color4f(0.3f, 0.9f, 1f, 1f);

    private TileMap map;
    private SlicedTileMapRenderer slices;
    private ArcadeWorld2D world;
    private ObjectLayer crateLayer;
    private final List<ArcadeBody> crates = new ArrayList<>();
    private final List<RectangleRenderer> crateSprites = new ArrayList<>();
    private final Vector2f position = new Vector2f();
    private boolean debug;
    private Text help;

    @Override
    protected String[] getInvolvedBatch() {
        return new String[]{"tiled"};
    }

    private DemoHelp demoHelp;

    @Override
    public void launch(String[] args) {
        demoHelp = DemoHelp.of(this)
                .keys("R drops the crates again",
                        "G draws the physics and the point objects")
                .commands("map info tiledRoom");

        DemoCamera.free(this);
        setClearColor(24, 22, 32, 1f);

        map = resources().getResource(TileMap.class, MAP);
        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        slices.setTileMap(map);

        int ground = 0;
        for (MapLayer layer : map.layers()) {
            if (layer instanceof TileLayer && "Ground".equals(layer.name()))
                ground = ((TileLayer) layer).tileLayerNumber();
            else if (layer instanceof ObjectLayer && crateLayer == null)
                crateLayer = (ObjectLayer) layer;
        }
        world = new ArcadeWorld2D("tiled").setGravity(0, 900)
                .setGrid(TileMapArcadeGrid.ofTileRule(map, map.tileWidth(), TiledMapScene2D::kind, ground)
                        .setOutside(EArcadeCell.SOLID));
        placeCrates();

        // The whole room on the screen
        Vector2i screen = context().getWindow().getInfo().getVirtualSizeCopy();
        float width = map.mapWidth() * map.tileWidth(), height = map.mapHeight() * map.tileHeight();
        float zoom = Math.min(screen.x / width, screen.y / height) * 0.9f;
        camera2D().setZoomLevel(zoom);
        camera2D().setPos(new Vector2f(width * 0.5f - screen.x * 0.5f / zoom, height * 0.5f - screen.y * 0.5f / zoom));

        help = new Text();
        help.setFontSize(16).setReference(EDirection.LeftDown).setColor(new Color4f(1, 1, 1, 1))
                .setPosition(new Vector2f(10, screen.y - 10))
                .setText(map.properties().getString("Title", MAP) + "   R : the crates again   G : physics and"
                        + " objects   ZQSD/arrows, right drag, wheel : camera   command: map info " + MAP);
        help.setReferenceCamera(screenCamera2D());
    }

    // The rule of the grid: the classes of the project give Solid to the blocks, OneWay to the platforms
    private static EArcadeCell kind(MapProperties tile) {
        if (tile.getBool("Solid", false))
            return EArcadeCell.SOLID;
        return tile.getBool("OneWay", false) ? EArcadeCell.ONE_WAY : EArcadeCell.EMPTY;
    }

    // A pushable body and a sprite of its tile for each crate of the object layer
    private void placeCrates() {
        for (ArcadeBody crate : crates)
            world.remove(crate);
        crates.clear();
        for (RectangleRenderer sprite : crateSprites)
            sprite.unload();
        crateSprites.clear();
        if (crateLayer == null)
            return;

        for (MapObject object : crateLayer.objects()) {
            if (!"Crate".equals(object.className()) || object.shape() != EMapObjectShape.TILE)
                continue;

            crates.add(world.createActor(object.x(), object.y(), object.width(), object.height()).setPushable(true));
            TileSet tileSet = object.tileSet();
            Vector2i tiles = tileSet.tilesNumberAxis();
            int column = object.tileId() % tiles.x, row = object.tileId() / tiles.x;
            RectangleRenderer sprite = new RectangleRenderer(EngineResources.TEXTURE_2D);
            sprite.setMainTextureChannel(tileSet.texture());
            sprite.setTextureRegion(new Vector4f(column / (float) tiles.x, (column + 1) / (float) tiles.x,
                    row / (float) tiles.y, (row + 1) / (float) tiles.y));
            sprite.setSizePix(object.width(), object.height());
            crateSprites.add(sprite);
        }
    }

    @Override
    public void update() {
        super.update();

        KeyboardManager keyboard = context().getKeyboardManager();
        if (keyboard.keyPressed(GLFW_KEY_ESCAPE)) {
            sceneManager().setNewScene(new MenuScene(), new String[]{});
            return;
        }
        if (keyboard.keyPressed(GLFW_KEY_R))
            placeCrates();
        if (keyboard.keyPressed(GLFW_KEY_G)) {
            debug = !debug;
            world.setDebugDrawEnabled(debug);
        }

        world.step();
        // A reloaded map (saved again in Tiled) is drawn again
        slices.update();
        for (int i = 0; i < crates.size(); ++i)
            crateSprites.get(i).setPosition(position.set(crates.get(i).pixelX(), crates.get(i).pixelY()));

        if (debug) {
            world.debugDraw(debugDraw());
            if (crateLayer != null) {
                for (MapObject object : crateLayer.objects()) {
                    if (object.shape() == EMapObjectShape.POINT)
                        debugDraw().cross(object.x(), object.y(), 6, OBJECT_COLOR);
                }
            }
        }
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();

        // Each slice, then the crates of the object layer right after it: under the next slice
        for (TileMapSlice slice : map.slices()) {
            slices.display(slice);
            if (crateLayer != null && crateLayer.index() == slice.lastLayerIndex() + 1) {
                for (RectangleRenderer sprite : crateSprites)
                    sprite.display();
            }
        }
        help.display();

        demoHelp.display();
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();

        if (slices != null)
            slices.unload();
        for (RectangleRenderer sprite : crateSprites)
            sprite.unload();
        if (help != null)
            help.unload();
        if (world != null)
            world.unregister();
    }
}
