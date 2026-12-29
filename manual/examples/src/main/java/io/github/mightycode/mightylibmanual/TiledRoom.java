package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.graphics.game.SlicedTileMapRenderer;
import io.github.mightycode.mightylib.graphics.renderer._2D.shape.RectangleRenderer;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.main.utils.GameTime;
import io.github.mightycode.mightylib.physics.arcade.ArcadeBody;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.EngineResources;
import io.github.mightycode.mightylib.resources.map.MapLayer;
import io.github.mightycode.mightylib.resources.map.MapObject;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.ObjectLayer;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileMapSlice;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.scenes.Scene;
import io.github.mightycode.mightylib.utils.math.color.Color4f;
import org.joml.Vector2f;

/**
 * The example of the page about the maps of Tiled: a room drawn in Tiled (assets/room/tiled), its tile layers drawn in
 * slices, the player drawn between them, the collisions read from the classes and the zones of its tiles, the player
 * placed at the point object "Spawn".
 */
public class TiledRoom extends Scene {
    /** The settings of the game: add {@code setStartScene(TiledRoom::new)} in your main class. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new MapsPlugin());
    }

    // @start region=plugin
    // The files of the game in its jar (src/main/resources/assets/room/), the loaders of the maps and tile sets, the
    // readers of the files of Tiled, the classes of the project
    private static final class MapsPlugin implements IPlugin {
        @Override
        public String namespace() {
            return "room";
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.resources().classpath().add(new TileSetLoader()).add(new TileMapLoader());
            Tiled.register(registry, "tiled/room.tiled-project");
        }
    }
    // @end

    private TileMap map;
    private SlicedTileMapRenderer slices;
    private ArcadeWorld2D world;
    private ArcadeBody player;
    private RectangleRenderer playerSprite;
    private final Vector2f position = new Vector2f();

    @Override
    public void launch(String[] args) {
        // @start region=load
        map = resources().getResource(TileMap.class, "room");
        // The map in play: the resource never changes, the tiles the game changes are here
        TileMapInstance tiles = new TileMapInstance(map);
        slices = new SlicedTileMapRenderer(EngineResources.TEXTURE_2D, false);
        slices.setTileMap(tiles);
        // @end

        // @start region=grid
        // The tile layer 0 (Ground) blocks where the class of its tiles says so, by the zones of the tiles
        world = new ArcadeWorld2D().setGravity(0, 600)
                .setGrid(TileMapArcadeGrid.ofTileRule(tiles, 16, TiledRoom::kind, 0));
        // @end

        // @start region=objects
        MapObject spawn = null;
        for (MapLayer layer : map.layers()) {
            if (layer instanceof ObjectLayer)
                for (MapObject object : ((ObjectLayer) layer).objects())
                    if ("Spawn".equals(object.name()))
                        spawn = object;
        }
        float x = spawn == null ? 32 : spawn.x(), y = spawn == null ? 32 : spawn.y();
        player = world.createActor(x, y, 12, 14);
        // @end

        playerSprite = new RectangleRenderer(EngineResources.COLOR_SHAPE_2D);
        playerSprite.setColorMode(new Color4f(1f, 0.8f, 0.2f, 1f));
        playerSprite.setSizePix(12, 14);
    }

    // @start region=rule
    private static EArcadeCell kind(MapProperties tile) {
        return tile.getBool("Solid", false) ? EArcadeCell.SOLID : EArcadeCell.EMPTY;
    }
    // @end

    @Override
    public void update() {
        super.update();
        world.step(GameTime.DeltaTime());
        slices.update();
        playerSprite.setPosition(position.set(player.pixelX(), player.pixelY()));
    }

    @Override
    public void display() {
        setVirtualScene();
        clear();
        // @start region=display
        // The slices in their order; the player after the slice of the Ground layer, under the Front one
        for (TileMapSlice slice : map.slices()) {
            slices.display(slice);
            if (slice.index() == 0)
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
        world.unregister();
    }

    /** The player, for the tests. */
    public ArcadeBody player() {
        return player;
    }

    /** The map, for the tests. */
    public TileMap map() {
        return map;
    }
}
