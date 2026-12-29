package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.entities.EntityWorld;
import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.physics.arcade.ArcadeWorld2D;
import io.github.mightycode.mightylib.physics.arcade.EArcadeCell;
import io.github.mightycode.mightylib.physics.arcade.TileMapArcadeGrid;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.resources.map.MapProperties;
import io.github.mightycode.mightylib.resources.map.TileMap;
import io.github.mightycode.mightylib.resources.map.TileMapInstance;
import io.github.mightycode.mightylib.resources.map.TileMapLoader;
import io.github.mightycode.mightylib.resources.map.TileSetLoader;
import io.github.mightycode.mightylib.resources.map.tiled.Tiled;
import io.github.mightycode.mightylib.saves.GameSave;

/**
 * The example of the tiles changed in play: a mine drawn in Tiled (assets/room/tiled/mine.tmj) whose wall the player
 * breaks and whose holes a block fills, found again in the save of the player.
 */
public final class DugGround {
    // The number of the layer Ground among the tile layers of the map
    private static final int GROUND = 0;

    private final TileMapInstance mine;
    private final EntityWorld world;
    private final ArcadeWorld2D physics;

    /** The settings of the game: the loaders of the maps and tile sets, the readers of the files of Tiled. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new IPlugin() {
            @Override
            public String namespace() {
                return "room";
            }

            @Override
            public void register(EngineRegistry registry) {
                registry.resources().classpath().add(new TileSetLoader()).add(new TileMapLoader());
                Tiled.register(registry, "tiled/room.tiled-project");
            }
        });
    }

    // @start region=enter
    /** The mine as the save knows it: the walls broken during an earlier visit are still broken. */
    public DugGround(TileMap map, GameSave save) {
        world = new EntityWorld("mine").setStates(save.states());
        // The tiles of the file, and those changed that the save keeps
        mine = world.instance(map);
        physics = new ArcadeWorld2D().setPixelsPerUnit(map.pixelsPerUnit());
        physics.setGrid(TileMapArcadeGrid.ofTileRule(mine, TileMapArcadeGrid.CellSizeOf(map, physics),
                DugGround::kind, GROUND));
        world.setPhysics(physics);
        world.spawnMap(mine, 0, 0);
    }
    // @end

    private static EArcadeCell kind(MapProperties tile) {
        return tile.getBool("Solid", false) ? EArcadeCell.SOLID : EArcadeCell.EMPTY;
    }

    // @start region=change
    /** The wall falls: the tiles of this column, from a row to another one, are emptied. */
    public void breakWall(int column, int top, int bottom) {
        for (int row = top; row <= bottom; ++row)
            mine.setTileType(GROUND, column, row, -1);
    }

    /** A block put in a hole: the first tile of the tile set "room", as it is drawn. */
    public void fill(int column, int row) {
        mine.setTileType(GROUND, column, row, mine.map().tileType("room", 0, 0));
    }
    // @end

    /** True where a body can't go, for the tests. */
    public boolean isSolid(int column, int row) {
        return physics.grid().cell(column, row) == EArcadeCell.SOLID;
    }

    /** The map in play, for the tests. */
    public TileMapInstance mine() {
        return mine;
    }

    public void close() {
        world.unregister();
        physics.unregister();
    }
}
