package io.github.mightycode.mightylib.resources.map;

import io.github.mightycode.mightylib.utils.Logger;
import org.apiguardian.api.API;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * A tile map in play: the tiles of a {@link TileMap}, a resource that never changes, and those the game has changed
 * ({@link TileChanges}). What draws or reads the tiles of a map takes its instance.
 * <p>
 * The changes of the game played ({@code EntityStates.tiles}, by {@code EntityWorld.instance}) are written with the
 * save and found again at the next visit; those of {@link #TileMapInstance(TileMap)} are forgotten with the instance.
 * They are put again on a map reloaded, a tile changed by the game winning over the one of the file. Two instances over
 * the same changes show the same tiles. Main thread.
 */
@API(status = API.Status.EXPERIMENTAL)
public final class TileMapInstance {
    private final TileMap map;
    private final TileChanges changes;
    // The tiles of the layers with changes, by layer number (null: those of the map): a map untouched copies nothing
    private int[][][] changedLayers = new int[0][][];
    // The versions the layers above were built with
    private int seenMapVersion = -1;
    private int seenChangesVersion = -1;
    private int tilesVersion;
    // The version of the map whose changes without place were reported
    private int reportedMapVersion = -1;

    // The cells of the last changes, the one of a version (tilesVersion) at its number modulo the length, a power of
    // two; made at the first change. Those before loggedFrom are not known one by one
    private static final int LOGGED = 4096;
    private long[] log;
    private int loggedFrom;

    /** What {@link #changedSince} gives the changed cells to. */
    @FunctionalInterface
    public interface IChangedTile {
        void changed(int layerNumber, int x, int y);
    }

    /** A map whose changes are forgotten with this instance (a menu, a level played again from its start). */
    public TileMapInstance(TileMap map) {
        this(map, new TileChanges());
    }

    /** A map with these changes, held and not copied: written with what they belong to. */
    public TileMapInstance(TileMap map, TileChanges changes) {
        this.map = Objects.requireNonNull(map, "map");
        this.changes = Objects.requireNonNull(changes, "changes");
    }

    /** The map as its file gives it: its size, layers, objects and properties. */
    public TileMap map() {
        return map;
    }

    public TileChanges changes() {
        return changes;
    }

    /**
     * The tile of a tile layer (its number among the tile layers), -1 for an empty tile. A type is a number of this map
     * at this time ({@link TileMap#tileType}), not to be kept: a tile set added to the map changes it.
     *
     * @throws IndexOutOfBoundsException outside the map or its layers
     */
    public int getTileType(int layerNumber, int x, int y) {
        follow();
        int[][] own = changedLayers[layerNumber];
        return own == null ? map.getTileType(layerNumber, x, y) : own[y][x];
    }

    /**
     * Changes a tile, seen at once by the collisions and the lights, by the drawing at its next update. The type of the
     * map forgets the change: the cell follows the map again.
     *
     * @param type a type of the map ({@link TileMap#tileType}), or -1 to empty the cell
     * @throws IndexOutOfBoundsException outside the map or its layers
     * @throws IllegalArgumentException  when no tile set drawn by the map has this type
     */
    public void setTileType(int layerNumber, int x, int y, int type) {
        int previous = getTileType(layerNumber, x, y);
        int layerKey = TileChanges.LayerKey(map.tileLayer(layerNumber));
        if (type == map.getTileType(layerNumber, x, y))
            changes.remove(layerKey, x, y);
        else
            changes.put(layerKey, x, y, tileOfType(type));
        // This change is the only one since follow()
        seenChangesVersion = changes.version();

        if (type == previous)
            return;
        if (changedLayers[layerNumber] == null)
            changedLayers[layerNumber] = map.tileLayer(layerNumber).copyTiles();
        changedLayers[layerNumber][y][x] = type;
        ++tilesVersion;
        if (log == null)
            log = new long[LOGGED];
        log[tilesVersion & (LOGGED - 1)] = (long) layerNumber << 48 | (long) y << 24 | x;
    }

    private TileChanges.Tile tileOfType(int type) {
        if (type == -1)
            return TileChanges.Tile.EMPTY;

        TileSetAtlas atlas = map.tileSetAtlas();
        int index = atlas.getTileSetIndexRelatedTo(type);
        if (index < 0)
            throw new IllegalArgumentException("No tile of type " + type + " in the map " + map.getDataName());
        TileSet tileSet = atlas.getTileSet(index);
        int raw = type - atlas.getStartId(index);
        return new TileChanges.Tile(map.tilesetName(index), tileSet.getConvertedId(raw), tileSet.getTileOrientation(raw));
    }

    /**
     * Increased at each tile changed, at each reload of the map and when its changes are reset: a reader keeps the
     * version it built with and builds again when it differs.
     */
    public int tilesVersion() {
        follow();
        return tilesVersion;
    }

    /**
     * Gives the cells whose tile changed since a version, in the order of their changes (twice for one changed twice):
     * what was built from the tiles changes them alone.
     *
     * @param version a value {@link #tilesVersion} gave
     * @return false, no cell given, when they are not known one by one (the map reloaded, its changes reset or made by
     *         another instance, thousands of changes): the tiles are all read again
     */
    public boolean changedSince(int version, IChangedTile cells) {
        follow();
        if (version < loggedFrom || tilesVersion - version > LOGGED)
            return false;
        for (int change = version + 1; change <= tilesVersion; ++change) {
            long cell = log[change & (LOGGED - 1)];
            cells.changed((int) (cell >>> 48), (int) (cell & 0xFFFFFF), (int) (cell >>> 24 & 0xFFFFFF));
        }
        return true;
    }

    /** The properties of a tile, as {@link TileMap#tileProperties}. */
    public MapProperties tileProperties(int layerNumber, int x, int y) {
        return map.tilePropertiesOfType(getTileType(layerNumber, x, y));
    }

    /** The zones of a tile, as {@link TileMap#tileShapes}. */
    public List<TileShape> tileShapes(int layerNumber, int x, int y) {
        return map.tileShapesOfType(getTileType(layerNumber, x, y));
    }

    // Called at each tile read: comparisons only while nothing else has changed the map or its changes. The number of
    // layers: a map made by the code gets its layers without a new version
    private void follow() {
        if (map.getVersion() != seenMapVersion || changes.version() != seenChangesVersion
                || map.tileLayerCount() != changedLayers.length)
            build();
    }

    // The layers with changes copied from the map, then changed
    private void build() {
        seenMapVersion = map.getVersion();
        seenChangesVersion = changes.version();
        loggedFrom = ++tilesVersion;

        changedLayers = new int[map.tileLayerCount()][][];
        int unplaced = 0;
        for (Map.Entry<Integer, Map<Long, TileChanges.Tile>> layer : changes.layers().entrySet()) {
            Map<Long, TileChanges.Tile> cells = layer.getValue();
            int number = layerNumber(layer.getKey());
            if (number < 0) {
                unplaced += cells.size();
                continue;
            }

            int[][] tiles = map.tileLayer(number).copyTiles();
            for (Map.Entry<Long, TileChanges.Tile> cell : cells.entrySet()) {
                int x = TileChanges.CellX(cell.getKey()), y = TileChanges.CellY(cell.getKey());
                TileChanges.Tile tile = cell.getValue();
                int type = tile.tileset == null ? -1 : map.tileType(tile.tileset, tile.id, tile.orientation);
                if (y >= tiles.length || x >= tiles[y].length || (type == -1 && tile.tileset != null))
                    ++unplaced;
                else
                    tiles[y][x] = type;
            }
            changedLayers[number] = tiles;
        }

        // A map not loaded yet has no layer nor tile set to compare
        if (unplaced > 0 && map.isLoaded() && reportedMapVersion != seenMapVersion) {
            reportedMapVersion = seenMapVersion;
            Logger.Warn(Logger.CATEGORY_RESOURCES, "Map " + map.getDataName() + ": " + unplaced + " of the "
                    + changes.count() + " tiles changed by the game have no place in it any more (layer, tile set, tile"
                    + " or cell gone): kept, not shown");
        }
    }

    // The tile layer the changes name, -1 if none
    private int layerNumber(int layerKey) {
        for (int number = 0; number < map.tileLayerCount(); ++number) {
            if (TileChanges.LayerKey(map.tileLayer(number)) == layerKey)
                return number;
        }
        return -1;
    }

    @Override
    public String toString() {
        return "TileMapInstance (" + map.getDataName() + ", " + changes.count() + " tiles changed)";
    }
}
