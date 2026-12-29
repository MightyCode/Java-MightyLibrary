package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.scenes.camera.cameraComponents.FollowCamera2DComponent;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * The example of the backgrounds of the maps of Tiled (assets/parallax/tiled): a sky repeated and hills, slower than the
 * room when the camera moves, and a wall in front that fades while the player walks behind it.
 */
public class ParallaxRoom extends Scene {
    private static final float WIDTH = 12, HEIGHT = 16, SPEED = 60;

    /** The settings of the game: add {@code setStartScene(ParallaxRoom::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig().setVirtualSize(320, 180).addPlugin(new MapsPlugin());
    }

    private static final class MapsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "parallax";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileSetLoader()).add(new TileMapLoader());
            Tiled.register(registry);
        }
    }

    private TileMap map;
    private SlicedTileMapRenderer slices;
    private TileMapSlice ground, front;
    private RectangleRenderer playerSprite;
    private final Vector2f player = new Vector2f(40, 144);
    private float frontOpacity = 1;

    @Override
    public void launch(String[] args) {
        map = resources().getResource(TileMap.class, "valley");
        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        slices.setTileMap(new TileMapInstance(map));
        ground = sliceOf("Ground");
        front = sliceOf("Front");

        playerSprite = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        playerSprite.setColorMode(new Color4f(1f, 0.8f, 0.2f, 1f));
        playerSprite.setSizePix(WIDTH, HEIGHT);

        addUpdatable(new FollowCamera2DComponent(camera2D())
                .setTarget(out -> out.set(player.x + WIDTH / 2, player.y + HEIGHT / 2))
                .setBounds(0, 0, map.mapWidth() * map.tileWidth(), map.mapHeight() * map.tileHeight())
                .snapToTarget());
    }

    // @start region=slice
    /** The slice that holds a layer, found by the name given in Tiled. */
    private TileMapSlice sliceOf(String layerName) {
        for (TileMapSlice slice : map.slices()) {
            for (int i = slice.firstLayerIndex(); i <= slice.lastLayerIndex(); ++i) {
                MapLayer layer = map.layers().get(i);
                if (layerName.equals(layer.name()))
                    return slice;
            }
        }
        throw new IllegalStateException("No layer " + layerName + " drawn in the map");
    }
    // @end

    @Override
    public void update() {
        super.update();
        float seconds = GameTime.DeltaTime();
        player.x = Math.min(player.x + SPEED * seconds, map.mapWidth() * map.tileWidth() - WIDTH);

        // @start region=fade
        // The wall stands on the columns 14 to 19: it fades in a quarter of a second while the player is behind it
        boolean behind = player.x + WIDTH > 14 * 16 && player.x < 20 * 16;
        float step = 4 * seconds;
        frontOpacity = behind ? Math.max(0.4f, frontOpacity - step) : Math.min(1, frontOpacity + step);
        slices.setOpacity(front.index(), frontOpacity);
        // @end

        slices.update();
        playerSprite.setPosition(player);
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // @start region=display
        // The sky, the hills, the ground, then the player, then the wall
        for (TileMapSlice slice : map.slices()) {
            slices.display(slice);
            if (slice.index() == ground.index())
                playerSprite.display();
        }
        // @end
        setAndDisplayRealScene();
    }

    @Override
    public void unload() {
        super.unload();
        slices.unload();
        playerSprite.unload();
    }

    /** The map, for the tests. */
    public TileMap map() {
        return map;
    }

    /** The position of the player, for the tests. */
    public float playerX() {
        return player.x;
    }

    /** The opacity given to the wall, for the tests. */
    public float frontOpacity() {
        return frontOpacity;
    }
}
